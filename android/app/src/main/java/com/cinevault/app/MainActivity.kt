package com.cinevault.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Display
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.toArgb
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
import com.cinevault.app.data.AccentTheme
import com.cinevault.app.data.ImportSummary
import com.cinevault.app.ui.components.CinemaBackdrop
import com.cinevault.app.ui.components.MovieFormDialog
import com.cinevault.app.ui.components.bounceClick
import com.cinevault.app.ui.components.rememberCineHaptics
import com.cinevault.app.ui.components.safeOpenUrl
import com.cinevault.app.ui.screens.*
import com.cinevault.app.ui.theme.CineVaultTheme
import com.cinevault.app.ui.theme.LocalCinePalette
import com.cinevault.app.ui.theme.stringsFor
import com.cinevault.app.viewmodel.CineVaultViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    private val pendingDeepLink = MutableStateFlow<Uri?>(null)
    private var maxSupportedRefreshHz: Int = 60

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        maxSupportedRefreshHz = applyDisplayRefreshRate(enabled = true)
        intent?.data?.let { pendingDeepLink.value = it }
        setContent {
            CineVaultApp(
                pendingDeepLink = pendingDeepLink,
                detectedMaxRefreshHz = maxSupportedRefreshHz,
                onApplyRefreshRate = { enabled -> applyDisplayRefreshRate(enabled) },
                onApplyKeepScreenOn = { keepOn ->
                    if (keepOn) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.data?.let { pendingDeepLink.value = it }
    }

    @Suppress("DEPRECATION")
    private fun applyDisplayRefreshRate(enabled: Boolean): Int {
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
        val sixtyMode = sameResModes.minByOrNull { kotlin.math.abs(it.refreshRate - 60f) } ?: currentMode
        val target = if (enabled) bestMode else sixtyMode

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
            val k = Uri.decode(pair.substring(0, idx))
            val v = Uri.decode(pair.substring(idx + 1))
            k to v
        }
    }.toMap()
}

