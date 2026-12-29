package com.cinevault.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import coil.Coil
import coil.annotation.ExperimentalCoilApi
import coil.compose.AsyncImage
import com.cinevault.app.BuildConfig
import com.cinevault.app.data.AccentTheme
import com.cinevault.app.data.CineVaultConfig
import com.cinevault.app.data.WatchGoal
import com.cinevault.app.ui.components.GoogleLogoIcon
import com.cinevault.app.ui.components.SectionHeader
import com.cinevault.app.ui.components.safeOpenUrl
import com.cinevault.app.ui.components.sharePlainText
import com.cinevault.app.ui.theme.CvStrings
import com.cinevault.app.ui.theme.LocalCinePalette
import com.cinevault.app.ui.theme.accentPair
import com.cinevault.app.viewmodel.CineVaultViewModel
import com.cinevault.app.viewmodel.VaultUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalCoilApi::class)
@Composable
fun ProfileScreen(
    state: VaultUiState,
    strings: CvStrings,
    vm: CineVaultViewModel,
    detectedMaxRefreshHz: Int = 60,
    onOpenAuth: () -> Unit,
    onNotify: (String) -> Unit
) {
    val p = LocalCinePalette.current
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val context = LocalContext.current
    var showAddGoalDialog by remember { mutableStateOf(false) }
    var pendingDailyAfterGrant by remember { mutableStateOf(false) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            vm.toggleNotifications(true)
            if (pendingDailyAfterGrant) {
                pendingDailyAfterGrant = false
                vm.toggleDailyReminder(true)
            }
        } else {
            pendingDailyAfterGrant = false
            onNotify("Notification permission denied")
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val json = vm.buildExportJson()
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
            }
            onNotify("✓ Backup exported")
        }.onFailure {
            onNotify("Export failed: ${it.message ?: "error"}")
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            if (raw.isNullOrBlank()) onNotify("Selected file is empty") else vm.parseImportJson(raw)
        }.onFailure {
            onNotify("Could not read file")
        }
    }

    val watched = remember(state.vault) { state.vault.filter { it.status == "watched" } }
    val totalHours = remember(watched) { watched.sumOf { if (it.runtime > 0) it.runtime else 0 } / 60 }
    val avgRating = remember(state.vault) {
        val rated = state.vault.filter { it.userRating > 0 }
        if (rated.isEmpty()) 0.0 else rated.sumOf { it.userRating } / rated.size
    }
    val topGenres = remember(state.allGenres) { state.allGenres.take(4) }
    val wrapUp = remember(state.vault, state.watchHistory) { vm.currentYearWrapUp() }
    val unlockedCount = state.achievements.size

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Color.Transparent),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "title") {
            Text(strings.profile, color = p.text, fontWeight = FontWeight.Black, fontSize = 26.sp)
        }

        // 1. Account & Cloud Sync
        item(key = "account") {
            val user = state.authUser
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(p.cardRadius.coerceAtLeast(14.dp)))
                    .background(p.surface)
                    .border(1.dp, p.border, RoundedCornerShape(p.cardRadius.coerceAtLeast(14.dp)))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (user != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(p.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                user.displayName.firstOrNull()?.uppercase() ?: "U",
                                color = onPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Black
                            )
                            if (user.photoUrl.isNotBlank()) {
                                AsyncImage(
                                    model = user.photoUrl,
                                    contentDescription = user.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize().clip(CircleShape)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                user.displayName.ifBlank { "CineVault User" },
                                color = p.text,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(user.email, color = p.textDim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                state.syncStatus,
                                color = when {
                                    state.syncStatus.startsWith("Synced") -> p.success
                                    state.syncStatus.contains("fail", ignoreCase = true) -> p.danger
                                    else -> p.primary
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { vm.syncWithCloud(pullFirst = true) },
                            enabled = !state.isSyncing,
                            colors = ButtonDefaults.buttonColors(containerColor = p.primary, contentColor = onPrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            if (state.isSyncing) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = onPrimary)
                            } else {
                                Icon(Icons.Rounded.CloudSync, contentDescription = null, modifier = Modifier.size(17.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(if (state.isSyncing) "Syncing…" else "Sync Now", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { vm.signOut() },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(16.dp), tint = p.danger)
                            Spacer(Modifier.width(4.dp))
                            Text("Logout", color = p.danger, fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(44.dp).clip(CircleShape).background(p.surfaceHigh),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = p.primary)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Local Mode", color = p.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text("Sign in to sync with CineVault Web", color = p.textDim, fontSize = 12.sp)
                        }
                    }
                    Button(
                        onClick = onOpenAuth,
                        colors = ButtonDefaults.buttonColors(containerColor = p.primary, contentColor = onPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Sign In / Continue with Google", fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }

        // 2. App Updates (Moved right near the TOP as requested!)
        item(key = "updates") {
            val info = state.updateInfo
            val hasUpdate = info?.isUpdateAvailable == true
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(p.cardRadius.coerceAtLeast(14.dp)))
                    .background(p.surface)
                    .border(1.dp, if (hasUpdate) p.primary.copy(alpha = 0.6f) else p.border, RoundedCornerShape(p.cardRadius.coerceAtLeast(14.dp)))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (hasUpdate) p.primary.copy(alpha = 0.18f) else p.surfaceHigh),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (hasUpdate) Icons.Rounded.SystemUpdate else Icons.Rounded.Verified,
                            contentDescription = null,
                            tint = if (hasUpdate) p.primary else p.success,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            when {
                                hasUpdate -> "Update v${info!!.latestVersion} Available!"
                                info != null -> "Up to date • v${BuildConfig.VERSION_NAME}"
                                else -> "App Update • v${BuildConfig.VERSION_NAME}"
                            },
                            color = if (hasUpdate) p.primary else p.text,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Text(
                            if (hasUpdate && info!!.apkSizeBytes > 0L)
                                "${"%.1f".format(info.apkSizeBytes / (1024f * 1024f))} MB • GitHub Release"
                            else "Check GitHub Releases for latest APK",
                            color = p.textDim,
                            fontSize = 11.sp
                        )
                    }
                    if (hasUpdate) {
                        Button(
                            onClick = {
                                if (info!!.downloadUrl.isNotBlank()) vm.downloadAndInstallUpdate()
                                else safeOpenUrl(context, info.htmlUrl)
                            },
                            enabled = !state.isDownloadingUpdate,
                            colors = ButtonDefaults.buttonColors(containerColor = p.primary, contentColor = onPrimary),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(if (state.isDownloadingUpdate) "…" else "Update", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                        }
                    } else {
                        OutlinedButton(
                            onClick = { vm.checkForUpdates(silent = false) },
                            enabled = !state.isCheckingUpdate,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(if (state.isCheckingUpdate) "…" else "Check", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
                if (state.isDownloadingUpdate) {
                    LinearProgressIndicator(
                        progress = { state.updateProgress },
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(99.dp)),
                        color = p.primary,
                        trackColor = p.surfaceHigh
                    )
                }
            }
        }

        // 3. Stats & Share Wrapped (combined cleanly)
        item(key = "stats") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(p.cardRadius.coerceAtLeast(14.dp)))
                    .background(p.surface)
                    .border(1.dp, p.border, RoundedCornerShape(p.cardRadius.coerceAtLeast(14.dp)))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.stats, color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    TextButton(
                        onClick = {
                            val summary = buildString {
                                appendLine("🎬 My ${wrapUp.year} CineVault Wrapped")
                                appendLine("Watched: ${wrapUp.watchedCount} titles (${wrapUp.totalHours}h)")
                                appendLine("Favorites: ${wrapUp.favoritesCount}")
                                if (wrapUp.topGenres.isNotEmpty()) appendLine("Top Genre: ${wrapUp.topGenres.first().first}")
                                wrapUp.topMovie?.let { appendLine("Top Rated: ${it.title} (${it.userRating}/5)") }
                            }
                            sharePlainText(context, "${wrapUp.year} CineVault Wrapped", summary)
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, tint = p.primary, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Share ${wrapUp.year}", color = p.primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProfileStatBox("Total", "${state.vault.size}", p.primary, Modifier.weight(1f))
                    ProfileStatBox("Watched", "${watched.size}", p.success, Modifier.weight(1f))
                    ProfileStatBox("Hours", "${totalHours}h", p.accent, Modifier.weight(1f))
                    ProfileStatBox("Avg ★", if (avgRating > 0) "%.1f".format(avgRating) else "—", Color(0xFFFFC933), Modifier.weight(1f))
                }
                if (topGenres.isNotEmpty()) {
                    val maxCount = topGenres.maxOf { it.second }.coerceAtLeast(1)
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        topGenres.forEach { (genre, count) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(genre, color = p.textDim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(80.dp))
                                Box(
                                    modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(99.dp)).background(p.surfaceHigh)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth((count.toFloat() / maxCount).coerceIn(0.06f, 1f))
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(99.dp))
                                            .background(Brush.horizontalGradient(listOf(p.primary, p.accent)))
                                    )
                                }
                                Text("$count", color = p.text, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(22.dp), textAlign = TextAlign.End)
                            }
                        }
                    }
                }
            }
        }

        // 4. Themes & Settings (single source of truth!)
        item(key = "settings") {
            SectionHeader(title = strings.settings)
            Spacer(Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(p.cardRadius.coerceAtLeast(14.dp)))
                    .background(p.surface)
                    .border(1.dp, p.border, RoundedCornerShape(p.cardRadius.coerceAtLeast(14.dp)))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 6 Accent Themes
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Accent Themes", color = p.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AccentTheme.STANDARD.forEach { theme ->
                            val (c1, c2, _) = accentPair(theme)
                            val selected = state.settings.accent.equals(theme.key, ignoreCase = true)
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.clickable { vm.setAccent(theme) }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Brush.linearGradient(listOf(c1, c2)))
                                        .border(if (selected) 2.5.dp else 1.dp, if (selected) p.text else p.border, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = Color(0xFF0A0614), modifier = Modifier.size(17.dp))
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(theme.displayName.split(" ").last(), color = if (selected) p.text else p.textMute, fontSize = 10.sp)
                            }
                        }
                    }
                }

                // 4 Special Themes
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Special Themes", color = p.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    AccentTheme.SPECIAL.chunked(2).forEach { rowThemes ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rowThemes.forEach { theme ->
                                val (c1, c2, _) = accentPair(theme)
                                val selected = state.settings.accent.equals(theme.key, ignoreCase = true)
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) p.primary.copy(alpha = 0.16f) else p.surfaceHigh)
                                        .border(if (selected) 1.5.dp else 1.dp, if (selected) p.primary else p.border, RoundedCornerShape(10.dp))
                                        .clickable { vm.setAccent(theme) }
                                        .padding(horizontal = 10.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Box(modifier = Modifier.size(14.dp).clip(CircleShape).background(Brush.linearGradient(listOf(c1, c2))))
                                    Text(theme.displayName, color = if (selected) p.primary else p.text, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = p.border)

                // Refresh Rate Selector (Auto / 90 Hz / 60 Hz)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Refresh Rate", color = p.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text("Device max: ${detectedMaxRefreshHz} Hz", color = p.textMute, fontSize = 11.sp)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("auto" to "Auto (${detectedMaxRefreshHz}Hz)", "90" to "90 Hz", "60" to "60 Hz").forEach { (key, label) ->
                            val selected = state.settings.refreshRateMode == key
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) p.primary else p.surfaceHigh)
                                    .clickable { vm.setRefreshRateMode(key) }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(label, color = if (selected) onPrimary else p.textDim, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }
                }

                HorizontalDivider(color = p.border)

                SettingsToggleRow(
                    icon = if (p.isDark) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                    title = "Light Mode",
                    subtitle = if (p.theme.isSpecial) "Custom palette active" else if (state.settings.lightMode) "Light" else "Dark cinema",
                    checked = !p.isDark,
                    onToggle = { vm.toggleLightMode() }
                )

                SettingsToggleRow(
                    icon = Icons.Rounded.NotificationsActive,
                    title = "Notifications",
                    subtitle = if (state.settings.notificationsEnabled) "Updates, badges & reminders" else "Muted",
                    checked = state.settings.notificationsEnabled,
                    onToggle = {
                        val next = !state.settings.notificationsEnabled
                        if (next && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                        ) {
                            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else vm.toggleNotifications(next)
                    }
                )

                SettingsToggleRow(
                    icon = Icons.Rounded.Alarm,
                    title = "Daily Reminder",
                    subtitle = if (state.settings.dailyReminderEnabled) "Every day at 8:30 PM" else "Off",
                    checked = state.settings.dailyReminderEnabled,
                    onToggle = {
                        val next = !state.settings.dailyReminderEnabled
                        if (next && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                        ) {
                            pendingDailyAfterGrant = true
                            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else vm.toggleDailyReminder(next)
                    }
                )

                SettingsToggleRow(
                    icon = Icons.Rounded.Translate,
                    title = "Language / भाषा",
                    subtitle = if (state.settings.language == "hi") "हिंदी" else "English",
                    checked = state.settings.language == "hi",
                    onToggle = { vm.toggleLanguage() }
                )

                SettingsToggleRow(
                    icon = Icons.Rounded.Vibration,
                    title = "Haptics",
                    subtitle = if (state.settings.hapticsEnabled) "Tactile taps on" else "Off",
                    checked = state.settings.hapticsEnabled,
                    onToggle = { vm.toggleHaptics() }
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            runCatching {
                                val loader = Coil.imageLoader(context)
                                loader.memoryCache?.clear()
                                loader.diskCache?.clear()
                            }
                            onNotify("✓ Image cache cleared")
                        }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Rounded.CleaningServices, contentDescription = null, tint = p.accent, modifier = Modifier.size(20.dp))
                    Text("Clear Image Cache", color = p.text, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = p.textMute)
                }
            }
        }

        // 5. Goals & Badges (combined compact card)
        item(key = "goals_badges") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(p.cardRadius.coerceAtLeast(14.dp)))
                    .background(p.surface)
                    .border(1.dp, p.border, RoundedCornerShape(p.cardRadius.coerceAtLeast(14.dp)))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Goals & Badges", color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                        Text("$unlockedCount / ${CineVaultConfig.ACHIEVEMENTS.size} badges unlocked", color = p.textMute, fontSize = 11.sp)
                    }
                    TextButton(onClick = { showAddGoalDialog = true }) {
                        Text("+ Goal", color = p.primary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }

                if (state.goals.isNotEmpty()) {
                    state.goals.forEach { goal ->
                        GoalRow(goal = goal, progress = vm.calculateGoalProgress(goal), onDelete = { vm.deleteGoal(goal.id) })
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CineVaultConfig.ACHIEVEMENTS.forEach { ach ->
                        val unlocked = state.achievements.containsKey(ach.id)
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(if (unlocked) p.primary.copy(alpha = 0.14f) else p.surfaceHigh)
                                .border(1.dp, if (unlocked) p.primary.copy(alpha = 0.5f) else p.border, RoundedCornerShape(99.dp))
                                .alpha(if (unlocked) 1f else 0.45f)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(ach.icon, fontSize = 13.sp)
                            Text(ach.name, color = if (unlocked) p.text else p.textDim, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // 6. Backup & Restore
        item(key = "backup") {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = {
                        val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                        exportLauncher.launch("cinevault-backup-$stamp.json")
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, tint = p.primary, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Export JSON", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Upload, contentDescription = null, tint = p.accent, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import JSON", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }

        item(key = "bottom_pad") { Spacer(Modifier.height(104.dp)) }
    }

    if (showAddGoalDialog) {
        var goalName by remember { mutableStateOf("") }
        var goalTarget by remember { mutableStateOf("25") }
        AlertDialog(
            onDismissRequest = { showAddGoalDialog = false },
            containerColor = p.surface,
            title = { Text("Add Watch Goal", color = p.primary, fontWeight = FontWeight.Black) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = goalName, onValueChange = { goalName = it },
                        label = { Text("Goal Name") }, placeholder = { Text("e.g. Watch 50 Movies") },
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = goalTarget, onValueChange = { goalTarget = it.filter(Char::isDigit).take(4) },
                        label = { Text("Target") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val t = goalTarget.toIntOrNull() ?: 0
                        if (goalName.trim().isNotEmpty() && t > 0) {
                            vm.addGoal(goalName.trim(), t)
                            showAddGoalDialog = false
                        }
                    },
                    enabled = goalName.trim().isNotEmpty() && (goalTarget.toIntOrNull() ?: 0) > 0,
                    colors = ButtonDefaults.buttonColors(containerColor = p.primary, contentColor = onPrimary)
                ) { Text("Save", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showAddGoalDialog = false }) { Text("Cancel", color = p.textDim) } }
        )
    }
}

@Composable
private fun ProfileStatBox(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    val p = LocalCinePalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(p.surfaceHigh)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, color = color, fontWeight = FontWeight.Black, fontSize = 17.sp)
        Text(label, color = p.textDim, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun GoalRow(goal: WatchGoal, progress: Int, onDelete: () -> Unit) {
    val p = LocalCinePalette.current
    val pct = if (goal.target <= 0) 0f else (progress.toFloat() / goal.target).coerceIn(0f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "${goal.name}  •  $progress/${goal.target} ${goal.unit}",
                color = p.text,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onDelete, modifier = Modifier.size(26.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Delete goal", tint = p.textMute, modifier = Modifier.size(16.dp))
            }
        }
        LinearProgressIndicator(
            progress = { pct },
            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(99.dp)),
            color = if (progress >= goal.target) p.success else p.primary,
            trackColor = p.surfaceHigh
        )
    }
}

@Composable
private fun SettingsToggleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onToggle: () -> Unit
) {
    val p = LocalCinePalette.current
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onToggle() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = p.primary, modifier = Modifier.size(20.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = p.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text(subtitle, color = p.textDim, fontSize = 11.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = { onToggle() },
            colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = p.primary)
        )
    }
}

