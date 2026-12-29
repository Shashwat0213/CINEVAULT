package com.cinevault.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.core.content.ContextCompat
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.cinevault.app.data.*
import com.cinevault.app.ui.components.*
import com.cinevault.app.ui.theme.CvStrings
import com.cinevault.app.ui.theme.LocalCinePalette
import com.cinevault.app.viewmodel.CineVaultViewModel
import com.cinevault.app.viewmodel.VaultUiState
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DetailScreen(
    movie: MovieItem,
    state: VaultUiState,
    strings: CvStrings,
    vm: CineVaultViewModel,
    onBack: () -> Unit,
    onOpenMovie: (String) -> Unit
) {
    val p = LocalCinePalette.current
    val context = LocalContext.current

    LaunchedEffect(movie.id) { vm.loadDetailExtras(movie) }

    var showEditDialog by remember { mutableStateOf(false) }
    var showReviewDialog by remember { mutableStateOf(false) }
    var editingReview by remember { mutableStateOf<Review?>(null) }
    var showCollectionSheet by remember { mutableStateOf(false) }
    var showAddEpisodesDialog by remember { mutableStateOf(false) }
    var ratingEpisodeIdx by remember { mutableStateOf<Int?>(null) }
    var showPosterFullscreen by remember { mutableStateOf(false) }
    var noteDraft by remember(movie.id) { mutableStateOf(movie.notes) }
    val haptic = rememberCineHaptics(state.settings.hapticsEnabled)
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            WatchReminderHelper.scheduleTonightReminder(context, movie.title)
            vm.notify("🔔 Reminder set for \"${movie.title}\" tonight!")
        } else {
            vm.notify("Notification permission denied", isError = true)
        }
    }
    var revealedSpoilers by remember(movie.id) { mutableStateOf(setOf<String>()) }
    val collapsedSeasons = remember(movie.id) {
        mutableStateMapOf<Int, Boolean>().apply {
            movie.episodes.groupBy { it.season ?: 0 }.forEach { (s, eps) ->
                if (s > 0 && eps.all { it.watched }) put(s, true)
            }
        }
    }

    val providers = state.watchProviders[movie.id]
    val similar = state.similarItems[movie.id].orEmpty()
    val loadingProviders = movie.id in state.loadingProvidersFor

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Color.Transparent),
        contentPadding = PaddingValues(bottom = 80.dp)
    ) {
        // Backdrop Hero
        item {
            Box(modifier = Modifier.fillMaxWidth().height(280.dp)) {
                val bgUrl = movie.backdrop.ifBlank { movie.poster }
                if (bgUrl.isNotBlank()) {
                    AsyncImage(
                        model = bgUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().alpha(0.55f)
                    )
                }
                Box(
                    modifier = Modifier.fillMaxSize().background(
                        Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.45f), p.bg.copy(alpha = 0.8f), p.bg))
                    )
                )
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(14.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    PosterArtwork(
                        posterUrl = movie.poster,
                        title = movie.title,
                        modifier = Modifier
                            .width(104.dp)
                            .height(152.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.5.dp, p.primary.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                            .clickable(enabled = movie.poster.isNotBlank()) { showPosterFullscreen = true }
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(movie.title, color = p.text, fontSize = 21.sp, fontWeight = FontWeight.Black, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            DetailChip(movie.year, p.surfaceHigh, p.textDim)
                            DetailChip(if (movie.isSeries) "📺 Series" else "🎬 Movie", p.accent.copy(alpha = 0.2f), p.accent)
                            if (movie.tmdbRating > 0.0) {
                                DetailChip("★ ${"%.1f".format(movie.tmdbRating)}", p.primary.copy(alpha = 0.2f), p.primary)
                            }
                        }
                        if (movie.runtime > 0) {
                            Text("⏱ ${movie.runtime} min", color = p.textDim, fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        item {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Genre & Crew chips
                if (movie.genreList.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(movie.genreList) { g -> DetailChip(g, p.surface, p.textDim) }
                    }
                }
                if (movie.overview.isNotBlank()) {
                    Text(movie.overview, color = p.textDim, fontSize = 13.sp, lineHeight = 20.sp)
                }
                if (movie.director.isNotBlank() || movie.cast.isNotEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surface).border(1.dp, p.border, RoundedCornerShape(14.dp)).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (movie.director.isNotBlank()) {
                            Text("Director / Creator: ${movie.director}", color = p.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        if (movie.cast.isNotEmpty()) {
                            Text("Cast: ${movie.cast.joinToString(", ")}", color = p.textDim, fontSize = 12.sp)
                        }
                    }
                }

                // Status Picker
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(MovieStatus.entries) { st ->
                        val active = movie.statusEnum == st
                        FilterChip(
                            selected = active,
                            onClick = { vm.setMovieStatus(movie.id, st) },
                            label = { Text("${st.emoji} ${st.labelEn}", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                        )
                    }
                }

                // Quick Actions Grid
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionPill(
                        label = if (movie.favorite) "Liked" else "Fav",
                        icon = if (movie.favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        tint = if (movie.favorite) Color(0xFFFF4D6D) else p.text,
                        modifier = Modifier.weight(1f)
                    ) { haptic(); vm.toggleFavorite(movie.id) }
                    ActionPill("List", Icons.AutoMirrored.Rounded.PlaylistAdd, p.primary, Modifier.weight(1f)) { haptic(); showCollectionSheet = true }
                    ActionPill("Remind", Icons.Rounded.NotificationsActive, p.accent, Modifier.weight(1f)) {
                        haptic()
                        val needsPerm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                        if (needsPerm) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            WatchReminderHelper.scheduleTonightReminder(context, movie.title)
                            vm.notify("🔔 Reminder set for \"${movie.title}\" tonight!")
                        }
                    }
                    ActionPill("Share", Icons.Rounded.Share, p.text, Modifier.weight(1f)) {
                        val txt = buildString {
                            append("🎬 ${movie.title} (${movie.year})")
                            if (movie.userRating > 0) append("\n⭐ My Rating: ${movie.userRating}/5")
                            if (movie.tmdbRating > 0) append("\n🌟 TMDB: ${"%.1f".format(movie.tmdbRating)}")
                            if (movie.genre.isNotBlank()) append("\n🎭 ${movie.genre}")
                            append("\n\nShared from CineVault")
                        }
                        sharePlainText(context, movie.title, txt)
                    }
                    ActionPill("Edit", Icons.Rounded.Edit, p.text, Modifier.weight(1f)) { showEditDialog = true }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (movie.trailerUrl.isNotBlank()) {
                        Button(
                            onClick = { safeOpenUrl(context, movie.trailerUrl) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444), contentColor = Color.White),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Trailer", fontWeight = FontWeight.Bold)
                        }
                    }
                    if (movie.watchUrl.isNotBlank()) {
                        Button(
                            onClick = { safeOpenUrl(context, movie.watchUrl) },
                            colors = ButtonDefaults.buttonColors(containerColor = p.primary, contentColor = Color(0xFF0A0614)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Watch", fontWeight = FontWeight.Bold)
                        }
                    }
                    if (movie.downloadUrl.isNotBlank()) {
                        OutlinedButton(
                            onClick = { safeOpenUrl(context, movie.downloadUrl) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Download", fontWeight = FontWeight.Bold)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            vm.deleteMovieWithUndo(movie.id)
                            onBack()
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = p.danger)
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", modifier = Modifier.size(18.dp))
                    }
                }

                // My Rating
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.surface).border(1.dp, p.border, RoundedCornerShape(16.dp)).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(strings.myRating, color = p.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(
                            if (movie.userRating > 0) "${if (movie.userRating % 1.0 == 0.0) movie.userRating.toInt() else movie.userRating} / 5 stars" else "Not rated",
                            color = p.primary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    StarRatingPicker(rating = movie.userRating, onSelect = { vm.setUserRating(movie.id, it.toDouble()) })
                }

                // Multi-Season Episode Tracker
                if (movie.isSeries) {
                    Column(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(p.surface).border(1.dp, p.accent.copy(alpha = 0.35f), RoundedCornerShape(18.dp)).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("📺 ${strings.episodes}", color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                            Text("${movie.watchedEpisodesCount}/${movie.effectiveTotalEpisodes} (${movie.episodeProgressPercent}%)", color = p.primary, fontWeight = FontWeight.Black, fontSize = 12.sp)
                        }
                        LinearProgressIndicator(
                            progress = { movie.episodeProgressPercent / 100f },
                            modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(99.dp)),
                            color = if (movie.episodeProgressPercent == 100) p.success else p.primary,
                            trackColor = p.surfaceHigh
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AssistChip(onClick = { vm.markAllEpisodesWatched(movie.id) }, label = { Text("✅ All", fontSize = 11.sp) })
                            AssistChip(onClick = { vm.resetAllEpisodes(movie.id) }, label = { Text("🔄 Reset", fontSize = 11.sp) })
                            AssistChip(onClick = { showAddEpisodesDialog = true }, label = { Text("➕ Add", fontSize = 11.sp) })
                        }

                        val hasSeasons = movie.episodes.any { (it.season ?: 0) > 0 }
                        if (hasSeasons) {
                            val grouped = movie.episodes.withIndex().groupBy { it.value.season ?: 1 }.toSortedMap()
                            grouped.forEach { (seasonNum, rows) ->
                                val sWatched = rows.count { it.value.watched }
                                val sTotal = rows.size
                                val isCollapsed = collapsedSeasons[seasonNum] ?: false
                                Column(
                                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.surfaceHigh.copy(alpha = 0.6f)).border(1.dp, p.border, RoundedCornerShape(12.dp))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { collapsedSeasons[seasonNum] = !isCollapsed }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("${if (isCollapsed) "▸" else "▾"} Season $seasonNum", color = p.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        Text(
                                            "$sWatched / $sTotal" + if (sWatched == sTotal && sTotal > 0) " ✓" else "",
                                            color = if (sWatched == sTotal && sTotal > 0) p.success else p.primary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    if (!isCollapsed) {
                                        Column(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            rows.forEach { (globalIdx, ep) ->
                                                EpisodeRow(
                                                    episode = ep,
                                                    onToggle = { vm.toggleEpisode(movie.id, globalIdx) },
                                                    onRate = { ratingEpisodeIdx = globalIdx }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                movie.episodes.forEachIndexed { idx, ep ->
                                    EpisodeRow(
                                        episode = ep,
                                        onToggle = { vm.toggleEpisode(movie.id, idx) },
                                        onRate = { ratingEpisodeIdx = idx }
                                    )
                                }
                            }
                        }
                    }
                }

                // Where to Watch
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.surface).border(1.dp, p.border, RoundedCornerShape(16.dp)).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("📺 ${strings.whereToWatch}", color = p.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    val encodedQ = URLEncoder.encode("${movie.title} ${movie.year.takeIf { it != "—" } ?: ""}".trim(), "UTF-8")
                    if (loadingProviders) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = p.primary)
                    }
                    if (providers != null && providers.streaming.isNotEmpty()) {
                        Text("Streaming in India:", color = p.success, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(providers.streaming) { prov ->
                                AssistChip(
                                    onClick = { safeOpenUrl(context, "https://www.google.com/search?q=$encodedQ+${URLEncoder.encode(prov.name, "UTF-8")}") },
                                    label = { Text("🎬 ${prov.name}", fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                    if (providers != null && providers.free.isNotEmpty()) {
                        Text("Free (with ads):", color = p.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(providers.free) { prov ->
                                AssistChip(
                                    onClick = { safeOpenUrl(context, "https://www.google.com/search?q=$encodedQ+${URLEncoder.encode(prov.name, "UTF-8")}") },
                                    label = { Text("🆓 ${prov.name}", fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                    Text("Search on official platforms:", color = p.textMute, fontSize = 11.sp)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(WatchPlatformLink.ALL) { pl ->
                            AssistChip(
                                onClick = { safeOpenUrl(context, pl.searchUrlPrefix + encodedQ) },
                                label = { Text("${pl.emoji} ${pl.name}", fontSize = 11.sp) }
                            )
                        }
                    }
                }

                // Reviews
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.surface).border(1.dp, p.border, RoundedCornerShape(16.dp)).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("💬 ${strings.myReviews} (${movie.reviews.size})", color = p.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        TextButton(onClick = { editingReview = null; showReviewDialog = true }) {
                            Text("+ ${strings.writeReview}", color = p.primary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                    if (movie.reviews.isEmpty()) {
                        Text("No reviews yet. Share your thoughts!", color = p.textMute, fontSize = 12.sp)
                    } else {
                        movie.reviews.sortedByDescending { it.createdAt }.forEach { rev ->
                            val hidden = rev.spoiler && rev.id !in revealedSpoilers
                            Column(
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.surfaceHigh).padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("★".repeat(rev.rating) + "☆".repeat((5 - rev.rating).coerceAtLeast(0)), color = Color(0xFFFFC933), fontSize = 13.sp)
                                    Text(
                                        SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date(rev.createdAt)),
                                        color = p.textMute,
                                        fontSize = 10.sp
                                    )
                                }
                                if (hidden) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(p.warning.copy(alpha = 0.16f))
                                            .clickable { revealedSpoilers = revealedSpoilers + rev.id }
                                            .padding(10.dp)
                                    ) {
                                        Text("⚠️ Contains Spoilers — tap to reveal", color = p.warning, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                } else {
                                    Text(rev.text, color = p.text, fontSize = 13.sp, lineHeight = 19.sp)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text("Edit", color = p.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { editingReview = rev; showReviewDialog = true })
                                    Text("Delete", color = p.danger, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { vm.deleteReview(movie.id, rev.id) })
                                }
                            }
                        }
                    }
                }

                // Quick Note
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(strings.quickNote, color = p.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    OutlinedTextField(
                        value = noteDraft,
                        onValueChange = { noteDraft = it; vm.updateNote(movie.id, it) },
                        placeholder = { Text("Short reminder or quote…", color = p.textMute) },
                        minLines = 2,
                        maxLines = 5,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Similar Titles
                if (similar.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("💡 ${strings.similarTitles}", color = p.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(similar, key = { it.sourceId }) { sim ->
                                Column(
                                    modifier = Modifier
                                        .width(108.dp)
                                        .clickable {
                                            vm.addFromSearchResult(sim) { newId -> onOpenMovie(newId) }
                                        },
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    PosterArtwork(
                                        posterUrl = sim.poster,
                                        title = sim.title,
                                        modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp))
                                    )
                                    Text(sim.title, color = p.text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditDialog) {
        MovieFormDialog(
            initial = movie,
            onDismiss = { showEditDialog = false },
            onSave = { updated ->
                vm.addOrUpdateMovie(movie.id, updated)
                showEditDialog = false
            }
        )
    }

    if (showReviewDialog) {
        ReviewFormDialog(
            initial = editingReview,
            onDismiss = { showReviewDialog = false },
            onSave = { r, txt, spoiler ->
                vm.saveReview(movie.id, editingReview?.id, r, txt, spoiler)
                showReviewDialog = false
            }
        )
    }

    if (showCollectionSheet) {
        AlertDialog(
            onDismissRequest = { showCollectionSheet = false },
            title = { Text("Add to Collection", fontWeight = FontWeight.Bold) },
            text = {
                if (state.collections.isEmpty()) {
                    Text("No collections yet. Create one in the Lists tab.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.collections.forEach { col ->
                            val has = movie.id in col.movies
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (has) p.primary.copy(alpha = 0.16f) else p.surfaceHigh)
                                    .clickable { vm.toggleMovieInCollection(col.id, movie.id) }
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(col.name, color = p.text, fontWeight = FontWeight.SemiBold)
                                Text(if (has) "✓" else "+", color = p.primary, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showCollectionSheet = false }) { Text("Done") } }
        )
    }

    if (showAddEpisodesDialog) {
        var countText by remember { mutableStateOf("1") }
        AlertDialog(
            onDismissRequest = { showAddEpisodesDialog = false },
            title = { Text("Add Episodes") },
            text = {
                OutlinedTextField(
                    value = countText,
                    onValueChange = { countText = it.filter(Char::isDigit).take(2) },
                    label = { Text("How many episodes?") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.addEpisodes(movie.id, countText.toIntOrNull() ?: 1)
                    showAddEpisodesDialog = false
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showAddEpisodesDialog = false }) { Text("Cancel") } }
        )
    }

    ratingEpisodeIdx?.let { epIdx ->
        val ep = movie.episodes.getOrNull(epIdx)
        if (ep != null) {
            AlertDialog(
                onDismissRequest = { ratingEpisodeIdx = null },
                title = { Text("Rate Episode ${ep.number}") },
                text = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        StarRatingPicker(
                            rating = ep.rating.toDouble(),
                            onSelect = {
                                vm.rateEpisode(movie.id, epIdx, it)
                                ratingEpisodeIdx = null
                            }
                        )
                        TextButton(onClick = { vm.rateEpisode(movie.id, epIdx, 0); ratingEpisodeIdx = null }) {
                            Text("Clear rating")
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { ratingEpisodeIdx = null }) { Text("Close") } }
            )
        }
    }

    if (showPosterFullscreen && movie.poster.isNotBlank()) {
        FullscreenPosterDialog(
            posterUrl = movie.poster,
            title = movie.title,
            onDismiss = { showPosterFullscreen = false }
        )
    }
}

@Composable
private fun EpisodeRow(episode: Episode, onToggle: () -> Unit, onRate: () -> Unit) {
    val p = LocalCinePalette.current
    val epCode = if ((episode.season ?: 0) > 0) {
        "S%02dE%02d".format(episode.season, episode.number)
    } else {
        "EP %02d".format(episode.number)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (episode.watched) p.success.copy(alpha = 0.14f) else p.surface)
            .border(1.dp, if (episode.watched) p.success.copy(alpha = 0.4f) else p.border, RoundedCornerShape(10.dp))
            .clickable { onToggle() }
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = if (episode.watched) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (episode.watched) p.success else p.textMute,
            modifier = Modifier.size(20.dp)
        )
        Text(epCode, color = p.primary, fontSize = 11.sp, fontWeight = FontWeight.Black)
        Column(modifier = Modifier.weight(1f)) {
            Text(episode.title.ifBlank { "Episode ${episode.number}" }, color = p.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            if (episode.watchedAt != null) {
                Text(
                    "Watched " + SimpleDateFormat("dd MMM", Locale.US).format(Date(episode.watchedAt)),
                    color = p.textMute,
                    fontSize = 10.sp
                )
            }
        }
        Text(
            if (episode.rating > 0) "★${episode.rating}" else "☆",
            color = if (episode.rating > 0) Color(0xFFFFC933) else p.textMute,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.clickable { onRate() }.padding(horizontal = 6.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun DetailChip(text: String, bg: Color, fg: Color) {
    Box(modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(bg).padding(horizontal = 8.dp, vertical = 4.dp)) {
        Text(text, color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val p = LocalCinePalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(p.surface)
            .border(1.dp, p.border, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(19.dp))
        Text(label, color = p.textDim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ReviewFormDialog(
    initial: Review?,
    onDismiss: () -> Unit,
    onSave: (Int, String, Boolean) -> Unit
) {
    var rating by remember { mutableStateOf(initial?.rating ?: 0) }
    var text by remember { mutableStateOf(initial?.text ?: "") }
    var spoiler by remember { mutableStateOf(initial?.spoiler ?: false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Write Review" else "Edit Review", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                StarRatingPicker(rating = rating.toDouble(), onSelect = { rating = it }, starSize = 30.dp)
                OutlinedTextField(
                    value = text,
                    onValueChange = { if (it.length <= 2000) text = it },
                    label = { Text("Your thoughts *") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = spoiler, onCheckedChange = { spoiler = it })
                    Text("Contains spoilers", fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(rating, text, spoiler) }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
