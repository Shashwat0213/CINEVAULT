package com.cinevault.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Display
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.cinevault.app.data.AccentTheme
import com.cinevault.app.data.ImportSummary
import com.cinevault.app.ui.components.CinemaBackdrop
import com.cinevault.app.ui.components.MovieFormDialog
import com.cinevault.app.ui.components.UpdateAvailableDialog
import com.cinevault.app.ui.components.rememberCineHaptics
import com.cinevault.app.ui.components.safeOpenUrl
import com.cinevault.app.ui.screens.*
import com.cinevault.app.ui.theme.CineVaultTheme
import com.cinevault.app.ui.theme.LocalCinePalette
import com.cinevault.app.ui.theme.stringsFor
import com.cinevault.app.viewmodel.CineVaultViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.abs
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    private val pendingDeepLink = MutableStateFlow<Uri?>(null)
    private var maxSupportedRefreshHz: Int = 60

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureSmoothImageLoader()
        maxSupportedRefreshHz = applyDisplayRefreshRate("auto")
        intent?.data?.let { pendingDeepLink.value = it }
        setContent {
            CineVaultApp(
                pendingDeepLink = pendingDeepLink,
                detectedMaxRefreshHz = maxSupportedRefreshHz,
                onApplyRefreshRate = { mode -> applyDisplayRefreshRate(mode) }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.data?.let { pendingDeepLink.value = it }
    }

    private fun configureSmoothImageLoader() {
        val loader = ImageLoader.Builder(applicationContext)
            .memoryCache {
                MemoryCache.Builder(applicationContext)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(100L * 1024L * 1024L)
                    .build()
            }
            .allowRgb565(true)
            .crossfade(140)
            .build()
        Coil.setImageLoader(loader)
    }

    @Suppress("DEPRECATION")
    private fun applyDisplayRefreshRate(mode: String): Int {
        val currentDisplay: Display = (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display
        } else {
            windowManager.defaultDisplay
        }) ?: return 60

        val currentMode = currentDisplay.mode
        val sameResModes = currentDisplay.supportedModes.filter {
            it.physicalWidth == currentMode.physicalWidth &&
                it.physicalHeight == currentMode.physicalHeight
        }.ifEmpty { currentDisplay.supportedModes.toList() }

        val bestMode = sameResModes.maxByOrNull { it.refreshRate } ?: currentMode
        val target = when (mode) {
            "60" -> sameResModes.minByOrNull { abs(it.refreshRate - 60f) } ?: currentMode
            "90" -> sameResModes.minByOrNull { abs(it.refreshRate - 90f) } ?: bestMode
            else -> bestMode
        }

        val params = window.attributes
        params.preferredDisplayModeId = target.modeId
        params.preferredRefreshRate = target.refreshRate
        window.attributes = params
        return bestMode.refreshRate.roundToInt()
    }
}

