package com.cinevault.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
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
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.Coil
import coil.annotation.ExperimentalCoilApi
import coil.compose.AsyncImage
import com.cinevault.app.BuildConfig
import com.cinevault.app.data.AccentTheme
import com.cinevault.app.data.CineVaultConfig
import com.cinevault.app.data.WatchGoal
import com.cinevault.app.data.WatchReminderHelper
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
import java.util.Calendar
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
    val context = LocalContext.current
    var showAddGoalDialog by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val json = vm.buildExportJson()
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
            }
            onNotify("✓ Backup exported successfully")
        }.onFailure {
            onNotify("Export failed: ${it.message ?: "unknown error"}")
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            if (raw.isNullOrBlank()) {
                onNotify("Selected file is empty")
            } else {
                vm.parseImportJson(raw)
            }
        }.onFailure {
            onNotify("Could not read file: ${it.message ?: "unknown error"}")
        }
    }

    val watched = remember(state.vault) { state.vault.filter { it.status == "watched" } }
    val totalHours = remember(watched) { watched.sumOf { if (it.runtime > 0) it.runtime else 0 } / 60 }
    val avgRating = remember(state.vault) {
        val rated = state.vault.filter { it.userRating > 0 }
        if (rated.isEmpty()) 0.0 else rated.sumOf { it.userRating } / rated.size
    }
    val topGenres = remember(state.allGenres) { state.allGenres.take(6) }
    val yearCounts = remember(state.vault) {
        val map = mutableMapOf<String, Int>()
        state.vault.forEach { m ->
            val y = m.year.take(4)
            if (y.length == 4 && y.all(Char::isDigit)) {
                map[y] = (map[y] ?: 0) + 1
            }
        }
        map.entries.sortedByDescending { it.key }.take(7).reversed().map { it.key to it.value }
    }
    val wrapUp = remember(state.vault, state.watchHistory) { vm.currentYearWrapUp() }
    val unlockedCount = state.achievements.size

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        item {
            Column {
                Text(strings.profile, color = p.text, fontWeight = FontWeight.Black, fontSize = 26.sp)
                Text("Cloud Sync, Insights, Goals & Preferences", color = p.textDim, fontSize = 12.sp)
            }
        }

        // Cloud Sync / Auth Card
        item {
            SectionHeader(title = strings.cloudSync)
            Spacer(Modifier.height(8.dp))
            val user = state.authUser
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(p.surfaceHigh, p.surface)
                        )
                    )
                    .border(1.dp, p.primary.copy(alpha = 0.25f), RoundedCornerShape(20.dp))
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
                                .background(Brush.linearGradient(listOf(p.primary, p.primaryAlt))),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                user.displayName.firstOrNull()?.uppercase() ?: user.email.firstOrNull()?.uppercase() ?: "U",
                                color = Color(0xFF0A0614),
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
                                fontSize = 16.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                user.email,
                                color = p.textDim,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(
                                    when (state.syncStatus) {
                                        "Synced" -> p.success.copy(alpha = 0.16f)
                                        "Sync failed" -> p.danger.copy(alpha = 0.16f)
                                        else -> p.primary.copy(alpha = 0.16f)
                                    }
                                )
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                state.syncStatus,
                                color = when (state.syncStatus) {
                                    "Synced" -> p.success
                                    "Sync failed" -> p.danger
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
                            colors = ButtonDefaults.buttonColors(
                                containerColor = p.primary,
                                contentColor = Color(0xFF0A0614)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            if (state.isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = Color(0xFF0A0614)
                                )
                            } else {
                                Icon(Icons.Rounded.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(if (state.isSyncing) "Syncing…" else "Sync Now", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { vm.signOut() },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(0.75f)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(16.dp), tint = p.danger)
                            Spacer(Modifier.width(4.dp))
                            Text("Logout", color = p.danger, fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(p.primary.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = p.primary)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Local Mode", color = p.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(
                                "Sign in with your CineVault account to sync seamlessly with the web app.",
                                color = p.textDim,
                                fontSize = 12.sp
                            )
                        }
                    }
                    Button(
                        onClick = onOpenAuth,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = p.primary,
                            contentColor = Color(0xFF0A0614)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Sign In / Create Account", fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }

        // Statistics Dashboard
        item {
            SectionHeader(title = strings.stats)
            Spacer(Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(p.surface)
                    .border(1.dp, p.border, RoundedCornerShape(20.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProfileStatBox("Total", "${state.vault.size}", p.primary, Modifier.weight(1f))
                    ProfileStatBox("Watched", "${watched.size}", p.success, Modifier.weight(1f))
                    ProfileStatBox("Hours", "${totalHours}h", p.accent, Modifier.weight(1f))
                    ProfileStatBox(
                        "Avg ★",
                        if (avgRating > 0) "%.1f".format(avgRating) else "—",
                        Color(0xFFFFC933),
                        Modifier.weight(1f)
                    )
                }

                if (topGenres.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Genre Breakdown", color = p.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        val maxCount = topGenres.maxOf { it.second }.coerceAtLeast(1)
                        topGenres.forEach { (genre, count) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    genre,
                                    color = p.textDim,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.width(86.dp)
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(99.dp))
                                        .background(p.surfaceHigh)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth((count.toFloat() / maxCount).coerceIn(0.06f, 1f))
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(99.dp))
                                            .background(Brush.horizontalGradient(listOf(p.primary, p.primaryAlt)))
                                    )
                                }
                                Text(
                                    "$count",
                                    color = p.text,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.width(24.dp),
                                    textAlign = TextAlign.End
                                )
                            }
                        }
                    }
                }

                if (yearCounts.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Yearly Trend", color = p.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        val maxYear = yearCounts.maxOf { it.second }.coerceAtLeast(1)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(86.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            yearCounts.forEach { (year, count) ->
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Bottom,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("$count", color = p.textDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.height(3.dp))
                                    Box(
                                        modifier = Modifier
                                            .width(20.dp)
                                            .height(((count.toFloat() / maxYear) * 48f).coerceAtLeast(6f).dp)
                                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                            .background(Brush.verticalGradient(listOf(p.primary, p.accent)))
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(year.takeLast(2).let { "'$it" }, color = p.textMute, fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Yearly Wrap-Up Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(p.primary.copy(alpha = 0.22f), p.accent.copy(alpha = 0.18f), p.surface)
                        )
                    )
                    .border(1.dp, p.primary.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            "✨ ${wrapUp.year} CineVault Wrapped",
                            color = p.primary,
                            fontWeight = FontWeight.Black,
                            fontSize = 17.sp
                        )
                        Text("Your year in cinema", color = p.textDim, fontSize = 11.sp)
                    }
                    IconButton(
                        onClick = {
                            val summary = buildString {
                                appendLine("🎬 My ${wrapUp.year} CineVault Wrapped")
                                appendLine("Watched: ${wrapUp.watchedCount} titles (${wrapUp.totalHours}h)")
                                appendLine("Favorites: ${wrapUp.favoritesCount}")
                                if (wrapUp.topGenres.isNotEmpty()) {
                                    appendLine("Top Genre: ${wrapUp.topGenres.first().first}")
                                }
                                wrapUp.topMovie?.let {
                                    appendLine("Top Rated: ${it.title} (${it.userRating}/5)")
                                }
                                if (wrapUp.topMonth != "—") {
                                    appendLine("Peak Month: ${wrapUp.topMonth} (${wrapUp.topMonthCount})")
                                }
                            }
                            sharePlainText(context, "${wrapUp.year} CineVault Wrapped", summary)
                        }
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share Wrapped", tint = p.primary)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    WrapMetric("Watched", "${wrapUp.watchedCount}", Modifier.weight(1f))
                    WrapMetric("Hours", "${wrapUp.totalHours}h", Modifier.weight(1f))
                    WrapMetric("Peak Month", wrapUp.topMonth.take(3), Modifier.weight(1f))
                }
                if (wrapUp.topGenres.isNotEmpty() || wrapUp.topMovie != null) {
                    Text(
                        buildString {
                            if (wrapUp.topGenres.isNotEmpty()) {
                                append("Top genre: ${wrapUp.topGenres.first().first}")
                            }
                            wrapUp.topMovie?.let {
                                if (isNotEmpty()) append(" • ")
                                append("Best: ${it.title}")
                            }
                        },
                        color = p.textDim,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Watch Goals
        item {
            SectionHeader(
                title = strings.watchGoals,
                subtitle = "${state.goals.size} active goal(s)",
                actionLabel = "+ Add",
                onAction = { showAddGoalDialog = true }
            )
            Spacer(Modifier.height(8.dp))
            if (state.goals.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(p.surface)
                        .border(1.dp, p.border, RoundedCornerShape(16.dp))
                        .clickable { showAddGoalDialog = true }
                        .padding(18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("🎯 Tap + Add to set a yearly movie or watch-hours goal", color = p.textDim, fontSize = 12.sp)
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    state.goals.forEach { goal ->
                        GoalCard(
                            goal = goal,
                            progress = vm.calculateGoalProgress(goal),
                            onDelete = { vm.deleteGoal(goal.id) }
                        )
                    }
                }
            }
        }

        // Achievements
        item {
            SectionHeader(
                title = strings.achievements,
                subtitle = "$unlockedCount / ${CineVaultConfig.ACHIEVEMENTS.size} unlocked"
            )
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CineVaultConfig.ACHIEVEMENTS.chunked(3).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { ach ->
                            val unlocked = state.achievements.containsKey(ach.id)
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (unlocked) p.primary.copy(alpha = 0.12f) else p.surface)
                                    .border(
                                        1.dp,
                                        if (unlocked) p.primary.copy(alpha = 0.55f) else p.border,
                                        RoundedCornerShape(14.dp)
                                    )
                                    .alpha(if (unlocked) 1f else 0.5f)
                                    .padding(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(ach.icon, fontSize = 22.sp)
                                Text(
                                    ach.name,
                                    color = if (unlocked) p.text else p.textDim,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    lineHeight = 12.sp
                                )
                                Text(
                                    ach.desc,
                                    color = p.textMute,
                                    fontSize = 9.sp,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    lineHeight = 11.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        // Watch Calendar Heatmap
        item {
            WatchCalendarCard(watchHistory = state.watchHistory, title = strings.watchCalendar)
        }

        // Settings Card
        item {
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

            SectionHeader(title = strings.settings)
            Spacer(Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(p.surface)
                    .border(1.dp, p.border, RoundedCornerShape(20.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Standard Accent Themes (6)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Accent Themes", color = p.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AccentTheme.STANDARD.forEach { theme ->
                            val (c1, c2, _) = accentPair(theme)
                            val selected = state.settings.accent.equals(theme.key, ignoreCase = true)
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { vm.setAccent(theme) }
                                    .padding(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Brush.linearGradient(listOf(c1, c2)))
                                        .border(
                                            if (selected) 2.5.dp else 1.dp,
                                            if (selected) p.text else p.border,
                                            CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        Icon(
                                            Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = Color(0xFF0A0614),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    theme.displayName.split(" ").last(),
                                    color = if (selected) p.text else p.textMute,
                                    fontSize = 10.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                // Special Themes (4 — Neo Tokyo, Editorial Paper, Retro VHS, Deep Emerald)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Special Themes", color = p.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AccentTheme.SPECIAL.chunked(2).forEach { rowThemes ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowThemes.forEach { theme ->
                                    val (c1, c2, _) = accentPair(theme)
                                    val selected = state.settings.accent.equals(theme.key, ignoreCase = true)
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (selected) p.primary.copy(alpha = 0.16f) else p.surfaceHigh)
                                            .border(
                                                if (selected) 1.5.dp else 1.dp,
                                                if (selected) p.primary else p.border,
                                                RoundedCornerShape(12.dp)
                                            )
                                            .clickable { vm.setAccent(theme) }
                                            .padding(horizontal = 10.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clip(CircleShape)
                                                .background(Brush.linearGradient(listOf(c1, c2)))
                                        )
                                        Text(
                                            theme.displayName,
                                            color = if (selected) p.primary else p.text,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = p.border)

                SettingsToggleRow(
                    icon = if (state.settings.lightMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                    title = "Appearance",
                    subtitle = when {
                        p.theme == AccentTheme.PAPER -> "Editorial Paper (light)"
                        p.theme.isSpecial -> "${p.theme.displayName} (custom palette)"
                        state.settings.lightMode -> "Light mode"
                        else -> "Dark cinema mode"
                    },
                    checked = !p.isDark,
                    onToggle = { vm.toggleLightMode() }
                )

                SettingsToggleRow(
                    icon = Icons.Rounded.Speed,
                    title = "High Refresh Rate",
                    subtitle = if (detectedMaxRefreshHz > 60) {
                        if (state.settings.highRefreshRate) "Smooth ${detectedMaxRefreshHz} Hz enabled"
                        else "Locked to 60 Hz (device supports ${detectedMaxRefreshHz} Hz)"
                    } else "60 Hz display detected",
                    checked = state.settings.highRefreshRate,
                    onToggle = { vm.toggleHighRefreshRate() }
                )

                SettingsToggleRow(
                    icon = Icons.Rounded.NotificationsActive,
                    title = "Push Notifications",
                    subtitle = if (state.settings.notificationsEnabled) "Achievements, updates & reminders" else "Muted",
                    checked = state.settings.notificationsEnabled,
                    onToggle = {
                        val next = !state.settings.notificationsEnabled
                        if (next && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                        ) {
                            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            vm.toggleNotifications(next)
                        }
                    }
                )

                SettingsToggleRow(
                    icon = Icons.Rounded.Alarm,
                    title = "Daily Movie Reminder",
                    subtitle = if (state.settings.dailyReminderEnabled) "Every day at 8:30 PM" else "Off",
                    checked = state.settings.dailyReminderEnabled,
                    onToggle = {
                        val next = !state.settings.dailyReminderEnabled
                        if (next && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                        ) {
                            pendingDailyAfterGrant = true
                            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            vm.toggleDailyReminder(next)
                        }
                    }
                )

                SettingsToggleRow(
                    icon = Icons.Rounded.BrightnessHigh,
                    title = "Keep Screen On",
                    subtitle = if (state.settings.keepScreenOn) "Display stays awake in app" else "Normal screen timeout",
                    checked = state.settings.keepScreenOn,
                    onToggle = { vm.toggleKeepScreenOn() }
                )

                SettingsToggleRow(
                    icon = Icons.Rounded.Translate,
                    title = "Language / भाषा",
                    subtitle = if (state.settings.language == "hi") "हिंदी (Hindi)" else "English",
                    checked = state.settings.language == "hi",
                    onToggle = { vm.toggleLanguage() }
                )

                SettingsToggleRow(
                    icon = if (state.settings.soundEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                    title = "Sound Feedback",
                    subtitle = if (state.settings.soundEnabled) "UI chimes enabled" else "Muted",
                    checked = state.settings.soundEnabled,
                    onToggle = { vm.toggleSound() }
                )

                SettingsToggleRow(
                    icon = Icons.Rounded.Vibration,
                    title = "Haptic Feedback",
                    subtitle = if (state.settings.hapticsEnabled) "Tactile taps enabled" else "Disabled",
                    checked = state.settings.hapticsEnabled,
                    onToggle = { vm.toggleHaptics() }
                )

                HorizontalDivider(color = p.border)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            runCatching {
                                val loader = Coil.imageLoader(context)
                                loader.memoryCache?.clear()
                                loader.diskCache?.clear()
                            }
                            onNotify("✓ Poster image cache cleared")
                        }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(p.surfaceHigh),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.CleaningServices, contentDescription = null, tint = p.accent, modifier = Modifier.size(19.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Clear Image Cache", color = p.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("Free storage used by cached posters", color = p.textDim, fontSize = 11.sp)
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = p.textMute)
                }
            }
        }

        // JSON Backup Card
        item {
            SectionHeader(title = "Backup & Restore", subtitle = "100% compatible with CineVault web app JSON")
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                        exportLauncher.launch("cinevault-backup-$stamp.json")
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = p.surfaceHigh,
                        contentColor = p.text
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, p.border, RoundedCornerShape(14.dp))
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, tint = p.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Export JSON", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                Button(
                    onClick = {
                        importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = p.surfaceHigh,
                        contentColor = p.text
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .border(1.dp, p.border, RoundedCornerShape(14.dp))
                ) {
                    Icon(Icons.Rounded.Upload, contentDescription = null, tint = p.accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import JSON", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }

        // In-App Update Card (GitHub Releases)
        item {
            val info = state.updateInfo
            val hasUpdate = info?.isUpdateAvailable == true
            SectionHeader(
                title = "App Updates",
                subtitle = "Installed version: v${BuildConfig.VERSION_NAME}"
            )
            Spacer(Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(p.surface)
                    .border(
                        1.dp,
                        if (hasUpdate) p.primary.copy(alpha = 0.55f) else p.border,
                        RoundedCornerShape(20.dp)
                    )
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (hasUpdate) p.primary.copy(alpha = 0.18f) else p.surfaceHigh
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                if (hasUpdate) Icons.Rounded.SystemUpdate else Icons.Rounded.Verified,
                                contentDescription = null,
                                tint = if (hasUpdate) p.primary else p.success,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column {
                            Text(
                                when {
                                    hasUpdate -> "Update v${info!!.latestVersion} Available!"
                                    info != null -> "Up to date (v${info.latestVersion})"
                                    else -> "Check for new releases"
                                },
                                color = if (hasUpdate) p.primary else p.text,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            Text(
                                when {
                                    hasUpdate && info!!.apkSizeBytes > 0L ->
                                        "APK size: ${"%.1f".format(info.apkSizeBytes / (1024f * 1024f))} MB • Direct GitHub download"
                                    else -> "Downloads straight from GitHub Releases"
                                },
                                color = p.textDim,
                                fontSize = 11.sp
                            )
                        }
                    }
                }

                if (hasUpdate && !info!!.releaseNotes.isBlank()) {
                    Text(
                        info.releaseNotes.lineSequence().take(4).joinToString("\n").take(260),
                        color = p.textDim,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (state.isDownloadingUpdate) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(
                            progress = { state.updateProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(99.dp)),
                            color = p.primary,
                            trackColor = p.surfaceHigh
                        )
                        Text(
                            "Downloading APK… ${(state.updateProgress * 100).toInt()}%",
                            color = p.primary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (hasUpdate) {
                        Button(
                            onClick = {
                                if (info!!.downloadUrl.isNotBlank()) {
                                    vm.downloadAndInstallUpdate()
                                } else {
                                    safeOpenUrl(context, info.htmlUrl)
                                }
                            },
                            enabled = !state.isDownloadingUpdate,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = p.primary,
                                contentColor = Color(0xFF0A0614)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (state.isDownloadingUpdate) "Downloading…" else "Update Now",
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    } else {
                        Button(
                            onClick = { vm.checkForUpdates(silent = false) },
                            enabled = !state.isCheckingUpdate,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = p.surfaceHigh,
                                contentColor = p.text
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .border(1.dp, p.border, RoundedCornerShape(12.dp))
                        ) {
                            if (state.isCheckingUpdate) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = p.primary
                                )
                            } else {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = p.primary, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (state.isCheckingUpdate) "Checking…" else "Check for Updates",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            safeOpenUrl(
                                context,
                                info?.htmlUrl ?: "https://github.com/Shashwat0213/CINEVAULT/releases"
                            )
                        },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Releases", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }

        item { Spacer(Modifier.height(112.dp)) }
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
                        value = goalName,
                        onValueChange = { goalName = it },
                        label = { Text("Goal Name") },
                        placeholder = { Text("e.g. Watch 50 Movies or 100 Hours") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = goalTarget,
                        onValueChange = { goalTarget = it.filter(Char::isDigit).take(4) },
                        label = { Text("Target") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "Tip: Include \"hours\" in the name to track watch hours automatically.",
                        color = p.textMute,
                        fontSize = 11.sp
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
                    colors = ButtonDefaults.buttonColors(
                        containerColor = p.primary,
                        contentColor = Color(0xFF0A0614)
                    )
                ) {
                    Text("Save", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddGoalDialog = false }) {
                    Text("Cancel", color = p.textDim)
                }
            }
        )
    }
}

@Composable
private fun ProfileStatBox(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    val p = LocalCinePalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(p.surfaceHigh)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, color = color, fontWeight = FontWeight.Black, fontSize = 17.sp)
        Text(label, color = p.textDim, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun WrapMetric(label: String, value: String, modifier: Modifier = Modifier) {
    val p = LocalCinePalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black.copy(alpha = if (p.isDark) 0.28f else 0.06f))
            .padding(vertical = 8.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, color = p.text, fontWeight = FontWeight.Black, fontSize = 16.sp)
        Text(label, color = p.textDim, fontSize = 10.sp)
    }
}

@Composable
private fun GoalCard(goal: WatchGoal, progress: Int, onDelete: () -> Unit) {
    val p = LocalCinePalette.current
    val pct = if (goal.target <= 0) 0f else (progress.toFloat() / goal.target).coerceIn(0f, 1f)
    val done = progress >= goal.target
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(p.surface)
            .border(1.dp, if (done) p.success.copy(alpha = 0.5f) else p.border, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "${if (done) "✅" else "🎯"} ${goal.name}",
                    color = p.text,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Text(
                    "$progress / ${goal.target} ${goal.unit} (${(pct * 100).toInt()}%)",
                    color = if (done) p.success else p.textDim,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Delete goal", tint = p.textMute, modifier = Modifier.size(17.dp))
            }
        }
        LinearProgressIndicator(
            progress = { pct },
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(99.dp)),
            color = if (done) p.success else p.primary,
            trackColor = p.surfaceHigh
        )
    }
}

@Composable
private fun WatchCalendarCard(watchHistory: Map<String, Int>, title: String) {
    val p = LocalCinePalette.current
    val year = remember { Calendar.getInstance().get(Calendar.YEAR) }
    val yearPrefix = "$year-"
    val yearTotal = remember(watchHistory, yearPrefix) {
        watchHistory.filterKeys { it.startsWith(yearPrefix) }.values.sum()
    }
    // Show last 20 weeks (140 days) ending today in a clean horizontal 7-row heatmap
    val weeks = remember(watchHistory) {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val cal = Calendar.getInstance()
        val days = (0 until 140).map { offset ->
            val c = cal.clone() as Calendar
            c.add(Calendar.DAY_OF_YEAR, -(139 - offset))
            val key = fmt.format(c.time)
            key to (watchHistory[key] ?: 0)
        }
        days.chunked(7)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(p.surface)
            .border(1.dp, p.border, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            Text(
                "$yearTotal in $year",
                color = p.primary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            weeks.forEach { week ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    week.forEach { (_, count) ->
                        val cellColor = when {
                            count >= 4 -> p.primary
                            count == 3 -> p.primary.copy(alpha = 0.78f)
                            count == 2 -> p.primary.copy(alpha = 0.55f)
                            count == 1 -> p.primary.copy(alpha = 0.30f)
                            else -> p.surfaceHigh
                        }
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(cellColor)
                        )
                    }
                }
            }
        }
        Text(
            "Last 20 weeks of watch activity • Darker gold = more watched",
            color = p.textMute,
            fontSize = 10.sp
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(p.surfaceHigh),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = p.primary, modifier = Modifier.size(19.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = p.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(subtitle, color = p.textDim, fontSize = 11.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = { onToggle() },
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF0A0614),
                checkedTrackColor = p.primary
            )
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
    var isSignUp by remember { mutableStateOf(true) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(26.dp))
                .background(if (p.isDark) Color(0xFF130E24) else p.surface)
                .border(1.dp, p.primary.copy(alpha = 0.28f), RoundedCornerShape(26.dp))
                .padding(horizontal = 24.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        if (isSignUp) "Join CineVault" else "Welcome Back",
                        color = p.primary,
                        fontWeight = FontWeight.Black,
                        fontSize = 24.sp,
                        letterSpacing = 0.5.sp
                    )
                    Text(
                        if (isSignUp) "Create an account to start tracking your universe."
                        else "Login to continue your movie journey.",
                        color = p.textDim,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.TopEnd).size(32.dp)
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = p.textDim)
                }
            }

            if (isSignUp) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; onClearMessage() },
                    placeholder = { Text("Your Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            OutlinedTextField(
                value = email,
                onValueChange = { email = it; onClearMessage() },
                placeholder = { Text("Email Address") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = password,
                onValueChange = { password = it; onClearMessage() },
                placeholder = { Text("Password") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = "Toggle password"
                        )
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
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(enabled = !state.authBusy) { onForgotPassword(email) }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }

            state.authMessage?.let { msg ->
                val bannerColor = if (state.authMessageIsError) p.danger else p.success
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(bannerColor.copy(alpha = 0.14f))
                        .border(1.dp, bannerColor.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        if (state.authMessageIsError) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircleOutline,
                        contentDescription = null,
                        tint = bannerColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(msg, color = bannerColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            // Golden gradient uppercase submit button matching website .gateway-btn
            val submitEnabled = !state.authBusy && email.isNotBlank() && password.length >= 6 && (!isSignUp || name.isNotBlank())
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .alpha(if (submitEnabled) 1f else 0.55f)
                    .background(Brush.linearGradient(listOf(p.primary, p.primaryAlt)))
                    .clickable(enabled = submitEnabled) {
                        if (isSignUp) onSignUp(name, email, password) else onSignIn(email, password)
                    },
                contentAlignment = Alignment.Center
            ) {
                if (state.authBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = Color(0xFF0A0614)
                    )
                } else {
                    Text(
                        if (isSignUp) "SIGN UP" else "LOGIN",
                        color = Color(0xFF0A0614),
                        fontWeight = FontWeight.Black,
                        fontSize = 14.sp,
                        letterSpacing = 1.1.sp
                    )
                }
            }

            // OR Divider matching website .gateway-divider
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HorizontalDivider(modifier = Modifier.weight(1f), color = p.border)
                Text("OR", color = p.textMute, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                HorizontalDivider(modifier = Modifier.weight(1f), color = p.border)
            }

            // Continue with Google button matching website .gateway-google
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (p.isDark) Color.White.copy(alpha = 0.06f) else p.surfaceHigh)
                    .border(1.dp, if (p.isDark) Color.White.copy(alpha = 0.14f) else p.border, RoundedCornerShape(12.dp))
                    .clickable(enabled = !state.authBusy) { onContinueWithGoogle() },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                GoogleLogoIcon(size = 20.dp)
                Spacer(Modifier.width(10.dp))
                Text(
                    "Continue with Google",
                    color = p.text,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
            }

            // Toggle matching website .gateway-toggle
            Row(
                modifier = Modifier.padding(top = 4.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (isSignUp) "Already have an account? " else "Don't have an account? ",
                    color = p.textDim,
                    fontSize = 13.sp
                )
                Text(
                    if (isSignUp) "Login" else "Sign Up",
                    color = p.primary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            isSignUp = !isSignUp
                            onClearMessage()
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
        }
    }
}
