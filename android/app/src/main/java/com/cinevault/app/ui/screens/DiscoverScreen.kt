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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.cinevault.app.R
import com.cinevault.app.data.MovieItem
import com.cinevault.app.data.UpcomingRelease
import com.cinevault.app.ui.components.PosterArtwork
import com.cinevault.app.ui.components.SectionHeader
import com.cinevault.app.ui.components.TmdbStatusPill
import com.cinevault.app.ui.theme.CvStrings
import com.cinevault.app.ui.theme.LocalCinePalette
import com.cinevault.app.viewmodel.VaultUiState
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun DiscoverScreen(
    state: VaultUiState,
    strings: CvStrings,
    onOpenMovie: (String) -> Unit,
    onGoSearch: () -> Unit,
    onRandomPick: () -> Unit,
    onRetryTmdb: () -> Unit,
    onSearchTitle: (String) -> Unit,
    onOpenAuth: () -> Unit,
    onOpenProfile: () -> Unit
) {
    val p = LocalCinePalette.current
    val onPrimary = MaterialTheme.colorScheme.onPrimary

    val watchingList = remember(state.vault) {
        state.vault.filter {
            it.status == "watching" || (it.isSeries && it.episodeProgressPercent in 1..99)
        }.sortedByDescending { it.lastWatched ?: it.watchedAt ?: it.addedAt }
    }

    val topRated = remember(state.vault) {
        state.vault.filter { it.userRating > 0 }
            .sortedWith(compareByDescending<MovieItem> { it.userRating }.thenByDescending { it.addedAt })
            .take(10)
    }

    val spotlightMovie = remember(watchingList, topRated, state.vault) {
        watchingList.firstOrNull { it.backdrop.isNotBlank() || it.poster.isNotBlank() }
            ?: topRated.firstOrNull { it.backdrop.isNotBlank() || it.poster.isNotBlank() }
            ?: state.vault.firstOrNull { it.backdrop.isNotBlank() || it.poster.isNotBlank() }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Color.Transparent),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        // Minimal Clean Header
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Image(
                        painter = painterResource(R.drawable.cinevault_logo),
                        contentDescription = "CineVault Logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(11.dp))
                    )
                    Text(
                        text = "CINEVAULT",
                        color = p.primary,
                        fontWeight = FontWeight.Black,
                        fontSize = 20.sp,
                        letterSpacing = 2.sp
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TmdbStatusPill(state.tmdbStatus, onClick = onRetryTmdb)
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(p.surface)
                            .border(
                                1.5.dp,
                                if (state.authUser != null) p.success.copy(alpha = 0.75f) else p.border,
                                CircleShape
                            )
                            .clickable {
                                if (state.authUser != null) onOpenProfile() else onOpenAuth()
                            },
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
                                AsyncImage(
                                    model = user.photoUrl,
                                    contentDescription = user.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize().clip(CircleShape)
                                )
                            }
                        } else {
                            Icon(Icons.Rounded.PersonOutline, contentDescription = "Sign In", tint = p.textDim, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        // Single Cinematic Spotlight Hero (no redundant sections)
        item(key = "hero") {
            if (spotlightMovie != null) {
                SpotlightHeroCard(
                    movie = spotlightMovie,
                    isResume = spotlightMovie.status == "watching",
                    onPrimaryColor = onPrimary,
                    onOpen = { onOpenMovie(spotlightMovie.id) },
                    onRandom = onRandomPick,
                    onSearch = onGoSearch
                )
            } else {
                WelcomeHeroCard(
                    strings = strings,
                    onPrimaryColor = onPrimary,
                    onSearch = onGoSearch,
                    onRandom = onRandomPick
                )
            }
        }

        // Continue Watching (only shown when active)
        if (watchingList.isNotEmpty()) {
            item(key = "continue") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(strings.continueWatching)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(watchingList, key = { "cw-${it.id}" }) { movie ->
                            ContinueWatchingCard(movie = movie, onClick = { onOpenMovie(movie.id) })
                        }
                    }
                }
            }
        }

        // Top Rated (only shown when rated)
        if (topRated.isNotEmpty()) {
            item(key = "top_rated") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(strings.topRated)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        itemsIndexed(topRated, key = { _, m -> "tr-${m.id}" }) { idx, movie ->
                            RankedMiniPosterCard(
                                movie = movie,
                                badgeText = "#${idx + 1}",
                                subtitle = "★ ${if (movie.userRating % 1.0 == 0.0) movie.userRating.toInt() else movie.userRating}/5",
                                highlightBadge = idx < 3,
                                onClick = { onOpenMovie(movie.id) }
                            )
                        }
                    }
                }
            }
        }

        // Upcoming Releases (Live from TMDB)
        item(key = "upcoming") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(
                    strings.upcomingReleases,
                    actionLabel = if (state.upcomingReleases.isEmpty()) "Load" else "Refresh",
                    onAction = onRetryTmdb
                )
                when {
                    state.isLoadingUpcoming -> {
                        Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = p.primary, modifier = Modifier.size(26.dp), strokeWidth = 2.5.dp)
                        }
                    }
                    state.upcomingReleases.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(p.cardRadius))
                                .background(p.surface)
                                .border(1.dp, p.border, RoundedCornerShape(p.cardRadius))
                                .clickable { onRetryTmdb() }
                                .padding(18.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Tap to load upcoming releases from TMDB.", color = p.textDim, fontSize = 12.sp)
                        }
                    }
                    else -> {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(state.upcomingReleases, key = { "up-${it.id}" }) { rel ->
                                UpcomingCard(rel, onPrimary) { onSearchTitle(rel.title) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpotlightHeroCard(
    movie: MovieItem,
    isResume: Boolean,
    onPrimaryColor: Color,
    onOpen: () -> Unit,
    onRandom: () -> Unit,
    onSearch: () -> Unit
) {
    val p = LocalCinePalette.current
    val bgUrl = movie.backdrop.ifBlank { movie.poster }
    val heroShape = RoundedCornerShape(p.cardRadius.coerceAtLeast(14.dp).coerceAtMost(22.dp))
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(232.dp)
            .clip(heroShape)
            .background(p.surface)
            .clickable { onOpen() }
    ) {
        if (bgUrl.isNotBlank()) {
            AsyncImage(
                model = bgUrl,
                contentDescription = movie.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().alpha(0.72f)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.1f),
                            p.bg.copy(alpha = 0.65f),
                            p.bg.copy(alpha = 0.96f)
                        )
                    )
                )
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(14.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(p.primary)
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                if (isResume) "RESUME WATCHING" else "SPOTLIGHT",
                color = onPrimaryColor,
                fontSize = 9.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.sp
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                movie.title,
                color = Color.White,
                fontSize = 23.sp,
                fontWeight = FontWeight.Black,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 26.sp
            )
            Text(
                buildString {
                    append(movie.year)
                    if (movie.tmdbRating > 0) append("  •  ★ ${"%.1f".format(movie.tmdbRating)}")
                    movie.genreList.firstOrNull()?.let { append("  •  $it") }
                    if (movie.isSeries && movie.effectiveTotalEpisodes > 0) {
                        append("  •  ${movie.watchedEpisodesCount}/${movie.effectiveTotalEpisodes} ep")
                    }
                },
                color = Color.White.copy(alpha = 0.82f),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = onOpen,
                    colors = ButtonDefaults.buttonColors(containerColor = p.primary, contentColor = onPrimaryColor),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    modifier = Modifier.height(38.dp)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isResume) "Continue" else "Open", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                }
                IconButton(
                    onClick = onRandom,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.14f))
                ) {
                    Icon(Icons.Rounded.Casino, contentDescription = "Random", tint = Color.White, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = onSearch,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.14f))
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = "Search", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun WelcomeHeroCard(
    strings: CvStrings,
    onPrimaryColor: Color,
    onSearch: () -> Unit,
    onRandom: () -> Unit
) {
    val p = LocalCinePalette.current
    val heroShape = RoundedCornerShape(p.cardRadius.coerceAtLeast(14.dp).coerceAtMost(22.dp))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(heroShape)
            .background(Brush.linearGradient(listOf(p.surfaceHigh, p.surface)))
            .border(1.dp, p.border, heroShape)
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "Track Every\nMovie You Love.",
            color = p.text,
            fontSize = 28.sp,
            fontWeight = FontWeight.Black,
            lineHeight = 32.sp
        )
        Text(
            "Search movies & series, track episodes, sync across devices, and keep your watchlist clean.",
            color = p.textDim,
            fontSize = 13.sp,
            lineHeight = 19.sp
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onSearch,
                colors = ButtonDefaults.buttonColors(containerColor = p.primary, contentColor = onPrimaryColor),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(strings.search, fontWeight = FontWeight.ExtraBold)
            }
            OutlinedButton(
                onClick = onRandom,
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

@Composable
private fun ContinueWatchingCard(movie: MovieItem, onClick: () -> Unit) {
    val p = LocalCinePalette.current
    val pct = if (movie.isSeries) movie.episodeProgressPercent else 50
    Row(
        modifier = Modifier
            .width(240.dp)
            .clip(RoundedCornerShape(p.cardRadius.coerceAtLeast(8.dp)))
            .background(p.surface)
            .border(1.dp, p.border, RoundedCornerShape(p.cardRadius.coerceAtLeast(8.dp)))
            .clickable { onClick() }
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PosterArtwork(
            posterUrl = movie.poster,
            title = movie.title,
            modifier = Modifier
                .width(60.dp)
                .height(88.dp)
                .clip(RoundedCornerShape((p.cardRadius - 4.dp).coerceAtLeast(4.dp)))
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(movie.title, color = p.text, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                if (movie.isSeries) "${movie.watchedEpisodesCount}/${movie.effectiveTotalEpisodes} episodes" else "Watching",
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
private fun RankedMiniPosterCard(
    movie: MovieItem,
    badgeText: String,
    subtitle: String,
    highlightBadge: Boolean,
    onClick: () -> Unit
) {
    val p = LocalCinePalette.current
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    Column(
        modifier = Modifier
            .width(124.dp)
            .clickable { onClick() },
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(p.cardRadius))
        ) {
            PosterArtwork(posterUrl = movie.poster, title = movie.title, modifier = Modifier.fillMaxSize())
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(7.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (highlightBadge) p.primary else Color.Black.copy(alpha = 0.78f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(badgeText, color = if (highlightBadge) onPrimary else p.primary, fontSize = 9.sp, fontWeight = FontWeight.Black)
            }
        }
        Text(movie.title, color = p.text, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(subtitle, color = p.textDim, fontSize = 10.sp)
    }
}

@Composable
private fun UpcomingCard(rel: UpcomingRelease, onPrimaryColor: Color, onClick: () -> Unit) {
    val p = LocalCinePalette.current
    val daysText = remember(rel.releaseDate) {
        runCatching {
            val dt = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(rel.releaseDate) ?: return@runCatching rel.releaseDate
            val todayCal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
            val diffDays = ((dt.time - todayCal.timeInMillis) / 86_400_000L).toInt()
            when {
                diffDays > 0 -> "${diffDays}d left"
                diffDays == 0 -> "Today"
                else -> "Out now"
            }
        }.getOrDefault(rel.releaseDate)
    }

    Column(
        modifier = Modifier
            .width(124.dp)
            .clickable { onClick() },
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(p.cardRadius))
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
                Text(daysText, color = onPrimaryColor, fontSize = 9.sp, fontWeight = FontWeight.Black)
            }
        }
        Text(rel.title, color = p.text, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(rel.releaseDate, color = p.textDim, fontSize = 10.sp)
    }
}