private data class NavTab(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private fun parseFragmentParams(fragment: String?): Map<String, String> {
    if (fragment.isNullOrBlank()) return emptyMap()
    return fragment.split("&").mapNotNull { pair ->
        val idx = pair.indexOf('=')
        if (idx <= 0) null else {
            Uri.decode(pair.substring(0, idx)) to Uri.decode(pair.substring(idx + 1))
        }
    }.toMap()
}

@Composable
private fun CineVaultApp(
    pendingDeepLink: MutableStateFlow<Uri?>,
    detectedMaxRefreshHz: Int,
    onApplyRefreshRate: (String) -> Int,
    vm: CineVaultViewModel = viewModel()
) {
    val state by vm.state.collectAsState()
    val deepLink by pendingDeepLink.collectAsState()
    val accent = AccentTheme.fromKey(state.settings.accent)
    val strings = stringsFor(state.settings.language)
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(state.settings.refreshRateMode) {
        onApplyRefreshRate(state.settings.refreshRateMode)
    }

    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                vm.flushPendingSync()
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    CineVaultTheme(accent = accent, lightMode = state.settings.lightMode) {
        val p = LocalCinePalette.current
        val haptic = rememberCineHaptics(state.settings.hapticsEnabled)
        val navController = rememberNavController()
        val snackbarHostState = remember { SnackbarHostState() }
        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = backStackEntry?.destination?.route ?: "discover"
        val showBottomBar = !currentRoute.startsWith("detail/")

        var showManualAddDialog by remember { mutableStateOf(false) }
        var showAuthDialog by remember { mutableStateOf(false) }
        var localNote by remember { mutableStateOf<String?>(null) }

        val tabs = remember(strings) {
            listOf(
                NavTab("discover", strings.discover, Icons.Rounded.Explore),
                NavTab("search", strings.search, Icons.Rounded.Search),
                NavTab("vault", strings.vault, Icons.Rounded.Movie),
                NavTab("lists", strings.lists, Icons.Rounded.Bookmarks),
                NavTab("profile", strings.profile, Icons.Rounded.Person)
            )
        }

        fun navigateTab(route: String) {
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }

        fun openMovie(movieId: String) {
            navController.navigate("detail/$movieId")
        }

        // Open full default browser for Google OAuth (avoids Chrome Custom Tabs popup blockers)
        fun openGoogleAuthInBrowser() {
            val url = vm.prepareGoogleAuthUrl()
            safeOpenUrl(context, url)
        }

        // Handle Google OAuth callback & home-screen app shortcuts
        LaunchedEffect(deepLink, state.loaded) {
            val uri = deepLink ?: return@LaunchedEffect
            if (!state.loaded) return@LaunchedEffect
            pendingDeepLink.value = null
            when (uri.host) {
                "auth" -> {
                    if (uri.getQueryParameter("cancelled") == "1") {
                        vm.onGoogleAuthCancelled()
                        showAuthDialog = true
                        return@LaunchedEffect
                    }
                    val frag = parseFragmentParams(uri.fragment)
                    val idToken = frag["id_token"] ?: uri.getQueryParameter("id_token")
                    val accessToken = frag["access_token"] ?: uri.getQueryParameter("access_token")
                    val returnedState = frag["state"] ?: uri.getQueryParameter("state")
                    if (!idToken.isNullOrBlank() || !accessToken.isNullOrBlank()) {
                        vm.completeGoogleSignIn(idToken, accessToken, returnedState) {
                            showAuthDialog = false
                        }
                    } else {
                        vm.onGoogleAuthCancelled()
                        showAuthDialog = true
                    }
                }
                "shortcut" -> {
                    when (uri.lastPathSegment) {
                        "search" -> navigateTab("search")
                        "vault" -> navigateTab("vault")
                        "random" -> vm.pickRandom()?.let { openMovie(it.id) } ?: navigateTab("vault")
                    }
                }
            }
        }

        // Drive SnackbarHost from ViewModel toast events (5s Undo support)
        LaunchedEffect(state.toast?.id) {
            val toast = state.toast ?: return@LaunchedEffect
            val actionLabel = if (toast.undoAction != null) "UNDO" else null
            val res = snackbarHostState.showSnackbar(
                message = toast.text,
                actionLabel = actionLabel,
                duration = if (toast.undoAction != null) SnackbarDuration.Long else SnackbarDuration.Short
            )
            if (res == SnackbarResult.ActionPerformed) {
                toast.undoAction?.invoke()
            }
            vm.clearToast()
        }

        LaunchedEffect(localNote) {
            val msg = localNote ?: return@LaunchedEffect
            snackbarHostState.showSnackbar(message = msg, duration = SnackbarDuration.Short)
            localNote = null
        }

        Box(modifier = Modifier.fillMaxSize()) {
            val view = LocalView.current
            LaunchedEffect(p.isDark) {
                val window = (view.context as? ComponentActivity)?.window ?: return@LaunchedEffect
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !p.isDark
                controller.isAppearanceLightNavigationBars = !p.isDark
            }

            // Cached radial-gradient backdrop (zero per-frame allocations)
            CinemaBackdrop()

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = Color.Transparent,
                snackbarHost = {
                    SnackbarHost(hostState = snackbarHostState) { data ->
                        val isError = state.toast?.isError == true
                        Snackbar(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            containerColor = if (isError) p.danger else p.surfaceHigh,
                            contentColor = if (isError) Color.White else p.text,
                            actionColor = p.primary,
                            shape = RoundedCornerShape(14.dp),
                            snackbarData = data
                        )
                    }
                },
                bottomBar = {
                    if (showBottomBar) {
                        val onPrimary = MaterialTheme.colorScheme.onPrimary
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .shadow(4.dp, RoundedCornerShape(24.dp))
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(p.bgElevated.copy(alpha = if (p.isDark) 0.96f else 0.98f))
                                    .border(1.dp, p.border, RoundedCornerShape(24.dp))
                                    .padding(horizontal = 6.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                tabs.forEach { tab ->
                                    val selected = currentRoute == tab.route
                                    val pillBg by animateColorAsState(
                                        targetValue = if (selected) p.primary else Color.Transparent,
                                        animationSpec = tween(160),
                                        label = "navPillBg"
                                    )
                                    val iconTint by animateColorAsState(
                                        targetValue = if (selected) onPrimary else p.textDim,
                                        animationSpec = tween(160),
                                        label = "navIconTint"
                                    )
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(pillBg)
                                            .clickable {
                                                haptic()
                                                navigateTab(tab.route)
                                            }
                                            .padding(vertical = 7.dp, horizontal = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Icon(
                                            tab.icon,
                                            contentDescription = tab.label,
                                            tint = iconTint,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            tab.label,
                                            color = iconTint,
                                            fontSize = 10.sp,
                                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = innerPadding.calculateTopPadding())
                ) {
                    AnimatedVisibility(
                        visible = state.loaded && !state.isOnline,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(p.danger.copy(alpha = 0.92f))
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Rounded.WifiOff, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(7.dp))
                            Text("Offline • Local vault active", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    if (!state.loaded) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text("CINEVAULT", color = p.primary, fontWeight = FontWeight.Black, fontSize = 28.sp, letterSpacing = 4.sp)
                                LinearProgressIndicator(modifier = Modifier.width(160.dp), color = p.primary, trackColor = p.surfaceHigh)
                            }
                        }
                    } else {
                        NavHost(
                            navController = navController,
                            startDestination = "discover",
                            modifier = Modifier.fillMaxSize(),
                            enterTransition = { fadeIn(tween(150)) },
                            exitTransition = { fadeOut(tween(120)) },
                            popEnterTransition = { fadeIn(tween(140)) },
                            popExitTransition = { fadeOut(tween(120)) }
                        ) {
                            composable("discover") {
                                DiscoverScreen(
                                    state = state,
                                    strings = strings,
                                    onOpenMovie = ::openMovie,
                                    onGoSearch = { navigateTab("search") },
                                    onRandomPick = {
                                        haptic()
                                        vm.pickRandom()?.let { openMovie(it.id) }
                                    },
                                    onRetryTmdb = { vm.prewarmAndLoadUpcoming() },
                                    onSearchTitle = { query ->
                                        vm.updateSearchQuery(query)
                                        navigateTab("search")
                                    },
                                    onOpenAuth = {
                                        vm.clearAuthMessage()
                                        showAuthDialog = true
                                    },
                                    onOpenProfile = { navigateTab("profile") }
                                )
                            }

                            composable("search") {
                                SearchScreen(
                                    state = state,
                                    strings = strings,
                                    onQueryChange = vm::updateSearchQuery,
                                    onTypeFilterChange = vm::setSearchTypeFilter,
                                    onAddOrOpen = { item ->
                                        haptic()
                                        val existing = state.vault.firstOrNull {
                                            it.sourceId == item.sourceId ||
                                                (it.title.equals(item.title, ignoreCase = true) && it.year == item.year)
                                        }
                                        if (existing != null) openMovie(existing.id)
                                        else vm.addFromSearchResult(item) { newId -> openMovie(newId) }
                                    },
                                    onRetryTmdb = { vm.prewarmAndLoadUpcoming() },
                                    onOpenManualAdd = { showManualAddDialog = true }
                                )
                            }

                            composable("vault") {
                                VaultScreen(
                                    state = state,
                                    strings = strings,
                                    onOpenMovie = ::openMovie,
                                    onToggleFav = { id ->
                                        haptic()
                                        vm.toggleFavorite(id)
                                    },
                                    onSetFilter = vm::setVaultFilter,
                                    onSetGenre = vm::setVaultGenreFilter,
                                    onSetQuery = vm::setVaultQuery,
                                    onSetSort = vm::setSortOption,
                                    onSetViewMode = vm::setViewMode,
                                    onClearCollection = vm::clearCollectionFilter,
                                    onClearAllFilters = vm::clearAllFilters,
                                    onOpenManualAdd = { showManualAddDialog = true }
                                )
                            }

                            composable("lists") {
                                ListsScreen(
                                    state = state,
                                    strings = strings,
                                    onCreateCollection = vm::createCollection,
                                    onDeleteCollection = vm::deleteCollection,
                                    onOpenCollectionInVault = { name, ids ->
                                        haptic()
                                        vm.setCollectionFilter(name, ids)
                                        navigateTab("vault")
                                    },
                                    onOpenMovie = ::openMovie
                                )
                            }

                            composable("profile") {
                                ProfileScreen(
                                    state = state,
                                    strings = strings,
                                    vm = vm,
                                    detectedMaxRefreshHz = detectedMaxRefreshHz,
                                    onOpenAuth = {
                                        vm.clearAuthMessage()
                                        showAuthDialog = true
                                    },
                                    onNotify = { localNote = it }
                                )
                            }

                            composable(
                                route = "detail/{movieId}",
                                arguments = listOf(navArgument("movieId") { type = NavType.StringType })
                            ) { entry ->
                                val movieId = entry.arguments?.getString("movieId")
                                val movie = state.vault.firstOrNull { it.id == movieId }
                                if (movie != null) {
                                    DetailScreen(
                                        movie = movie,
                                        state = state,
                                        strings = strings,
                                        vm = vm,
                                        onBack = { navController.popBackStack() },
                                        onOpenMovie = ::openMovie
                                    )
                                } else {
                                    LaunchedEffect(movieId) {
                                        delay(50)
                                        navController.popBackStack()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Startup In-App Update Popup Dialog!
        val upd = state.updateInfo
        if (state.showUpdatePopup && upd != null && upd.isUpdateAvailable) {
            UpdateAvailableDialog(
                info = upd,
                isDownloading = state.isDownloadingUpdate,
                progress = state.updateProgress,
                onUpdateNow = {
                    if (upd.downloadUrl.isNotBlank()) vm.downloadAndInstallUpdate()
                    else safeOpenUrl(context, upd.htmlUrl)
                },
                onLater = { vm.dismissUpdatePopup() }
            )
        }

        if (showManualAddDialog) {
            MovieFormDialog(
                initial = null,
                onDismiss = { showManualAddDialog = false },
                onSave = { item ->
                    vm.addOrUpdateMovie(null, item)
                    showManualAddDialog = false
                }
            )
        }

        if (showAuthDialog) {
            AuthDialog(
                state = state,
                onDismiss = { showAuthDialog = false },
                onSignIn = { email, password ->
                    vm.signIn(email, password) { showAuthDialog = false }
                },
                onSignUp = { name, email, password ->
                    vm.signUp(name, email, password) { showAuthDialog = false }
                },
                onContinueWithGoogle = {
                    haptic()
                    openGoogleAuthInBrowser()
                },
                onForgotPassword = vm::forgotPassword,
                onClearMessage = vm::clearAuthMessage
            )
        }

        state.pendingImport?.let { summary ->
            ImportBackupDialog(
                summary = summary,
                onDismiss = vm::dismissPendingImport,
                onMerge = { vm.applyPendingImport(replace = false) },
                onReplace = { vm.applyPendingImport(replace = true) }
            )
        }
    }
}

@Composable
private fun ImportBackupDialog(
    summary: ImportSummary,
    onDismiss: () -> Unit,
    onMerge: () -> Unit,
    onReplace: () -> Unit
) {
    val p = LocalCinePalette.current
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.surface,
        title = { Text("Import Backup", color = p.primary, fontWeight = FontWeight.Black) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Found ${summary.validMovies.size} valid title(s), ${summary.collections.size} collection(s), and ${summary.goals.size} goal(s).", color = p.text, fontSize = 13.sp)
                if (summary.skippedCount > 0) {
                    Text("Skipped ${summary.skippedCount} malformed entry(ies).", color = p.warning, fontSize = 12.sp)
                }
                Text("Choose whether to merge with your current vault or replace it completely.", color = p.textDim, fontSize = 12.sp)
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onReplace, shape = RoundedCornerShape(10.dp)) {
                    Text("Replace", color = p.danger, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onMerge,
                    colors = ButtonDefaults.buttonColors(containerColor = p.primary, contentColor = onPrimary),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Merge", fontWeight = FontWeight.ExtraBold)
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = p.textDim) } }
    )
}
