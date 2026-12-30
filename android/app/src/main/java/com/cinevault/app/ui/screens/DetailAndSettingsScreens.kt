package com.cinevault.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.cinevault.app.BuildConfig
import com.cinevault.app.data.MovieItem
import com.cinevault.app.data.MovieStatus
import com.cinevault.app.data.WatchPlatformLink
import com.cinevault.app.ui.components.FilterChipPill
import com.cinevault.app.ui.theme.LocalCvColors
import com.cinevault.app.viewmodel.AppUiState
import com.cinevault.app.viewmodel.DetailExtras
import java.net.URLEncoder

@Composable
fun DetailScreen(
    movie: MovieItem,
    extras: DetailExtras,
    inWatchlist: Boolean,
    onBack: () -> Unit,
    onAddToWatchlist: (MovieStatus) -> Unit,
    onStatusChange: (MovieStatus) -> Unit,
    onToggleFavorite: () -> Unit,
    onRatingChange: (Double) -> Unit,
    onNotesChange: (String) -> Unit,
    onShareCard: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onRemindTonight: () -> Unit,
    onDelete: () -> Unit,
    onSelectSeason: (Int) -> Unit,
    onToggleEpisode: (Int, Int) -> Unit,
    onMarkSeasonWatched: (Int, Boolean) -> Unit
) {
    val c = LocalCvColors.current
    var notesText by remember(movie.id) { mutableStateOf(movie.notes) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = c.surface,
            title = { Text("Remove from Watchlist?", color = c.text) },
            text = { Text("Delete \"${movie.title}\" from your library?", color = c.textSecondary) },
            confirmButton = {
                TextButton(onClick = { showDeleteConfirm = false; onDelete() }) {
                    Text("Remove", color = c.danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel", color = c.textSecondary) }
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg),
        contentPadding = PaddingValues(bottom = 32.dp)
    ) {
        // Hero Backdrop Header
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(290.dp)
                    .background(c.surfaceElevated)
            ) {
                val heroImg = movie.backdrop.ifBlank { movie.poster }
                if (heroImg.isNotBlank()) {
                    AsyncImage(model = heroImg, contentDescription = movie.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent, c.bg)
                            )
                        )
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (inWatchlist) {
                            IconButton(
                                onClick = onToggleFavorite,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.45f))
                            ) {
                                Icon(
                                    if (movie.favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    "Favorite",
                                    tint = if (movie.favorite) c.danger else Color.White
                                )
                            }
                        }
                        IconButton(
                            onClick = onShareCard,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.45f))
                        ) {
                            Icon(Icons.Rounded.Share, "Share card", tint = Color.White)
                        }
                    }
                }

                // Bottom title block
                Row(
                    verticalAlignment = Alignment.Bottom,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 16.dp)
                ) {
                    if (movie.poster.isNotBlank()) {
                        AsyncImage(
                            model = movie.poster,
                            contentDescription = movie.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(84.dp)
                                .height(124.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.dp, c.border, RoundedCornerShape(14.dp))
                        )
                        Spacer(Modifier.width(14.dp))
                    }
                    Column(modifier = Modifier.weight(1f).padding(bottom = 4.dp)) {
                        Text(movie.title, color = c.text, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(4.dp))
                        val meta = listOfNotNull(
                            movie.year.takeIf { it.isNotBlank() && it != "—" },
                            if (movie.isSeries) "TV Series" else "Movie",
                            if (movie.runtime > 0 && !movie.isSeries) "${movie.runtime}m" else null,
                            if (movie.tmdbRating > 0) "★ ${"%.1f".format(movie.tmdbRating)}" else null
                        ).joinToString(" • ")
                        Text(meta, color = c.textSecondary, fontSize = 12.sp)
                    }
                }
            }
        }

        item {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                if (movie.genre.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(movie.genre, color = c.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }

                if (!inWatchlist) {
                    // Explicit Preview Mode: let the user choose whether to add!
                    Spacer(Modifier.height(16.dp))
                    com.cinevault.app.ui.components.PremiumButton(
                        text = "Add to Watchlist",
                        icon = Icons.Rounded.CheckCircle,
                        height = 48.dp,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onAddToWatchlist(MovieStatus.WANT) }
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        ActionPill(Icons.Rounded.Share, "Share Card", Modifier.weight(1f), onClick = onShareCard)
                        if (movie.trailerUrl.isNotBlank()) {
                            ActionPill(Icons.Rounded.PlayArrow, "Trailer", Modifier.weight(1f), onClick = { onOpenUrl(movie.trailerUrl) })
                        }
                        ActionPill(Icons.Rounded.CheckCircle, "Mark Watched", Modifier.weight(1f), onClick = { onAddToWatchlist(MovieStatus.WATCHED) })
                    }
                } else {
                    // Status Selector
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        val statuses = listOf(
                            MovieStatus.WANT to "Want",
                            MovieStatus.WATCHING to "Watching",
                            MovieStatus.WATCHED to "Watched",
                            MovieStatus.DROPPED to "Dropped"
                        )
                        statuses.forEach { (st, label) ->
                            FilterChipPill(
                                label = label,
                                selected = movie.statusEnum == st,
                                onClick = { onStatusChange(st) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Action Row: Share Preview Card | Trailer | Remind | Delete
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        ActionPill(Icons.Rounded.Share, "Share Card", Modifier.weight(1.25f), highlight = true, onClick = onShareCard)
                        if (movie.trailerUrl.isNotBlank()) {
                            ActionPill(Icons.Rounded.PlayArrow, "Trailer", Modifier.weight(1f), onClick = { onOpenUrl(movie.trailerUrl) })
                        }
                        ActionPill(Icons.Rounded.Alarm, "Remind", Modifier.weight(1f), onClick = onRemindTonight)
                        ActionPill(Icons.Rounded.Delete, "Remove", Modifier.weight(1f), danger = true, onClick = { showDeleteConfirm = true })
                    }
                }

                // Overview
                if (movie.overview.isNotBlank()) {
                    Spacer(Modifier.height(18.dp))
                    Text("Overview", color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(movie.overview, color = c.textSecondary, fontSize = 13.sp, lineHeight = 20.sp)
                }

                // Where to watch
                Spacer(Modifier.height(18.dp))
                Text("Where to Watch", color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                val tmdbProviders = extras.watchProviders?.let { it.streaming + it.free + it.rentBuy }
                    ?.map { it.name }?.distinct().orEmpty()
                if (tmdbProviders.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(tmdbProviders) { name ->
                            FilterChipPill(name, false, {
                                val enc = URLEncoder.encode("${movie.title} $name", "UTF-8")
                                onOpenUrl("https://www.google.com/search?q=$enc")
                            })
                        }
                    }
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(WatchPlatformLink.ALL.take(5)) { p ->
                            FilterChipPill(p.name, false, {
                                val enc = URLEncoder.encode(movie.title, "UTF-8")
                                onOpenUrl("${p.searchUrlPrefix}$enc")
                            })
                        }
                    }
                }

                if (inWatchlist) {
                    // My Rating (1-5 stars)
                    Spacer(Modifier.height(20.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("My Rating", color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(8.dp))
                        if (movie.userRating > 0) {
                            Text("${"%.0f".format(movie.userRating)} / 5", color = c.star, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        (1..5).forEach { star ->
                            val filled = movie.userRating >= star
                            IconButton(onClick = { onRatingChange(if (movie.userRating == star.toDouble()) 0.0 else star.toDouble()) }) {
                                Icon(
                                    if (filled) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                    contentDescription = "$star stars",
                                    tint = if (filled) c.star else c.textMuted,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                    }

                    // TV Series Episode Tracker
                    if (movie.isSeries && (extras.seasons.isNotEmpty() || movie.episodes.isNotEmpty())) {
                        Spacer(Modifier.height(16.dp))
                        Text(
                            "Episodes (${movie.watchedEpisodesCount}/${movie.effectiveTotalEpisodes})",
                            color = c.text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (movie.effectiveTotalEpisodes > 0) {
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { movie.episodeProgressPercent / 100f },
                                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(99.dp)),
                                color = c.primary,
                                trackColor = c.surfaceElevated
                            )
                        }
                        if (extras.seasons.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(extras.seasons.filter { it.number > 0 }) { season ->
                                    FilterChipPill(
                                        label = "S${season.number}",
                                        selected = extras.selectedSeason == season.number,
                                        onClick = { onSelectSeason(season.number) }
                                    )
                                }
                            }
                        }
                        val seasonEps = movie.episodes.filter { (it.season ?: 1) == extras.selectedSeason }
                        if (extras.loadingSeason) {
                            Spacer(Modifier.height(12.dp))
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = c.primary)
                        } else if (seasonEps.isNotEmpty()) {
                            val allWatched = seasonEps.all { it.watched }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.End,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                TextButton(onClick = { onMarkSeasonWatched(extras.selectedSeason, !allWatched) }) {
                                    Text(
                                        if (allWatched) "Unmark Season ${extras.selectedSeason}" else "Mark Season ${extras.selectedSeason} Watched",
                                        color = c.primary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            seasonEps.forEach { ep ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 3.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(c.surface)
                                        .border(1.dp, c.border, RoundedCornerShape(12.dp))
                                        .clickable { onToggleEpisode(ep.season ?: extras.selectedSeason, ep.number) }
                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Icon(
                                        if (ep.watched) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                        null,
                                        tint = if (ep.watched) c.success else c.textMuted,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        "E${ep.number}  ${ep.title.ifBlank { "Episode ${ep.number}" }}",
                                        color = if (ep.watched) c.textSecondary else c.text,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // Notes
                    Spacer(Modifier.height(18.dp))
                    Text("Personal Notes", color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = notesText,
                        onValueChange = { notesText = it },
                        placeholder = { Text("Write a quick thought or review…") },
                        minLines = 3,
                        maxLines = 5,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (notesText != movie.notes) {
                        TextButton(onClick = { onNotesChange(notesText) }, modifier = Modifier.align(Alignment.End)) {
                            Text("Save Notes", color = c.primary, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Cast
                if (movie.director.isNotBlank() || movie.cast.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    if (movie.director.isNotBlank()) {
                        Text("Director: ${movie.director}", color = c.textSecondary, fontSize = 12.sp)
                    }
                    if (movie.cast.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text("Cast: ${movie.cast.take(6).joinToString(", ")}", color = c.textSecondary, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionPill(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    val c = LocalCvColors.current
    val bg = when {
        highlight -> c.primary
        danger -> c.danger.copy(alpha = 0.12f)
        else -> c.surfaceElevated
    }
    val fg = when {
        highlight -> c.onPrimary
        danger -> c.danger
        else -> c.text
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp)
    ) {
        Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(19.dp))
        Spacer(Modifier.height(3.dp))
        Text(label, color = fg, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
fun SettingsScreen(
    state: AppUiState,
    deviceMaxHz: Int,
    onOpenAuth: () -> Unit,
    onSyncNow: () -> Unit,
    onLogout: () -> Unit,
    onCheckUpdate: () -> Unit,
    onOpenUpdatePopup: () -> Unit,
    onOpenReleasesPage: () -> Unit,
    onOpenGuide: () -> Unit,
    onThemeModeChange: (String) -> Unit,
    onShareVaultCard: () -> Unit,
    onShareWebsite: () -> Unit,
    onRefreshRateChange: (String) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onToggleDailyReminder: (Boolean) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onClearCache: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit
) {
    val c = LocalCvColors.current
    val watched = remember(state.vault) { state.vault.filter { it.status == "watched" } }
    val totalHours = remember(watched) { watched.sumOf { if (it.runtime > 0) it.runtime else 110 } / 60 }
    val avgRating = remember(state.vault) {
        val rated = state.vault.filter { it.userRating > 0 }
        if (rated.isEmpty()) 0.0 else rated.map { it.userRating }.average()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Settings", color = c.text, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClick = onOpenGuide) {
                    Text("App Guide", color = c.primary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // 1. Account & Sync
        item {
            SettingsCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(c.surfaceElevated),
                        contentAlignment = Alignment.Center
                    ) {
                        val photo = state.authUser?.photoUrl.orEmpty()
                        if (photo.isNotBlank()) {
                            AsyncImage(model = photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        } else {
                            Icon(Icons.Rounded.Person, null, tint = c.primary, modifier = Modifier.size(24.dp))
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            state.authUser?.displayName?.ifBlank { state.authUser.email } ?: "Local Account",
                            color = c.text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            if (state.authUser != null) "Cloud Sync: ${state.cloudStatus}" else "Sign in to sync across devices",
                            color = if (state.authUser != null) c.success else c.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                    if (state.authUser != null) {
                        IconButton(onClick = onSyncNow) {
                            Icon(Icons.Rounded.Sync, "Sync", tint = c.primary)
                        }
                        IconButton(onClick = onLogout) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, "Sign out", tint = c.danger)
                        }
                    } else {
                        Button(
                            onClick = onOpenAuth,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text("Sign In", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // 2. App Updates (right at the top!)
        item {
            val isDownloaded = state.downloadedUpdateFile != null
            val hasUpdate = state.updateInfo?.isUpdateAvailable == true
            SettingsCard(highlightBorder = hasUpdate || isDownloaded) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.SystemUpdate, null, tint = if (isDownloaded) c.success else c.primary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("App Updates", color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    if (state.isCheckingUpdate) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = c.primary)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    state.updateStatusMessage ?: "Installed: v${BuildConfig.VERSION_NAME}",
                    color = when {
                        isDownloaded -> c.success
                        hasUpdate -> c.primary
                        else -> c.textSecondary
                    },
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = if (hasUpdate || isDownloaded) onOpenUpdatePopup else onCheckUpdate,
                        enabled = !state.isCheckingUpdate,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isDownloaded) c.success else c.primary,
                            contentColor = if (isDownloaded) Color.White else c.onPrimary
                        )
                    ) {
                        Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            when {
                                isDownloaded -> "Install Update"
                                hasUpdate -> "Update Now"
                                else -> "Check Updates"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenReleasesPage,
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, c.border)
                    ) {
                        Text("Releases", color = c.text, fontSize = 12.sp)
                    }
                }
            }
        }

        // 3. Appearance: ONLY System / Dark / Light
        item {
            SettingsCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Palette, null, tint = c.primary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Appearance", color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf("system" to "System", "dark" to "Dark", "light" to "Light").forEach { (key, label) ->
                        val selected = state.settings.themeMode == key
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) c.primary else c.surfaceElevated)
                                .clickable { onThemeModeChange(key) }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                label,
                                color = if (selected) c.onPrimary else c.text,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // 4. Compact Summary + Rich Share
        item {
            SettingsCard {
                Text("Your Summary", color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    StatMini("${watched.size}", "Watched")
                    StatMini("${totalHours}h", "Hours")
                    StatMini(if (avgRating > 0) "★ ${"%.1f".format(avgRating)}" else "—", "Avg Rating")
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onShareVaultCard,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.surfaceElevated, contentColor = c.text)
                    ) {
                        Icon(Icons.Rounded.Share, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share Card", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = onShareWebsite,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.surfaceElevated, contentColor = c.text)
                    ) {
                        Icon(Icons.Rounded.Link, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share App Link", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // 5. Preferences (Refresh rate + Notifications + Haptics + Cache)
        item {
            SettingsCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Speed, null, tint = c.primary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Refresh Rate", color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.weight(1f))
                    Text("Max ${deviceMaxHz}Hz", color = c.textSecondary, fontSize = 11.sp)
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf("auto" to "Auto", "90" to "90 Hz", "60" to "60 Hz").forEach { (key, label) ->
                        val selected = state.settings.refreshRateMode == key
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) c.primary else c.surfaceElevated)
                                .clickable { onRefreshRateChange(key) }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(label, color = if (selected) c.onPrimary else c.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = c.border)
                Spacer(Modifier.height(8.dp))
                SettingsSwitchRow(Icons.Rounded.Notifications, "App Notifications", "Update alerts & reminders", state.settings.notificationsEnabled, onToggleNotifications)
                SettingsSwitchRow(Icons.Rounded.Alarm, "Daily 8:30 PM Reminder", "Movie night nudge", state.settings.dailyReminderEnabled, onToggleDailyReminder)
                SettingsSwitchRow(Icons.Rounded.CheckCircle, "Haptic Feedback", "Subtle touch vibration", state.settings.hapticsEnabled, onToggleHaptics)
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onClearCache,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, c.border)
                ) {
                    Icon(Icons.Rounded.DeleteSweep, null, tint = c.textSecondary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Clear Image Cache", color = c.text, fontSize = 12.sp)
                }
            }
        }

        // 6. Backup & Restore
        item {
            SettingsCard {
                Text("Backup & Restore", color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onExportBackup,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, c.border)
                    ) {
                        Icon(Icons.Rounded.Download, null, tint = c.text, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export", color = c.text, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = onImportBackup,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, c.border)
                    ) {
                        Icon(Icons.Rounded.Upload, null, tint = c.text, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import", color = c.text, fontSize = 12.sp)
                    }
                }
            }
        }

        item {
            Text(
                "CineVault v${BuildConfig.VERSION_NAME} • Made for movie lovers",
                color = c.textMuted,
                fontSize = 11.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}

@Composable
private fun SettingsCard(
    highlightBorder: Boolean = false,
    content: @Composable () -> Unit
) {
    val c = LocalCvColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(c.surface)
            .border(1.dp, if (highlightBorder) c.primary.copy(alpha = 0.55f) else c.border, RoundedCornerShape(18.dp))
            .padding(16.dp)
    ) {
        content()
    }
}

@Composable
private fun StatMini(value: String, label: String) {
    val c = LocalCvColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = c.primary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(label, color = c.textSecondary, fontSize = 11.sp)
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val c = LocalCvColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 6.dp)
    ) {
        Icon(icon, null, tint = c.textSecondary, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = c.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = c.textSecondary, fontSize = 11.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = c.onPrimary,
                checkedTrackColor = c.primary
            )
        )
    }
}
