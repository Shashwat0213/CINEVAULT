package com.cinevault.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinevault.app.R
import com.cinevault.app.data.AccentTheme
import com.cinevault.app.data.MovieItem
import com.cinevault.app.data.UpcomingRelease
import com.cinevault.app.ui.components.PosterArtwork
import com.cinevault.app.ui.components.SectionHeader
import com.cinevault.app.ui.components.TmdbStatusPill
import com.cinevault.app.ui.theme.CvStrings
import com.cinevault.app.ui.theme.LocalCinePalette
import com.cinevault.app.ui.theme.accentPair
import com.cinevault.app.viewmodel.VaultUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DiscoverScreen(
    state: VaultUiState,
    strings: CvStrings,
    onOpenMovie: (String) -> Unit,
    onGoSearch: () -> Unit,
    onGoVault: () -> Unit,
    onRandomPick: () -> Unit,
    onRetryTmdb: () -> Unit,
    onSearchTitle: (String) -> Unit,
    onOpenAuth: () -> Unit,
    onSelectTheme: (AccentTheme) -> Unit
) {
    val p = LocalCinePalette.current
    val watchingList = state.vault.filter {
        it.status == "watching" || (it.isSeries && it.episodeProgressPercent in 1..99)
    }.sortedByDescending { it.lastWatched ?: it.watchedAt ?: it.addedAt }

    val topRated = state.vault.filter { it.userRating > 0 }
        .sortedWith(compareByDescending<MovieItem> { it.userRating }.thenByDescending { it.addedAt })
        .take(10)

    val trending = state.vault.sortedByDescending { m ->
        var score = 0.0
        val daysOld = (System.currentTimeMillis() - m.addedAt) / 86_400_000.0
        if (daysOld in 0.0..30.0) score += (20.0 - daysOld)
        score += m.userRating * 3.0 + m.tmdbRating * 1.5
        if (m.status == "watching") score += 15.0 else if (m.status == "want") score += 8.0
        if (m.favorite) score += 12.0
        score += m.reviews.size * 5.0
        if (m.isSeries) score += m.episodeProgressPercent * 0.15
        score
    }.take(10)

    val topGenres = state.vault.filter { it.status == "watched" || it.favorite }
        .flatMap { m -> m.genreList.map { it to if (m.favorite) 2 else 1 } }
        .groupBy({ it.first }, { it.second })
        .mapValues { it.value.sum() }
        .entries.sortedByDescending { it.value }.take(4).map { it.key.lowercase(Locale.US) }

    val forYou = if (topGenres.isNotEmpty()) {
        state.vault.filter { m ->
            m.status == "want" && m.genreList.any { it.lowercase(Locale.US) in topGenres }
        }.sortedByDescending { it.addedAt }.take(8)
    } else emptyList()

    val watchedCount = state.vault.count { it.status == "watched" }
    val totalHours = state.vault.filter { it.status == "watched" }.sumOf { it.runtime } / 60

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Color.Transparent),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        // Brand Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Image(
                        painter = painterResource(R.drawable.cinevault_logo),
                        contentDescription = "CineVault Logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .border(1.dp, p.primary.copy(alpha = 0.48f), RoundedCornerShape(13.dp))
                    )
                    Column {
                        Text("CINEVAULT", color = p.primary, fontWeight = FontWeight.Black, fontSize = 20.sp, letterSpacing = 1.6.sp)
                        Text(strings.tagline, color = p.textMute, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TmdbStatusPill(state.tmdbStatus, onClick = onRetryTmdb)
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(p.surface)
                            .border(1.5.dp, if (state.authUser != null) p.success.copy(alpha = 0.7f) else p.border, CircleShape)
                            .clickable { onOpenAuth() },
                        contentAlignment = Alignment.Center
                    ) {
                        val user = state.authUser
                        if (user != null) {
                            Text(
                                user.displayName.take(1).uppercase().ifBlank { "U" },
                                color = p.primary,
                                fontWeight = FontWeight.Black,
                                fontSize = 14.sp
                            )
                            if (user.photoUrl.isNotBlank()) {
                                coil.compose.AsyncImage(
                                    model = user.photoUrl,
                                    contentDescription = user.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize().clip(CircleShape)
                                )
                            }
                        } else {
                            Icon(Icons.Rounded.CloudOff, contentDescription = "Sync", tint = p.textDim, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        // Hero Banner Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                p.surfaceHigh,
                                p.surface,
                                p.accent.copy(alpha = 0.22f)
                            )
                        )
                    )
                    .border(1.dp, p.primary.copy(alpha = 0.25f), RoundedCornerShape(24.dp))
                    .padding(20.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(p.primary.copy(alpha = 0.14f))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("✨ SMART MOVIE TRACKER", color = p.primary, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                    }
                    Text(
                        "Track Every\nMovie You Love.",
                        color = p.text,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Black,
                        lineHeight = 32.sp
                    )
                    Text(
                        "Search movies & web series, track multi-season episodes, write spoiler-safe reviews, and sync across devices.",
                        color = p.textDim,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onGoSearch,
                            colors = ButtonDefaults.buttonColors(containerColor = p.primary, contentColor = Color(0xFF0A0614)),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.search, fontWeight = FontWeight.ExtraBold)
                        }
                        OutlinedButton(
                            onClick = onRandomPick,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Icon(Icons.Rounded.Casino, contentDescription = null, tint = p.primary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.randomPick, color = p.text, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Website-matched Theme Picker (6 Accent Themes + 4 Special Themes)
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(p.surface)
                    .border(1.dp, p.border, RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "THEME",
                        color = p.textMute,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.6.sp
                    )
                    AccentTheme.STANDARD.forEach { theme ->
                        val (c1, c2, _) = accentPair(theme)
                        val selected = state.settings.accent.equals(theme.key, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(c1, c2)))
                                .border(
                                    if (selected) 2.dp else 1.dp,
                                    if (selected) p.text else Color.Transparent,
                                    CircleShape
                                )
                                .clickable { onSelectTheme(theme) }
                        )
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(AccentTheme.SPECIAL) { theme ->
                        val (c1, c2, _) = accentPair(theme)
                        val selected = state.settings.accent.equals(theme.key, ignoreCase = true)
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(if (selected) p.primary.copy(alpha = 0.16f) else p.surfaceHigh)
                                .border(
                                    1.dp,
                                    if (selected) p.primary else p.border,
                                    RoundedCornerShape(99.dp)
                                )
                                .clickable { onSelectTheme(theme) }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(c1, c2)))
                            )
                            Text(
                                theme.displayName,
                                color = if (selected) p.primary else p.textDim,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // Compact Stats Strip
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniStatTile("🎬", state.vault.size.toString(), "Total", Modifier.weight(1f), onGoVault)
                MiniStatTile("▶️", watchingList.size.toString(), "Active", Modifier.weight(1f), onGoVault)
                MiniStatTile("✅", watchedCount.toString(), "Watched", Modifier.weight(1f), onGoVault)
                MiniStatTile("⏱️", "${totalHours}h", "Hours", Modifier.weight(1f), onGoVault)
            }
        }

        // Continue Watching
        if (watchingList.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(strings.continueWatching, "Pick up where you left off")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(watchingList, key = { "cw-${it.id}" }) { movie ->
                            ContinueWatchingCard(movie = movie, onClick = { onOpenMovie(movie.id) })
                        }
                    }
                }
            }
        }

        // Top Rated
        if (topRated.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(strings.topRated, "Your highest-rated picks")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        itemsIndexed(topRated, key = { _, m -> "tr-${m.id}" }) { idx, movie ->
                            RankedMiniPosterCard(
                                movie = movie,
                                badgeText = "#${idx + 1}",
                                subtitle = "★ ${if (movie.userRating % 1.0 == 0.0) movie.userRating.toInt() else movie.userRating}/5",
                                onClick = { onOpenMovie(movie.id) }
                            )
                        }
                    }
                }
            }
        }

        // For You
        if (forYou.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(strings.forYou, "Matches your favorite genres")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(forYou, key = { "fy-${it.id}" }) { movie ->
                            RankedMiniPosterCard(
                                movie = movie,
                                badgeText = "FOR YOU",
                                subtitle = movie.genreList.firstOrNull() ?: movie.year,
                                onClick = { onOpenMovie(movie.id) }
                            )
                        }
                    }
                }
            }
        }

        // Trending in Vault
        if (trending.size >= 3) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(strings.trending, "Most active in your vault")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        itemsIndexed(trending, key = { _, m -> "td-${m.id}" }) { idx, movie ->
                            RankedMiniPosterCard(
                                movie = movie,
                                badgeText = "🔥 ${idx + 1}",
                                subtitle = if (movie.tmdbRating > 0) "TMDB ${"%.1f".format(movie.tmdbRating)}" else movie.year,
                                onClick = { onOpenMovie(movie.id) }
                            )
                        }
                    }
                }
            }
        }

        // Upcoming Releases (Live from TMDB Render proxy)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(
                    strings.upcomingReleases,
                    "Coming in the next 90 days",
                    actionLabel = if (state.upcomingReleases.isEmpty()) "Load" else "Refresh",
                    onAction = { onRetryTmdb() }
                )
                when {
                    state.isLoadingUpcoming -> {
                        Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = p.primary, modifier = Modifier.size(28.dp))
                        }
                    }
                    state.upcomingReleases.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(p.surface)
                                .border(1.dp, p.border, RoundedCornerShape(16.dp))
                                .padding(18.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "Tap Load to fetch upcoming releases from TMDB.",
                                color = p.textDim,
                                fontSize = 12.sp
                            )
                        }
                    }
                    else -> {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(state.upcomingReleases, key = { "up-${it.id}" }) { rel ->
                                UpcomingCard(rel) { onSearchTitle(rel.title) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniStatTile(emoji: String, value: String, label: String, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalCinePalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(p.surface)
            .border(1.dp, p.border, RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(emoji, fontSize = 15.sp)
        Text(value, color = p.primary, fontWeight = FontWeight.Black, fontSize = 18.sp)
        Text(label, color = p.textMute, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ContinueWatchingCard(movie: MovieItem, onClick: () -> Unit) {
    val p = LocalCinePalette.current
    val pct = if (movie.isSeries) movie.episodeProgressPercent else 50
    Row(
        modifier = Modifier
            .width(240.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(p.surface)
            .border(1.dp, p.border, RoundedCornerShape(18.dp))
            .clickable { onClick() }
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PosterArtwork(
            posterUrl = movie.poster,
            title = movie.title,
            modifier = Modifier
                .width(66.dp)
                .height(96.dp)
                .clip(RoundedCornerShape(12.dp))
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(movie.title, color = p.text, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                if (movie.isSeries) "${movie.watchedEpisodesCount}/${movie.effectiveTotalEpisodes} episodes" else "In progress",
                color = p.textDim,
                fontSize = 11.sp
            )
            LinearProgressIndicator(
                progress = { pct / 100f },
                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(99.dp)),
                color = p.primary,
                trackColor = p.surfaceHigh
            )
        }
    }
}

@Composable
private fun RankedMiniPosterCard(movie: MovieItem, badgeText: String, subtitle: String, onClick: () -> Unit) {
    val p = LocalCinePalette.current
    Column(
        modifier = Modifier
            .width(126.dp)
            .clickable { onClick() },
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(14.dp))
                .border(1.dp, p.border, RoundedCornerShape(14.dp))
        ) {
            PosterArtwork(posterUrl = movie.poster, title = movie.title, modifier = Modifier.fillMaxSize())
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(7.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.78f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(badgeText, color = p.primary, fontSize = 9.sp, fontWeight = FontWeight.Black)
            }
        }
        Text(movie.title, color = p.text, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(subtitle, color = p.textDim, fontSize = 10.sp)
    }
}

@Composable
private fun UpcomingCard(rel: UpcomingRelease, onClick: () -> Unit) {
    val p = LocalCinePalette.current
    val daysText = runCatching {
        val dt = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(rel.releaseDate)
        val diff = ((dt?.time ?: 0L) - Date().time) / 86_400_000L
        if (diff > 0) "${diff}d left" else rel.releaseDate
    }.getOrDefault(rel.releaseDate)

    Column(
        modifier = Modifier
            .width(126.dp)
            .clickable { onClick() },
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(14.dp))
                .border(1.dp, p.border, RoundedCornerShape(14.dp))
        ) {
            PosterArtwork(posterUrl = rel.poster, title = rel.title, modifier = Modifier.fillMaxSize())
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(7.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(p.primary)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(daysText, color = Color(0xFF0A0614), fontSize = 9.sp, fontWeight = FontWeight.Black)
            }
        }
        Text(rel.title, color = p.text, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(rel.releaseDate, color = p.textDim, fontSize = 10.sp)
    }
}