@Composable
fun AuthDialog(
    state: VaultUiState,
    onDismiss: () -> Unit,
    onSignIn: (email: String, password: String) -> Unit,
    onSignUp: (name: String, email: String, password: String) -> Unit,
    onContinueWithGoogle: () -> Unit,
    onForgotPassword: (email: String) -> Unit,
    onClearMessage: () -> Unit
) {
    val p = LocalCinePalette.current
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    var isSignUp by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(24.dp))
                .background(if (p.isDark) Color(0xFF13131A) else p.surface)
                .border(1.dp, p.primary.copy(alpha = 0.25f), RoundedCornerShape(24.dp))
                .padding(horizontal = 22.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(if (isSignUp) "Join CineVault" else "Welcome Back", color = p.primary, fontWeight = FontWeight.Black, fontSize = 23.sp)
                    Text(
                        if (isSignUp) "Create an account to sync across Android & Web."
                        else "Login to continue your movie journey.",
                        color = p.textDim,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.TopEnd).size(30.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = p.textDim)
                }
            }

            if (isSignUp) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it; onClearMessage() },
                    placeholder = { Text("Your Name") }, singleLine = true,
                    shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()
                )
            }
            OutlinedTextField(
                value = email, onValueChange = { email = it; onClearMessage() },
                placeholder = { Text("Email Address") }, singleLine = true,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = password, onValueChange = { password = it; onClearMessage() },
                placeholder = { Text("Password") }, singleLine = true,
                shape = RoundedCornerShape(12.dp),
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = "Toggle password")
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            if (!isSignUp) {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    Text(
                        "Forgot Password?",
                        color = p.textDim,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable(enabled = !state.authBusy) { onForgotPassword(email) }.padding(2.dp)
                    )
                }
            }

            state.authMessage?.let { msg ->
                val bannerColor = if (state.authMessageIsError) p.danger else p.success
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(bannerColor.copy(alpha = 0.14f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(if (state.authMessageIsError) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircleOutline, contentDescription = null, tint = bannerColor, modifier = Modifier.size(17.dp))
                    Text(msg, color = bannerColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            val submitEnabled = !state.authBusy && email.isNotBlank() && password.length >= 6 && (!isSignUp || name.isNotBlank())
            Button(
                onClick = { if (isSignUp) onSignUp(name, email, password) else onSignIn(email, password) },
                enabled = submitEnabled,
                colors = ButtonDefaults.buttonColors(containerColor = p.primary, contentColor = onPrimary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                if (state.authBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = onPrimary)
                } else {
                    Text(if (isSignUp) "SIGN UP" else "LOGIN", fontWeight = FontWeight.Black, fontSize = 14.sp, letterSpacing = 1.sp)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HorizontalDivider(modifier = Modifier.weight(1f), color = p.border)
                Text("OR", color = p.textMute, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                HorizontalDivider(modifier = Modifier.weight(1f), color = p.border)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (p.isDark) Color.White.copy(alpha = 0.06f) else p.surfaceHigh)
                    .border(1.dp, p.border, RoundedCornerShape(12.dp))
                    .clickable(enabled = !state.authBusy) { onContinueWithGoogle() },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                GoogleLogoIcon(size = 20.dp)
                Spacer(Modifier.width(10.dp))
                Text("Continue with Google", color = p.text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }

            Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Text(if (isSignUp) "Already have an account? " else "Don't have an account? ", color = p.textDim, fontSize = 13.sp)
                Text(
                    if (isSignUp) "Login" else "Sign Up",
                    color = p.primary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { isSignUp = !isSignUp; onClearMessage() }.padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
        }
    }
}
