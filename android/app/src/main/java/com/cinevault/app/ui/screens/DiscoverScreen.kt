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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.cinevault.app.R
import com.cinevault.app.data.AccentTheme
import com.cinevault.app.data.MovieItem
import com.cinevault.app.data.UpcomingRelease
import com.cinevault.app.ui.components.PosterArtwork
import com.cinevault.app.ui.components.SectionHeader
import com.cinevault.app.ui.components.TmdbStatusPill
import com.cinevault.app.ui.components.bounceClick
import com.cinevault.app.ui.components.genreTint
import com.cinevault.app.ui.theme.CvStrings
import com.cinevault.app.ui.theme.LocalCinePalette
import com.cinevault.app.ui.theme.accentPair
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
    onGoVault: () -> Unit,
    onRandomPick: () -> Unit,
    onRetryTmdb: () -> Unit,
    onSearchTitle: (String) -> Unit,
    onOpenAuth: () -> Unit,
    onSelectTheme: (AccentTheme) -> Unit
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

    val trending = remember(state.vault) {
        state.vault.sortedByDescending { m ->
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
    }

    val forYou = remember(state.vault) {
        val topGenres = state.vault.filter { it.status == "watched" || it.favorite }
            .flatMap { m -> m.genreList.map { it to if (m.favorite) 2 else 1 } }
            .groupBy({ it.first }, { it.second })
            .mapValues { it.value.sum() }
            .entries.sortedByDescending { it.value }.take(4).map { it.key.lowercase(Locale.US) }

        if (topGenres.isNotEmpty()) {
            state.vault.filter { m ->
                m.status == "want" && m.genreList.any { it.lowercase(Locale.US) in topGenres }
            }.sortedByDescending { it.addedAt }.take(8)
        } else emptyList()
    }

    val spotlightMovie = remember(watchingList, topRated, state.vault) {
        watchingList.firstOrNull { it.backdrop.isNotBlank() || it.poster.isNotBlank() }
            ?: topRated.firstOrNull { it.backdrop.isNotBlank() || it.poster.isNotBlank() }
            ?: state.vault.firstOrNull { it.backdrop.isNotBlank() || it.poster.isNotBlank() }
    }

    val watchedCount = remember(state.vault) { state.vault.count { it.status == "watched" } }
    val totalHours = remember(state.vault) { state.vault.filter { it.status == "watched" }.sumOf { it.runtime } / 60 }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Color.Transparent),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Floating Brand Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .border(1.2.dp, Brush.linearGradient(listOf(p.primary, p.accent)), RoundedCornerShape(13.dp))
                    ) {
                        Image(
                            painter = painterResource(R.drawable.cinevault_logo),
                            contentDescription = "CineVault Logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Column {
                        Text(
                            text = "CINEVAULT",
                            style = TextStyle(
                                brush = Brush.linearGradient(listOf(p.primary, p.accent)),
                                fontWeight = FontWeight.Black,
                                fontSize = 21.sp,
                                letterSpacing = 2.sp
                            )
                        )
                        Text(
                            strings.tagline.uppercase(Locale.US),
                            color = p.textMute,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.6.sp
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TmdbStatusPill(state.tmdbStatus, onClick = onRetryTmdb)
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .bounceClick { onOpenAuth() }
                            .clip(CircleShape)
                            .background(p.surface)
                            .border(
                                1.5.dp,
                                if (state.authUser != null) p.success.copy(alpha = 0.8f) else p.border,
                                CircleShape
                            ),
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
                            Icon(Icons.Rounded.PersonOutline, contentDescription = "Sign In", tint = p.textDim, modifier = Modifier.size(19.dp))
                        }
                    }
                }
            }
        }

        // Redesigned Cinematic Spotlight Hero
        item {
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

        // Sleek Theme Bar (All 6 Accent + 4 Special Themes)
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(p.cardRadius.coerceAtLeast(10.dp)))
                    .background(p.surface.copy(alpha = 0.92f))
                    .border(1.dp, p.border, RoundedCornerShape(p.cardRadius.coerceAtLeast(10.dp)))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "THEMES",
                        color = p.textMute,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.6.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        AccentTheme.STANDARD.forEach { theme ->
                            val (c1, c2, _) = accentPair(theme)
                            val selected = state.settings.accent.equals(theme.key, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .size(if (selected) 26.dp else 22.dp)
                                    .bounceClick(scaleDown = 0.85f) { onSelectTheme(theme) }
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(c1, c2)))
                                    .border(
                                        if (selected) 2.2.dp else 1.dp,
                                        if (selected) p.text else Color.Transparent,
                                        CircleShape
                                    )
                            )
                        }
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(AccentTheme.SPECIAL) { theme ->
                        val (c1, c2, _) = accentPair(theme)
                        val selected = state.settings.accent.equals(theme.key, ignoreCase = true)
                        Row(
                            modifier = Modifier
                                .bounceClick { onSelectTheme(theme) }
                                .clip(RoundedCornerShape(99.dp))
                                .background(if (selected) p.primary.copy(alpha = 0.16f) else p.surfaceHigh)
                                .border(1.dp, if (selected) p.primary else p.border, RoundedCornerShape(99.dp))
                                .padding(horizontal = 11.dp, vertical = 6.dp),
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

        // Bento Stats Strip
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniStatTile("🎬", state.vault.size.toString(), "Total", p.primary, Modifier.weight(1f), onGoVault)
                MiniStatTile("▶️", watchingList.size.toString(), "Active", p.accent, Modifier.weight(1f), onGoVault)
                MiniStatTile("✅", watchedCount.toString(), "Watched", p.success, Modifier.weight(1f), onGoVault)
                MiniStatTile("⏱️", "${totalHours}h", "Hours", p.warning, Modifier.weight(1f), onGoVault)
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
                    SectionHeader(strings.topRated, "Your highest-rated cinema")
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

        // For You
        if (forYou.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(strings.forYou, "Matches your favorite genres")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(forYou, key = { "fy-${it.id}" }) { movie ->
                            RankedMiniPosterCard(
                                movie = movie,
                                badgeText = "PICK",
                                subtitle = movie.genreList.firstOrNull() ?: movie.year,
                                highlightBadge = true,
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
                                highlightBadge = false,
                                onClick = { onOpenMovie(movie.id) }
                            )
                        }
                    }
                }
            }
        }

        // Upcoming Releases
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
                        Box(Modifier.fillMaxWidth().height(130.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = p.primary, modifier = Modifier.size(28.dp))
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
                                .padding(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "Tap to load upcoming movies live from TMDB.",
                                color = p.textDim,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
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
    val heroShape = RoundedCornerShape(p.cardRadius.coerceAtLeast(14.dp).coerceAtMost(24.dp))
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(226.dp)
            .bounceClick(scaleDown = 0.985f) { onOpen() }
            .clip(heroShape)
            .background(p.surface)
            .border(1.dp, p.primary.copy(alpha = 0.32f), heroShape)
    ) {
        if (bgUrl.isNotBlank()) {
            AsyncImage(
                model = bgUrl,
                contentDescription = movie.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().alpha(0.68f)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.15f),
                            p.bg.copy(alpha = 0.72f),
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
                .background(p.primary.copy(alpha = 0.92f))
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                if (isResume) "▶ RESUME WATCHING" else "✨ VAULT SPOTLIGHT",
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
                color = Color.White.copy(alpha = 0.8f),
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
                        .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(12.dp))
                ) {
                    Icon(Icons.Rounded.Casino, contentDescription = "Random", tint = Color.White, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = onSearch,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.14f))
                        .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(12.dp))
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
    val heroShape = RoundedCornerShape(p.cardRadius.coerceAtLeast(14.dp).coerceAtMost(24.dp))
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(heroShape)
            .background(
                Brush.linearGradient(
                    listOf(p.surfaceHigh, p.surface, p.accent.copy(alpha = 0.22f))
                )
            )
            .border(1.dp, p.primary.copy(alpha = 0.3f), heroShape)
            .padding(22.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .background(p.primary.copy(alpha = 0.15f))
                    .border(1.dp, p.primary.copy(alpha = 0.35f), RoundedCornerShape(99.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    "✨ SMART MOVIE TRACKER",
                    color = p.primary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp
                )
            }
            Text(
                "Track Every\nMovie You Love.",
                color = p.text,
                fontSize = 29.sp,
                fontWeight = FontWeight.Black,
                lineHeight = 33.sp
            )
            Text(
                "Search movies & web series, track every episode, sync with the web, and personalize your cinema universe.",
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
}

@Composable
private fun MiniStatTile(
    emoji: String,
    value: String,
    label: String,
    accentColor: Color,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val p = LocalCinePalette.current
    Column(
        modifier = modifier
            .bounceClick(scaleDown = 0.94f) { onClick() }
            .clip(RoundedCornerShape(p.cardRadius.coerceAtLeast(8.dp)))
            .background(p.surface)
            .border(1.dp, accentColor.copy(alpha = 0.22f), RoundedCornerShape(p.cardRadius.coerceAtLeast(8.dp)))
            .padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(emoji, fontSize = 14.sp)
        Text(value, color = accentColor, fontWeight = FontWeight.Black, fontSize = 19.sp)
        Text(label, color = p.textMute, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ContinueWatchingCard(movie: MovieItem, onClick: () -> Unit) {
    val p = LocalCinePalette.current
    val pct = if (movie.isSeries) movie.episodeProgressPercent else 50
    val accent = genreTint(movie.genre)
    Row(
        modifier = Modifier
            .width(248.dp)
            .bounceClick { onClick() }
            .clip(RoundedCornerShape(p.cardRadius.coerceAtLeast(8.dp)))
            .background(p.surface)
            .border(1.dp, if (p.theme.isSpecial) p.border else accent.copy(alpha = 0.26f), RoundedCornerShape(p.cardRadius.coerceAtLeast(8.dp)))
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(66.dp)
                .height(96.dp)
                .clip(RoundedCornerShape((p.cardRadius - 4.dp).coerceAtLeast(4.dp)))
        ) {
            PosterArtwork(posterUrl = movie.poster, title = movie.title, modifier = Modifier.fillMaxSize())
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = p.primary, modifier = Modifier.size(18.dp))
            }
        }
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
            .width(128.dp)
            .bounceClick { onClick() },
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(p.cardRadius))
                .border(1.dp, p.border, RoundedCornerShape(p.cardRadius))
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
                Text(
                    badgeText,
                    color = if (highlightBadge) onPrimary else p.primary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black
                )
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
            .width(128.dp)
            .bounceClick { onClick() },
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(p.cardRadius))
                .border(1.dp, p.border, RoundedCornerShape(p.cardRadius))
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
