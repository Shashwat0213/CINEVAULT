package com.cinevault.app

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Display
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.cinevault.app.data.WatchReminderHelper
import com.cinevault.app.ui.components.AuthDialog
import com.cinevault.app.data.CineVaultConfig
import com.cinevault.app.ui.components.ImportBackupDialog
import com.cinevault.app.ui.components.ManualAddDialog
import com.cinevault.app.ui.components.UpdateAvailableDialog
import com.cinevault.app.ui.screens.DetailScreen
import com.cinevault.app.ui.screens.HomeScreen
import com.cinevault.app.ui.screens.SearchScreen
import com.cinevault.app.ui.screens.SettingsScreen
import com.cinevault.app.ui.screens.WatchlistScreen
import com.cinevault.app.ui.theme.CineVaultTheme
import com.cinevault.app.ui.theme.LocalCvColors
import com.cinevault.app.viewmodel.CineVaultViewModel
import com.cinevault.app.viewmodel.NavTab
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.auth.api.signin.GoogleSignInStatusCodes
import com.google.android.gms.common.api.ApiException
import java.io.File
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {

    private val vm: CineVaultViewModel by viewModels()
    private var deviceMaxHz by mutableIntStateOf(60)
    private var pendingInstallAfterPermission = false

    private val googleSignInClient: GoogleSignInClient by lazy {
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(CineVaultConfig.FIREBASE_WEB_CLIENT_ID)
            .requestEmail()
            .build()
        GoogleSignIn.getClient(this, gso)
    }

    private val googleSignInLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
        try {
            val account = task.getResult(ApiException::class.java)
            val idToken = account?.idToken
            if (!idToken.isNullOrBlank()) {
                vm.signInWithNativeGoogleIdToken(idToken)
            } else {
                vm.setAuthError("Google did not return an ID token. Please try again.")
            }
        } catch (e: ApiException) {
            when (e.statusCode) {
                GoogleSignInStatusCodes.SIGN_IN_CANCELLED, 12501 -> {
                    vm.setAuthError("Google Sign-In cancelled.", isError = false)
                }
                10 -> {
                    vm.setAuthError("Google Sign-In config error (code 10): check SHA-1 & package CINEVAULT.in in Firebase.")
                }
                7 -> {
                    vm.setAuthError("Network error during Google Sign-In. Check your internet.")
                }
                else -> {
                    vm.setAuthError("Google Sign-In failed (code ${e.statusCode}). Please try again.")
                }
            }
        }
    }

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && vm.state.value.settings.dailyReminderEnabled) {
            WatchReminderHelper.setDailyReminder(this, true)
        }
    }

    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        runCatching {
            contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        }.onSuccess { text ->
            if (!text.isNullOrBlank()) vm.prepareImport(text) else vm.showToast("Empty backup file")
        }.onFailure {
            vm.showToast("Could not read file")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        configureCoil()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        applyDisplayRefreshRate(vm.state.value.settings.refreshRateMode)
        handleIncomingIntent(intent)

        if (vm.state.value.settings.notificationsEnabled &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !WatchReminderHelper.canPostNotifications(this)
        ) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val s = vm.state.value
                when {
                    s.showUpdatePopup && !s.isDownloadingUpdate -> vm.dismissUpdatePopup()
                    s.showAuthDialog -> vm.setShowAuthDialog(false)
                    s.showManualAddDialog -> vm.setShowManualAdd(false)
                    s.pendingImport != null -> vm.dismissImport()
                    s.selectedMovieId != null || s.previewMovie != null -> vm.closeDetail()
                    s.activeTab != NavTab.HOME -> vm.selectTab(NavTab.HOME)
                    else -> finish()
                }
            }
        })

        setContent {
            val state by vm.state.collectAsStateWithLifecycle()

            LaunchedEffect(state.settings.refreshRateMode) {
                applyDisplayRefreshRate(state.settings.refreshRateMode)
            }

            LaunchedEffect(state.toastMessage) {
                val msg = state.toastMessage ?: return@LaunchedEffect
                Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                vm.clearToast()
            }

            CineVaultTheme(themeMode = state.settings.themeMode) {
                val c = LocalCvColors.current

                SideEffect {
                    @Suppress("DEPRECATION")
                    window.statusBarColor = c.bg.toArgb()
                    @Suppress("DEPRECATION")
                    window.navigationBarColor = c.surface.toArgb()
                    WindowInsetsControllerCompat(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !c.isDark
                        isAppearanceLightNavigationBars = !c.isDark
                    }
                }

                val selectedMovie = state.selectedMovieId?.let { id ->
                    state.vault.find { it.id == id }
                }
                val activeDetailMovie = selectedMovie ?: state.previewMovie
                val detailInWatchlist = selectedMovie != null

                if (state.showAuthDialog) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(c.bg)
                            .statusBarsPadding()
                            .navigationBarsPadding()
                    ) {
                        com.cinevault.app.ui.screens.LoginScreen(
                            busy = state.authBusy,
                            message = state.authMessage,
                            isError = state.authIsError,
                            onGoogleSignIn = { launchNativeGoogleSignIn() },
                            onEmailLogin = { e, p -> vm.signInWithEmail(e, p) },
                            onEmailSignUp = { n, e, p -> vm.signUpWithEmail(n, e, p) },
                            onForgotPassword = { vm.sendPasswordReset(it) },
                            onBack = { vm.setShowAuthDialog(false) }
                        )
                    }
                } else if (activeDetailMovie != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(c.bg)
                            .statusBarsPadding()
                            .navigationBarsPadding()
                    ) {
                        DetailScreen(
                            movie = activeDetailMovie,
                            extras = state.detailExtras,
                            inWatchlist = detailInWatchlist,
                            onBack = { vm.closeDetail() },
                            onAddToWatchlist = { status -> haptic(); vm.addPreviewToWatchlist(status) },
                            onStatusChange = { haptic(); vm.updateStatus(activeDetailMovie.id, it) },
                            onToggleFavorite = { haptic(); vm.toggleFavorite(activeDetailMovie.id) },
                            onRatingChange = { haptic(); vm.updateRating(activeDetailMovie.id, it) },
                            onNotesChange = { vm.updateNotes(activeDetailMovie.id, it) },
                            onShareCard = { haptic(); vm.shareMovieCard(activeDetailMovie) },
                            onOpenUrl = { openExternalUrl(it) },
                            onRemindTonight = {
                                ensureNotificationPermission()
                                vm.scheduleTonightReminder(activeDetailMovie.title)
                            },
                            onDelete = { vm.deleteMovie(activeDetailMovie.id) },
                            onSelectSeason = { vm.selectSeason(activeDetailMovie.id, it) },
                            onToggleEpisode = { s, e -> haptic(); vm.toggleEpisode(activeDetailMovie.id, s, e) },
                            onMarkSeasonWatched = { s, w -> haptic(); vm.markSeasonWatched(activeDetailMovie.id, s, w) }
                        )
                    }
                } else {
                    Scaffold(
                        containerColor = c.bg,
                        contentWindowInsets = WindowInsets.systemBars,
                        bottomBar = {
                            val tabs = listOf(
                                Triple(NavTab.HOME, "Home", Pair(Icons.Rounded.Home, Icons.Outlined.Home)),
                                Triple(NavTab.SEARCH, "Search", Pair(Icons.Rounded.Search, Icons.Outlined.Search)),
                                Triple(NavTab.WATCHLIST, "Watchlist", Pair(Icons.Rounded.Bookmark, Icons.Outlined.BookmarkBorder)),
                                Triple(NavTab.SETTINGS, "Settings", Pair(Icons.Rounded.Tune, Icons.Outlined.Tune))
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(c.bg)
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                androidx.compose.foundation.layout.Row(
                                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceEvenly,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(22.dp))
                                        .background(c.surface)
                                        .border(1.dp, c.border, androidx.compose.foundation.shape.RoundedCornerShape(22.dp))
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    tabs.forEach { (tab, label, icons) ->
                                        val selected = state.activeTab == tab
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                                                .background(
                                                    if (selected) c.primaryGradient
                                                    else androidx.compose.ui.graphics.Brush.horizontalGradient(
                                                        listOf(androidx.compose.ui.graphics.Color.Transparent, androidx.compose.ui.graphics.Color.Transparent)
                                                    )
                                                )
                                                .clickable {
                                                    haptic()
                                                    vm.selectTab(tab)
                                                }
                                                .padding(vertical = 8.dp),
                                            contentAlignment = androidx.compose.ui.Alignment.Center
                                        ) {
                                            Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                                                Icon(
                                                    imageVector = if (selected) icons.first else icons.second,
                                                    contentDescription = label,
                                                    tint = if (selected) androidx.compose.ui.graphics.Color.White else c.textSecondary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                androidx.compose.foundation.layout.Spacer(Modifier.height(2.dp))
                                                Text(
                                                    text = label,
                                                    color = if (selected) androidx.compose.ui.graphics.Color.White else c.textSecondary,
                                                    fontSize = 10.sp,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            Crossfade(
                                targetState = state.activeTab,
                                animationSpec = tween(140),
                                label = "tab"
                            ) { tab ->
                                when (tab) {
                                    NavTab.HOME -> HomeScreen(
                                        state = state,
                                        onOpenSearch = { vm.selectTab(NavTab.SEARCH) },
                                        onOpenWatchlist = { vm.selectTab(NavTab.WATCHLIST) },
                                        onOpenSettings = { vm.selectTab(NavTab.SETTINGS) },
                                        onOpenAuth = { vm.setShowAuthDialog(true) },
                                        onOpenGuide = { vm.openAppGuide() },
                                        onPickRandom = { haptic(); vm.pickRandomMovie() },
                                        onRefresh = { vm.loadHomeData(forceRefresh = true) },
                                        onOpenPreview = { item -> vm.openPreview(item) },
                                        onQuickAdd = { item -> haptic(); vm.addFromSearch(item, false) },
                                        onOpenDetail = { vm.openDetail(it) },
                                        onIncrementEpisode = { haptic(); vm.incrementEpisode(it) }
                                    )
                                    NavTab.SEARCH -> SearchScreen(
                                        state = state,
                                        onQueryChange = { vm.onSearchQueryChange(it) },
                                        onFilterChange = { vm.setSearchFilter(it) },
                                        onOpenPreview = { item -> vm.openPreview(item) },
                                        onQuickAdd = { item -> haptic(); vm.addFromSearch(item, false) },
                                        onOpenManualAdd = { vm.setShowManualAdd(true) }
                                    )
                                    NavTab.WATCHLIST -> WatchlistScreen(
                                        state = state,
                                        onFilterChange = { vm.setWatchlistFilter(it) },
                                        onSortChange = { vm.setWatchlistSort(it) },
                                        onToggleViewMode = { haptic(); vm.toggleViewMode() },
                                        onOpenDetail = { vm.openDetail(it) },
                                        onGoSearch = { vm.selectTab(NavTab.SEARCH) }
                                    )
                                    NavTab.SETTINGS -> SettingsScreen(
                                        state = state,
                                        deviceMaxHz = deviceMaxHz,
                                        onOpenAuth = { vm.setShowAuthDialog(true) },
                                        onSyncNow = { vm.syncFromCloud() },
                                        onLogout = {
                                            googleSignInClient.signOut()
                                            vm.logout()
                                        },
                                        onCheckUpdate = { vm.checkForUpdates(silent = false) },
                                        onOpenUpdatePopup = { vm.openUpdatePopup() },
                                        onOpenReleasesPage = {
                                            openExternalUrl("https://github.com/Shashwat0213/CINEVAULT/releases")
                                        },
                                        onOpenGuide = { vm.openAppGuide() },
                                        onThemeModeChange = { haptic(); vm.setThemeMode(it) },
                                        onShareVaultCard = { haptic(); vm.shareVaultSummaryCard() },
                                        onShareWebsite = { haptic(); vm.shareAppWebsite() },
                                        onRefreshRateChange = { haptic(); vm.setRefreshRateMode(it) },
                                        onToggleNotifications = {
                                            if (it) ensureNotificationPermission()
                                            vm.toggleNotifications(it)
                                        },
                                        onToggleDailyReminder = {
                                            if (it) ensureNotificationPermission()
                                            vm.toggleDailyReminder(it)
                                        },
                                        onToggleHaptics = { vm.toggleHaptics(it) },
                                        onClearCache = { clearImageCache() },
                                        onExportBackup = { exportBackup() },
                                        onImportBackup = { importLauncher.launch("application/json") }
                                    )
                                }
                            }
                        }
                    }
                }

                // Dialogs
                if (state.showAppGuide && !state.showUpdatePopup && !state.showAuthDialog) {
                    com.cinevault.app.ui.components.AppGuideDialog(
                        onDismiss = { vm.dismissAppGuide() }
                    )
                }

                if (state.showUpdatePopup && state.updateInfo != null) {
                    UpdateAvailableDialog(
                        info = state.updateInfo!!,
                        isDownloading = state.isDownloadingUpdate,
                        downloadProgress = state.downloadProgress,
                        isDownloaded = state.downloadedUpdateFile != null,
                        errorMessage = state.updateInstallError,
                        onUpdateNow = { triggerUpdateFlow() },
                        onOpenGitHub = { openExternalUrl(state.updateInfo!!.htmlUrl) },
                        onDismiss = { vm.dismissUpdatePopup() }
                    )
                }

                if (state.showManualAddDialog) {
                    ManualAddDialog(
                        onAdd = { t, y, ty, g, n -> vm.addManual(t, y, ty, g, n) },
                        onDismiss = { vm.setShowManualAdd(false) }
                    )
                }

                state.pendingImport?.let { summary ->
                    ImportBackupDialog(
                        summary = summary,
                        onMerge = { vm.applyImport(replace = false) },
                        onReplace = { vm.applyImport(replace = true) },
                        onDismiss = { vm.dismissImport() }
                    )
                }
            }
        }
    }

    private fun launchNativeGoogleSignIn() {
        vm.setAuthBusy(true, "Opening Google Account Picker…")
        runCatching {
            googleSignInClient.signOut().addOnCompleteListener {
                googleSignInLauncher.launch(googleSignInClient.signInIntent)
            }
        }.onFailure { err ->
            vm.setAuthError("Could not launch Google Sign-In: ${err.message ?: "unknown error"}")
        }
    }

    private fun triggerUpdateFlow() {
        vm.startUpdateDownload(
            onNeedPermission = {
                pendingInstallAfterPermission = true
                vm.setUpdateInstallError("Allow 'Install unknown apps' for CineVault, then tap Install Update Now.")
                vm.updater.openUnknownSourcesSettings(this)
            },
            onReadyToInstall = { apkFile ->
                runOnUiThread {
                    vm.updater.launchInstaller(apkFile, this)
                        .onFailure { err ->
                            vm.setUpdateInstallError(err.message ?: "Could not open installer. Try GitHub Release.")
                        }
                }
            }
        )
    }

    override fun onResume() {
        super.onResume()
        applyDisplayRefreshRate(vm.state.value.settings.refreshRateMode)
        vm.refreshHomeIfStale()
        if (pendingInstallAfterPermission && vm.updater.canRequestPackageInstalls()) {
            pendingInstallAfterPermission = false
            triggerUpdateFlow()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val uri = intent?.data ?: return
        if (!uri.scheme.equals("cinevault", ignoreCase = true)) return
        when (uri.host?.lowercase()) {
            "auth" -> vm.handleGoogleOAuthCallback(uri)
            "shortcut" -> when (uri.lastPathSegment?.lowercase()) {
                "search" -> vm.selectTab(NavTab.SEARCH)
                "vault" -> vm.selectTab(NavTab.WATCHLIST)
                "random" -> vm.pickRandomMovie()
            }
        }
    }

    private fun configureCoil() {
        val loader = ImageLoader.Builder(this)
            .allowRgb565(true)
            .crossfade(120)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "image_cache"))
                    .maxSizeBytes(100L * 1024L * 1024L)
                    .build()
            }
            .build()
        Coil.setImageLoader(loader)
    }

    private fun clearImageCache() {
        Coil.imageLoader(this).memoryCache?.clear()
        File(cacheDir, "image_cache").deleteRecursively()
        vm.showToast("Image cache cleared")
    }

    private fun exportBackup() {
        runCatching {
            val json = vm.buildExportJson()
            val dir = File(cacheDir, "exports").apply { mkdirs() }
            dir.listFiles()?.forEach { runCatching { it.delete() } }
            val file = File(dir, "cinevault-backup-${System.currentTimeMillis()}.json")
            file.writeText(json)
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "Save or Share Backup"))
        }.onFailure {
            vm.showToast("Export failed")
        }
    }

    private fun ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !WatchReminderHelper.canPostNotifications(this)
        ) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun haptic() {
        if (vm.state.value.settings.hapticsEnabled) {
            window.decorView.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
    }

    private fun applyDisplayRefreshRate(mode: String) {
        val currentDisplay: Display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display ?: return
        } else {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay ?: return
        }
        val modes = currentDisplay.supportedModes
        if (modes.isEmpty()) return
        deviceMaxHz = modes.maxOf { it.refreshRate }.roundToInt()

        val activeMode = currentDisplay.mode
        val sameRes = modes.filter {
            it.physicalWidth == activeMode.physicalWidth && it.physicalHeight == activeMode.physicalHeight
        }.ifEmpty { modes.toList() }

        val targetMode = when (mode) {
            "60" -> sameRes.minByOrNull { kotlin.math.abs(it.refreshRate - 60f) }
            "90" -> sameRes.minByOrNull { kotlin.math.abs(it.refreshRate - 90f) }
            else -> sameRes.maxByOrNull { it.refreshRate }
        } ?: return

        val attrs = window.attributes
        if (attrs.preferredDisplayModeId != targetMode.modeId) {
            attrs.preferredDisplayModeId = targetMode.modeId
            window.attributes = attrs
        }
    }

    private fun openExternalUrl(url: String) {
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure {
            vm.showToast("Could not open link")
        }
    }
}
