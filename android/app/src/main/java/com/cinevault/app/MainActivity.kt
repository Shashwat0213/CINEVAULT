package com.cinevault.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Display
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.cinevault.app.data.AppPrefs
import com.cinevault.app.data.AppUpdateInfo
import com.cinevault.app.data.AppUpdater
import com.cinevault.app.data.WatchReminderHelper
import com.cinevault.app.ui.AndroidSettingsDialog
import com.cinevault.app.ui.UpdateAvailableDialog
import com.cinevault.app.web.CineVaultJsBridge
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.util.UUID
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {

    private val websiteUrl = "https://shashwat0213.github.io/CINEVAULT/"
    private val authBridgeUrl = "https://shashwat0213.github.io/CINEVAULT/auth-bridge.html"
    private val releasesPageUrl = "https://github.com/Shashwat0213/CINEVAULT/releases"

    private lateinit var prefs: AppPrefs
    private lateinit var updater: AppUpdater

    private var webView: WebView? = null
    private var fileUploadCallback: ValueCallback<Array<Uri>>? = null
    private var pendingShortcut: String? = null
    private var pendingAuthTokens: Pair<String, String>? = null
    private var lastBackPressMs = 0L

    // Reactive UI state for lightweight native overlays
    private var showSplash by mutableStateOf(true)
    private var showSettingsDialog by mutableStateOf(false)
    private var showUpdateDialog by mutableStateOf(false)
    private var updateInfo by mutableStateOf<AppUpdateInfo?>(null)
    private var isCheckingUpdate by mutableStateOf(false)
    private var updateMessage by mutableStateOf<String?>(null)
    private var isDownloadingUpdate by mutableStateOf(false)
    private var downloadProgress by mutableFloatStateOf(0f)
    private var downloadError by mutableStateOf<String?>(null)
    private var notificationsEnabled by mutableStateOf(true)
    private var dailyReminderEnabled by mutableStateOf(false)
    private var refreshRateMode by mutableStateOf("auto")
    private var deviceMaxHz by mutableIntStateOf(60)
    private var pendingInstallAfterPermission by mutableStateOf(false)

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (dailyReminderEnabled) {
                WatchReminderHelper.setDailyReminder(this, true)
            }
            val info = updateInfo
            if (info?.isUpdateAvailable == true && notificationsEnabled) {
                WatchReminderHelper.showNotification(
                    this,
                    "🚀 CineVault v${info.latestVersion} Available",
                    "Tap to open CineVault and update to the latest version.",
                    WatchReminderHelper.CHANNEL_UPDATES
                )
            }
        }
    }

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val callback = fileUploadCallback
        fileUploadCallback = null
        if (callback == null) return@registerForActivityResult
        val uris = WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data)
        callback.onReceiveValue(uris)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        prefs = AppPrefs(this)
        updater = AppUpdater(this)
        notificationsEnabled = prefs.notificationsEnabled
        dailyReminderEnabled = prefs.dailyReminderEnabled
        refreshRateMode = prefs.refreshRateMode

        WatchReminderHelper.ensureChannels(this)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        applySystemBars("#08060f", false)
        applyDisplayRefreshRate(refreshRateMode)

        if (notificationsEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !WatchReminderHelper.canPostNotifications(this)
        ) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        handleIncomingIntent(intent)

        // Smooth hardware back button: close modal -> go back -> double-tap exit
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    showUpdateDialog && !isDownloadingUpdate -> showUpdateDialog = false
                    showSettingsDialog -> showSettingsDialog = false
                    webView != null -> {
                        webView?.evaluateJavascript(
                            "if (typeof window.__CV_HANDLE_BACK__ === 'function') { window.__CV_HANDLE_BACK__(); } else { window.AndroidNative.onBackResult(false); }",
                            null
                        )
                    }
                    else -> finish()
                }
            }
        })

        // Safety fallback so splash never stays stuck if network is slow
        window.decorView.postDelayed({ showSplash = false }, 4500L)

        // Automatic startup update check + popup + notification
        checkForUpdates(silent = true)

        setContent {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF08060F))
                    .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.ime))
            ) {
                AndroidView(
                    factory = { ctx -> createWebView(ctx) },
                    modifier = Modifier.fillMaxSize()
                )

                // Exact obsidian CINEVAULT opening loader fading smoothly into the live website
                AnimatedVisibility(
                    visible = showSplash,
                    exit = fadeOut(animationSpec = tween(350))
                ) {
                    CineVaultSplashOverlay()
                }
            }

            if (showUpdateDialog && updateInfo != null) {
                UpdateAvailableDialog(
                    info = updateInfo!!,
                    isDownloading = isDownloadingUpdate,
                    downloadProgress = downloadProgress,
                    errorMessage = downloadError,
                    onDownloadAndInstall = { startUpdateDownload(updateInfo!!) },
                    onOpenReleasePage = { openExternalUrl(updateInfo!!.htmlUrl) },
                    onDismiss = { showUpdateDialog = false }
                )
            }

            if (showSettingsDialog) {
                AndroidSettingsDialog(
                    updateInfo = updateInfo,
                    isCheckingUpdate = isCheckingUpdate,
                    updateMessage = updateMessage,
                    notificationsEnabled = notificationsEnabled,
                    dailyReminderEnabled = dailyReminderEnabled,
                    refreshRateMode = refreshRateMode,
                    deviceMaxHz = deviceMaxHz,
                    onCheckUpdate = { checkForUpdates(silent = false) },
                    onOpenUpdateDialog = {
                        showSettingsDialog = false
                        downloadError = null
                        showUpdateDialog = true
                    },
                    onOpenReleasesPage = { openExternalUrl(releasesPageUrl) },
                    onToggleNotifications = { enabled ->
                        notificationsEnabled = enabled
                        prefs.notificationsEnabled = enabled
                        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !WatchReminderHelper.canPostNotifications(this@MainActivity)
                        ) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    onToggleDailyReminder = { enabled ->
                        dailyReminderEnabled = enabled
                        prefs.dailyReminderEnabled = enabled
                        WatchReminderHelper.setDailyReminder(this@MainActivity, enabled)
                        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !WatchReminderHelper.canPostNotifications(this@MainActivity)
                        ) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        showToast(if (enabled) "Daily 8:30 PM reminder enabled" else "Daily reminder disabled")
                    },
                    onSelectRefreshRate = { mode ->
                        refreshRateMode = mode
                        prefs.refreshRateMode = mode
                        applyDisplayRefreshRate(mode)
                        val label = when (mode) {
                            "90" -> "90 Hz"
                            "60" -> "60 Hz"
                            else -> "Auto (${deviceMaxHz}Hz)"
                        }
                        showToast("Refresh rate: $label")
                    },
                    onClearCache = {
                        webView?.clearCache(true)
                        showToast("Web cache cleared! Reloading…")
                        showSettingsDialog = false
                        loadCineVault()
                    },
                    onDismiss = { showSettingsDialog = false }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        webView?.onResume()
        webView?.resumeTimers()
        applyDisplayRefreshRate(refreshRateMode)
        if (pendingInstallAfterPermission && updater.canRequestPackageInstalls()) {
            pendingInstallAfterPermission = false
            updateInfo?.let { startUpdateDownload(it) }
        }
    }

    override fun onPause() {
        webView?.onPause()
        CookieManager.getInstance().flush()
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onDestroy() {
        webView?.let { wv ->
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.stopLoading()
            wv.destroy()
        }
        webView = null
        super.onDestroy()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(context: android.content.Context): WebView {
        return WebView(context).apply {
            setBackgroundColor(AndroidColor.parseColor("#08060F"))
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                @Suppress("DEPRECATION")
                databaseEnabled = true
                useWideViewPort = true
                loadWithOverviewMode = true
                setSupportZoom(false)
                builtInZoomControls = false
                displayZoomControls = false
                mediaPlaybackRequiresUserGesture = false
                allowFileAccess = true
                allowContentAccess = true
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                cacheMode = if (isOnline()) WebSettings.LOAD_DEFAULT else WebSettings.LOAD_CACHE_ELSE_NETWORK
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    offscreenPreRaster = true
                }
                userAgentString = "$userAgentString CineVaultAndroid/${BuildConfig.VERSION_NAME}"
            }

            val currentWebView = this
            CookieManager.getInstance().apply {
                setAcceptCookie(true)
                setAcceptThirdPartyCookies(currentWebView, true)
            }

            addJavascriptInterface(buildJsBridge(), CineVaultJsBridge.BRIDGE_NAME)

            webViewClient = object : WebViewClient() {
                override fun onPageCommitVisible(view: WebView?, url: String?) {
                    super.onPageCommitVisible(view, url)
                    view?.evaluateJavascript(CineVaultJsBridge.buildInjectScript(), null)
                    showSplash = false
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    view?.evaluateJavascript(CineVaultJsBridge.buildInjectScript(), null)
                    showSplash = false
                    deliverPendingAuthTokens()
                    deliverPendingShortcut()
                }

                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val uri = request?.url ?: return false
                    val scheme = uri.scheme.orEmpty().lowercase()
                    if (scheme == "cinevault") {
                        handleDeepLink(uri)
                        return true
                    }
                    if (scheme == "http" || scheme == "https") {
                        val host = uri.host.orEmpty().lowercase()
                        val path = uri.path.orEmpty()
                        if (host == "shashwat0213.github.io" && path.startsWith("/CINEVAULT")) {
                            return false
                        }
                        openExternalUrl(uri.toString())
                        return true
                    }
                    runCatching { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                    return true
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    super.onReceivedError(view, request, error)
                    if (request?.isForMainFrame == true && !isOnline()) {
                        showSplash = false
                        view?.loadUrl("file:///android_asset/offline.html")
                    }
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?
                ): Boolean {
                    fileUploadCallback?.onReceiveValue(null)
                    fileUploadCallback = filePathCallback
                    return runCatching {
                        val intent = fileChooserParams?.createIntent() ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            type = "application/json"
                        }
                        fileChooserLauncher.launch(intent)
                        true
                    }.getOrElse {
                        fileUploadCallback = null
                        false
                    }
                }
            }

            webView = this
            loadUrl(websiteUrl)
        }
    }

    private fun buildJsBridge(): CineVaultJsBridge {
        return CineVaultJsBridge(
            onStartGoogleSignIn = { runOnUiThread { openGoogleAuthInBrowser() } },
            onOpenAndroidSettings = { runOnUiThread { showSettingsDialog = true } },
            onCheckForUpdates = { runOnUiThread { checkForUpdates(silent = false) } },
            onSyncTheme = { bgHex, isLight -> runOnUiThread { applySystemBars(bgHex, isLight) } },
            onShareText = { title, text -> runOnUiThread { sharePlainText(title, text) } },
            onExportJson = { filename, content -> runOnUiThread { exportJsonFile(filename, content) } },
            onShowNotification = { title, body, channelId ->
                runOnUiThread {
                    if (notificationsEnabled) {
                        WatchReminderHelper.showNotification(this, title, body, channelId)
                    }
                }
            },
            onHaptic = {
                runOnUiThread {
                    webView?.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                }
            },
            onReloadApp = { runOnUiThread { loadCineVault() } },
            onBackExhausted = { closedModal ->
                runOnUiThread {
                    if (closedModal) return@runOnUiThread
                    val wv = webView
                    if (wv != null && wv.canGoBack()) {
                        wv.goBack()
                    } else {
                        val now = System.currentTimeMillis()
                        if (now - lastBackPressMs < 2000L) {
                            finish()
                        } else {
                            lastBackPressMs = now
                            showToast("Press back again to exit")
                        }
                    }
                }
            }
        )
    }

    private fun loadCineVault() {
        webView?.let { wv ->
            wv.settings.cacheMode = if (isOnline()) WebSettings.LOAD_DEFAULT else WebSettings.LOAD_CACHE_ELSE_NETWORK
            wv.loadUrl(websiteUrl)
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme.equals("cinevault", ignoreCase = true)) {
            handleDeepLink(data)
        }
    }

    private fun handleDeepLink(uri: Uri) {
        when (uri.host?.lowercase()) {
            "shortcut" -> {
                pendingShortcut = uri.lastPathSegment?.lowercase()
                deliverPendingShortcut()
            }
            "auth" -> {
                val cancelled = uri.getQueryParameter("cancelled") == "1"
                if (cancelled) {
                    prefs.pendingGoogleState = ""
                    showToast("Google Sign-In cancelled")
                    return
                }
                val fragmentParams = parseFragmentParams(uri.fragment.orEmpty())
                val idToken = fragmentParams["id_token"].orEmpty().ifBlank { uri.getQueryParameter("id_token").orEmpty() }
                val accessToken = fragmentParams["access_token"].orEmpty().ifBlank { uri.getQueryParameter("access_token").orEmpty() }
                val state = fragmentParams["state"].orEmpty().ifBlank { uri.getQueryParameter("state").orEmpty() }
                val expectedState = prefs.pendingGoogleState
                prefs.pendingGoogleState = ""

                if (expectedState.isNotBlank() && state != expectedState) {
                    showToast("Sign-In session expired. Please try again.")
                    return
                }
                if (idToken.isBlank() && accessToken.isBlank()) {
                    showToast("No sign-in token received. Please try again.")
                    return
                }
                pendingAuthTokens = idToken to accessToken
                deliverPendingAuthTokens()
            }
        }
    }

    private fun deliverPendingAuthTokens() {
        val tokens = pendingAuthTokens ?: return
        val wv = webView ?: return
        pendingAuthTokens = null
        val idJson = JSONObject.quote(tokens.first)
        val accessJson = JSONObject.quote(tokens.second)
        wv.evaluateJavascript(
            "if (window.__CV_COMPLETE_GOOGLE_SIGNIN__) { window.__CV_COMPLETE_GOOGLE_SIGNIN__($idJson, $accessJson); }",
            null
        )
    }

    private fun deliverPendingShortcut() {
        val action = pendingShortcut ?: return
        val wv = webView ?: return
        pendingShortcut = null
        val btnId = when (action) {
            "search" -> "heroSearchBtn"
            "random" -> "heroRandomBtn"
            "vault" -> "heroVaultBtn"
            else -> return
        }
        wv.postDelayed({
            wv.evaluateJavascript("document.getElementById('$btnId')?.click();", null)
        }, 400L)
    }

    private fun openGoogleAuthInBrowser() {
        val nonce = UUID.randomUUID().toString()
        prefs.pendingGoogleState = nonce
        val url = "$authBridgeUrl?state=${Uri.encode(nonce)}"
        openExternalUrl(url)
    }

    private fun checkForUpdates(silent: Boolean) {
        if (isCheckingUpdate) return
        isCheckingUpdate = true
        if (!silent) updateMessage = "Checking GitHub Releases…"
        lifecycleScope.launch {
            val result = updater.checkForUpdates()
            isCheckingUpdate = false
            result.onSuccess { info ->
                updateInfo = info
                if (info.isUpdateAvailable) {
                    updateMessage = "New version v${info.latestVersion} available!"
                    downloadError = null
                    showUpdateDialog = true
                    if (notificationsEnabled) {
                        WatchReminderHelper.showNotification(
                            this@MainActivity,
                            "🚀 CineVault v${info.latestVersion} Available",
                            "Tap to open CineVault and install the latest update.",
                            WatchReminderHelper.CHANNEL_UPDATES
                        )
                    }
                } else {
                    updateMessage = "You're up to date (v${BuildConfig.VERSION_NAME})"
                    if (!silent) showToast(updateMessage!!)
                }
            }.onFailure { err ->
                updateMessage = err.message ?: "Could not check for updates"
                if (!silent) showToast(updateMessage!!)
            }
        }
    }

    private fun startUpdateDownload(info: AppUpdateInfo) {
        if (info.downloadUrl.isBlank()) {
            openExternalUrl(info.htmlUrl)
            return
        }
        if (!updater.canRequestPackageInstalls()) {
            pendingInstallAfterPermission = true
            showToast("Allow 'Install unknown apps' for CineVault, then return")
            updater.openUnknownSourcesSettings()
            return
        }
        isDownloadingUpdate = true
        downloadProgress = 0f
        downloadError = null
        lifecycleScope.launch {
            val result = updater.downloadAndInstallApk(
                downloadUrl = info.downloadUrl,
                versionLabel = info.latestVersion,
                onProgress = { p -> runOnUiThread { downloadProgress = p } }
            )
            isDownloadingUpdate = false
            result.onSuccess {
                showUpdateDialog = false
            }.onFailure { err ->
                downloadError = err.message ?: "Download failed. Try opening GitHub Release."
            }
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

    private fun applySystemBars(bgHex: String, isLight: Boolean) {
        val parsed = runCatching { AndroidColor.parseColor(bgHex) }
            .getOrDefault(AndroidColor.parseColor("#08060F"))
        @Suppress("DEPRECATION")
        window.statusBarColor = parsed
        @Suppress("DEPRECATION")
        window.navigationBarColor = parsed
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = isLight
            isAppearanceLightNavigationBars = isLight
        }
    }

    private fun sharePlainText(title: String, text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        startActivity(Intent.createChooser(intent, title))
    }

    private fun exportJsonFile(filename: String, content: String) {
        runCatching {
            val safeName = filename.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .ifBlank { "cinevault-backup-${System.currentTimeMillis()}.json" }
            val dir = File(cacheDir, "exports").apply { mkdirs() }
            dir.listFiles()?.forEach { runCatching { it.delete() } }
            val file = File(dir, safeName)
            file.writeText(content)
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, safeName)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "Save or Share Backup"))
        }.onFailure {
            showToast("Backup export failed: ${it.message}")
        }
    }

    private fun openExternalUrl(url: String) {
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure {
            showToast("Could not open link")
        }
    }

    private fun isOnline(): Boolean {
        val cm = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun parseFragmentParams(fragment: String): Map<String, String> {
        if (fragment.isBlank()) return emptyMap()
        return fragment.split("&").mapNotNull { part ->
            val idx = part.indexOf('=')
            if (idx <= 0) null
            else Uri.decode(part.substring(0, idx)) to Uri.decode(part.substring(idx + 1))
        }.toMap()
    }

    private fun showToast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }
}

@androidx.compose.runtime.Composable
private fun CineVaultSplashOverlay() {
    val transition = rememberInfiniteTransition(label = "splash")
    val barOffset by transition.animateFloat(
        initialValue = -90f,
        targetValue = 220f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bar"
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF08060F)),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "CINEVAULT",
                style = TextStyle(
                    fontSize = 38.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 8.sp,
                    brush = Brush.linearGradient(
                        listOf(Color(0xFFFFB800), Color(0xFFA855F7))
                    )
                )
            )
            Spacer(Modifier.height(18.dp))
            Box(
                modifier = Modifier
                    .width(220.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(Color.White.copy(alpha = 0.08f))
            ) {
                Box(
                    modifier = Modifier
                        .offset(x = barOffset.dp)
                        .width(88.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(99.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFFFFB800), Color(0xFFA855F7))
                            )
                        )
                )
            }
        }
    }
}