@Composable
private fun CineVaultApp(
    pendingDeepLink: MutableStateFlow<Uri?>,
    detectedMaxRefreshHz: Int,
    onApplyRefreshRate: (Boolean) -> Int,
    onApplyKeepScreenOn: (Boolean) -> Unit,
    vm: CineVaultViewModel = viewModel()
) {
    val state by vm.state.collectAsState()
    val deepLink by pendingDeepLink.collectAsState()
    val accent = AccentTheme.fromKey(state.settings.accent)
    val strings = stringsFor(state.settings.language)
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(state.settings.highRefreshRate) {
        onApplyRefreshRate(state.settings.highRefreshRate)
    }

    LaunchedEffect(state.settings.keepScreenOn) {
        onApplyKeepScreenOn(state.settings.keepScreenOn)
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

        val tabs = listOf(
            NavTab("discover", strings.discover, Icons.Rounded.Explore),
            NavTab("search", strings.search, Icons.Rounded.Search),
            NavTab("vault", strings.vault, Icons.Rounded.Movie),
            NavTab("lists", strings.lists, Icons.Rounded.Bookmarks),
            NavTab("profile", strings.profile, Icons.Rounded.Person)
        )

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

        fun openGoogleAuthInBrowser() {
            val url = vm.prepareGoogleAuthUrl()
            val uri = Uri.parse(url)
            runCatching {
                val colors = CustomTabColorSchemeParams.Builder()
                    .setToolbarColor(Color(0xFF08060F).toArgb())
                    .build()
                val customTabs = CustomTabsIntent.Builder()
                    .setDefaultColorSchemeParams(colors)
                    .setShowTitle(true)
                    .build()
                customTabs.launchUrl(context, uri)
            }.onFailure {
                safeOpenUrl(context, url)
            }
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

            // Website-matched ambient cinema radial-gradient background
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
                                    .shadow(18.dp, RoundedCornerShape(26.dp), ambientColor = p.primary.copy(alpha = 0.25f), spotColor = Color.Black.copy(alpha = 0.55f))
                                    .clip(RoundedCornerShape(26.dp))
                                    .background(p.bgElevated.copy(alpha = if (p.isDark) 0.94f else 0.97f))
                                    .border(1.dp, p.border, RoundedCornerShape(26.dp))
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                tabs.forEach { tab ->
                                    val selected = currentRoute == tab.route
                                    val pillBg by animateColorAsState(
                                        targetValue = if (selected) p.primary else Color.Transparent,
                                        animationSpec = tween(220),
                                        label = "navPillBg"
                                    )
                                    val iconTint by animateColorAsState(
                                        targetValue = if (selected) onPrimary else p.textDim,
                                        animationSpec = tween(220),
                                        label = "navIconTint"
                                    )
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .bounceClick(scaleDown = 0.92f) {
                                                haptic()
                                                navigateTab(tab.route)
                                            }
                                            .clip(RoundedCornerShape(20.dp))
                                            .background(pillBg)
                                            .padding(vertical = 8.dp, horizontal = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Icon(
                                            tab.icon,
                                            contentDescription = tab.label,
                                            tint = iconTint,
                                            modifier = Modifier.size(21.dp)
                                        )
                                        Text(
                                            tab.label,
                                            color = iconTint,
                                            fontSize = 10.sp,
                                            fontWeight = if (selected) FontWeight.Black else FontWeight.SemiBold,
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
                    // Live Offline Banner (just like the website)
                    AnimatedVisibility(
                        visible = state.loaded && !state.isOnline,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(p.danger.copy(alpha = 0.92f))
                                .padding(horizontal = 16.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                Icons.Rounded.WifiOff,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Offline mode • Showing your saved local vault",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (!state.loaded) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    "CINEVAULT",
                                    color = p.primary,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 30.sp,
                                    letterSpacing = 5.sp
                                )
                                LinearProgressIndicator(
                                    modifier = Modifier.width(180.dp),
                                    color = p.primary,
                                    trackColor = p.surfaceHigh
                                )
                            }
                        }
                    } else {
                        NavHost(
                            navController = navController,
                            startDestination = "discover",
                            modifier = Modifier.fillMaxSize(),
                            enterTransition = { fadeIn(tween(220)) + slideInHorizontally(tween(220)) { it / 16 } },
                            exitTransition = { fadeOut(tween(180)) },
                            popEnterTransition = { fadeIn(tween(200)) },
                            popExitTransition = { fadeOut(tween(180)) + slideOutHorizontally(tween(200)) { it / 14 } }
                        ) {
                            composable("discover") {
                                DiscoverScreen(
                                    state = state,
                                    strings = strings,
                                    onOpenMovie = ::openMovie,
                                    onGoSearch = { navigateTab("search") },
                                    onGoVault = { navigateTab("vault") },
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
                                    onSelectTheme = { theme ->
                                        haptic()
                                        vm.setAccent(theme)
                                    }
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
                                        if (existing != null) {
                                            openMovie(existing.id)
                                        } else {
                                            vm.addFromSearchResult(item) { newId ->
                                                openMovie(newId)
                                            }
                                        }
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
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.surface,
        title = {
            Text("Import Backup", color = p.primary, fontWeight = FontWeight.Black)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Found ${summary.validMovies.size} valid title(s), ${summary.collections.size} collection(s), and ${summary.goals.size} goal(s).",
                    color = p.text,
                    fontSize = 13.sp
                )
                if (summary.skippedCount > 0) {
                    Text(
                        "Skipped ${summary.skippedCount} malformed entry(ies).",
                        color = p.warning,
                        fontSize = 12.sp
                    )
                }
                Text(
                    "Choose whether to merge with your current vault or replace it completely.",
                    color = p.textDim,
                    fontSize = 12.sp
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onReplace, shape = RoundedCornerShape(10.dp)) {
                    Text("Replace", color = p.danger, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onMerge,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = p.primary,
                        contentColor = Color(0xFF0A0614)
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Merge", fontWeight = FontWeight.ExtraBold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = p.textDim)
            }
        }
    )
}
