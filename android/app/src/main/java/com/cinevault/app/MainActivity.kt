package com.cinevault.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.cinevault.app.ui.components.MovieFormDialog
import com.cinevault.app.ui.screens.*
import com.cinevault.app.ui.theme.CineVaultTheme
import com.cinevault.app.ui.theme.LocalCinePalette
import com.cinevault.app.ui.theme.stringsFor
import com.cinevault.app.viewmodel.CineVaultViewModel
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CineVaultApp()
        }
    }
}

private data class NavTab(
    val route: String,
    val label: String,
    val icon: ImageVector
)

@Composable
private fun CineVaultApp(vm: CineVaultViewModel = viewModel()) {
    val state by vm.state.collectAsState()
    val accent = AccentTheme.fromKey(state.settings.accent)
    val strings = stringsFor(state.settings.language)

    CineVaultTheme(accent = accent, lightMode = state.settings.lightMode) {
        val p = LocalCinePalette.current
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

        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .background(p.bg),
            containerColor = p.bg,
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
                    Surface(
                        color = p.bgElevated.copy(alpha = 0.96f),
                        tonalElevation = 8.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(width = 0.5.dp, color = p.border)
                    ) {
                        NavigationBar(
                            containerColor = Color.Transparent,
                            tonalElevation = 0.dp,
                            modifier = Modifier.navigationBarsPadding()
                        ) {
                            tabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTab(tab.route) },
                                    icon = {
                                        Icon(
                                            tab.icon,
                                            contentDescription = tab.label,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            tab.label,
                                            fontSize = 10.sp,
                                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                            maxLines = 1
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = Color(0xFF0A0614),
                                        selectedTextColor = p.primary,
                                        indicatorColor = p.primary,
                                        unselectedIconColor = p.textDim,
                                        unselectedTextColor = p.textMute
                                    )
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            if (!state.loaded) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .background(p.bg),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = p.primary)
                        Text("Loading CineVault…", color = p.textDim, fontWeight = FontWeight.SemiBold)
                    }
                }
            } else {
                NavHost(
                    navController = navController,
                    startDestination = "discover",
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    composable("discover") {
                        DiscoverScreen(
                            state = state,
                            strings = strings,
                            onOpenMovie = ::openMovie,
                            onGoSearch = { navigateTab("search") },
                            onGoVault = { navigateTab("vault") },
                            onRandomPick = {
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
                            onToggleFav = vm::toggleFavorite,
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
