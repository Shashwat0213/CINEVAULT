package com.cinevault.app.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import coil.compose.AsyncImage
import com.cinevault.app.R
import com.cinevault.app.data.MovieItem
import com.cinevault.app.data.SearchResultItem
import com.cinevault.app.ui.components.FilterChipPill
import com.cinevault.app.ui.components.HeaderIconButton
import com.cinevault.app.ui.components.PosterTile
import com.cinevault.app.ui.components.PremiumButton
import com.cinevault.app.ui.theme.LocalCvColors
import com.cinevault.app.viewmodel.AppUiState
import kotlinx.coroutines.delay

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    state: AppUiState,
    onOpenSearch: () -> Unit,
    onOpenWatchlist: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAuth: () -> Unit,
    onOpenGuide: () -> Unit,
    onPickRandom: () -> Unit,
    onRefresh: () -> Unit,
    onOpenPreview: (SearchResultItem) -> Unit,
    onQuickAdd: (SearchResultItem) -> Unit,
    onOpenDetail: (String) -> Unit,
    onIncrementEpisode: (String) -> Unit
) {
    val c = LocalCvColors.current
    var feedTab by remember { mutableIntStateOf(0) } // 0 = Trending in India, 1 = Upcoming

    val vaultTmdbKeys = remember(state.vault) {
        state.vault.mapNotNull { m -> m.tmdbId?.let { "${if (m.isSeries) "tv" else "m"}-$it" } }.toSet()
    }
    val continueWatching = remember(state.vault) {
        state.vault.filter { it.status == "watching" }.take(10)
    }
    val hindiIds = remember(state.hindiMovies) { state.hindiMovies.mapNotNull { it.tmdbId }.toSet() }
    val seriesIds = remember(state.indianSeries) { state.indianSeries.mapNotNull { it.tmdbId }.toSet() }
    val specialIds = remember(state.specialShows) { state.specialShows.mapNotNull { it.tmdbId }.toSet() }

    // Auto-sliding banner blends Latest Hindi + Pan-India Hits + Indian Web Series + Special Shows
    val bannerItems = remember(state.hindiMovies, state.trendingMovies, state.indianSeries, state.specialShows) {
        val hi = state.hindiMovies.filter { it.backdrop.isNotBlank() || it.poster.isNotBlank() }.take(2)
        val ind = state.trendingMovies.filter { it.backdrop.isNotBlank() || it.poster.isNotBlank() }.take(2)
        val ser = state.indianSeries.filter { it.backdrop.isNotBlank() || it.poster.isNotBlank() }.take(1)
        val sp = state.specialShows.filter { it.backdrop.isNotBlank() || it.poster.isNotBlank() }.take(2)
        (hi + ind + ser + sp).distinctBy { "${it.type}-${it.tmdbId}" }.take(7)
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Stylish Header with Frosted Squircle Icon Buttons
        item(span = { GridItemSpan(2) }) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Image(
                    painter = painterResource(R.drawable.cinevault_logo),
                    contentDescription = "CineVault",
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .border(1.dp, c.border, RoundedCornerShape(11.dp))
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "CineVault",
                        color = c.text,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 22.sp
                    )
                    Text(
                        text = "India Edition",
                        color = c.textSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                HeaderIconButton(
                    icon = Icons.AutoMirrored.Rounded.HelpOutline,
                    contentDescription = "App Guide",
                    tint = c.textSecondary,
                    onClick = onOpenGuide
                )
                Spacer(Modifier.width(8.dp))
                HeaderIconButton(
                    icon = Icons.Rounded.Casino,
                    contentDescription = "Random pick",
                    highlighted = true,
                    onClick = onPickRandom
                )
                Spacer(Modifier.width(8.dp))
                HeaderIconButton(
                    icon = Icons.Rounded.Search,
                    contentDescription = "Search",
                    onClick = onOpenSearch
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.surface)
                        .border(1.dp, c.border, RoundedCornerShape(12.dp))
                        .clickable { if (state.authUser != null) onOpenSettings() else onOpenAuth() },
                    contentAlignment = Alignment.Center
                ) {
                    val photo = state.authUser?.photoUrl.orEmpty()
                    if (photo.isNotBlank()) {
                        AsyncImage(model = photo, contentDescription = "Account", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    } else if (state.authUser != null) {
                        Text(
                            text = state.authUser.displayName.ifBlank { state.authUser.email }.take(1).uppercase(),
                            color = c.primary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    } else {
                        Icon(Icons.Rounded.Person, contentDescription = "Sign in", tint = c.textSecondary, modifier = Modifier.size(19.dp))
                    }
                }
            }
        }

        // Auto-Sliding Indian Cinema Banner Carousel
        if (bannerItems.isNotEmpty()) {
            item(span = { GridItemSpan(2) }) {
                val pagerState = rememberPagerState(pageCount = { bannerItems.size })
                LaunchedEffect(bannerItems.size) {
                    while (true) {
                        delay(4200L)
                        if (!pagerState.isScrollInProgress && bannerItems.size > 1) {
                            val next = (pagerState.currentPage + 1) % bannerItems.size
                            pagerState.animateScrollToPage(next)
                        }
                    }
                }
                Column {
                    HorizontalPager(
                        state = pagerState,
                        pageSpacing = 12.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(222.dp)
                    ) { page ->
                        val item = bannerItems[page]
                        val key = "${if (item.isSeries) "tv" else "m"}-${item.tmdbId}"
                        val inVault = key in vaultTmdbKeys
                        val badgeLabel = when {
                            item.isSeries && item.tmdbId in specialIds -> "SPECIAL SHOW"
                            item.isSeries && item.tmdbId in seriesIds -> "INDIAN SERIES"
                            !item.isSeries && item.tmdbId in hindiIds -> "LATEST HINDI"
                            else -> "TRENDING IN INDIA"
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(22.dp))
                                .background(c.surfaceElevated)
                                .border(1.dp, c.border, RoundedCornerShape(22.dp))
                                .clickable { onOpenPreview(item) }
                        ) {
                            AsyncImage(
                                model = item.backdrop.ifBlank { item.poster },
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                Color.Black.copy(alpha = 0.08f),
                                                Color.Black.copy(alpha = 0.35f),
                                                Color.Black.copy(alpha = 0.92f)
                                            )
                                        )
                                    )
                            )
                            // Sleek top-left frosted label
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(14.dp)
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(Color.Black.copy(alpha = 0.65f))
                                    .border(0.8.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(99.dp))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = badgeLabel,
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp
                                )
                                if (item.rating > 0) {
                                    Spacer(Modifier.width(7.dp))
                                    Icon(Icons.Rounded.Star, null, tint = c.star, modifier = Modifier.size(12.dp))
                                    Spacer(Modifier.width(2.dp))
                                    Text("%.1f".format(item.rating), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(16.dp)
                            ) {
                                Text(
                                    text = item.title,
                                    color = Color.White,
                                    fontSize = 21.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (item.year.isNotBlank() && item.year != "—") {
                                    Text(
                                        text = "${item.year} • ${if (item.isSeries) "Web Series" else "Feature Film"}",
                                        color = Color.White.copy(alpha = 0.78f),
                                        fontSize = 12.sp
                                    )
                                }
                                Spacer(Modifier.height(10.dp))
                                PremiumButton(
                                    text = if (inVault) "In Watchlist" else "Add to Watchlist",
                                    icon = if (inVault) Icons.Rounded.Check else Icons.Rounded.Add,
                                    successStyle = inVault,
                                    height = 38.dp,
                                    onClick = { if (inVault) onOpenPreview(item) else onQuickAdd(item) }
                                )
                            }
                        }
                    }

                    if (bannerItems.size > 1) {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            repeat(bannerItems.size) { idx ->
                                val active = pagerState.currentPage == idx
                                Box(
                                    modifier = Modifier
                                        .padding(horizontal = 3.dp)
                                        .height(5.dp)
                                        .width(if (active) 22.dp else 6.dp)
                                        .animateContentSize()
                                        .clip(RoundedCornerShape(99.dp))
                                        .background(if (active) c.primaryGradient else Brush.horizontalGradient(listOf(c.textMuted.copy(alpha = 0.4f), c.textMuted.copy(alpha = 0.4f))))
                                )
                            }
                        }
                    }
                }
            }
        }

        // Latest Hindi Movies Row
        if (state.hindiMovies.isNotEmpty()) {
            item(span = { GridItemSpan(2) }) {
                Column {
                    SectionHeading("Latest Hindi Movies", "BOLLYWOOD")
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(state.hindiMovies, key = { "hi-${it.tmdbId}" }) { item ->
                            val inVault = "m-${item.tmdbId}" in vaultTmdbKeys
                            PosterTile(
                                title = item.title,
                                subtitle = item.year.takeIf { it != "—" } ?: "Hindi",
                                posterUrl = item.poster,
                                rating = item.rating,
                                badge = "HINDI",
                                inVault = inVault,
                                onClick = { onOpenPreview(item) },
                                onQuickAdd = { onQuickAdd(item) },
                                modifier = Modifier.width(128.dp)
                            )
                        }
                    }
                }
            }
        }

        // Continue Watching (if active)
        if (continueWatching.isNotEmpty()) {
            item(span = { GridItemSpan(2) }) {
                Column {
                    SectionHeading("Continue Watching", "${continueWatching.size}")
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(continueWatching, key = { "cw-${it.id}" }) { movie ->
                            ContinueWatchingCard(
                                movie = movie,
                                onOpen = { onOpenDetail(movie.id) },
                                onNextEp = { onIncrementEpisode(movie.id) }
                            )
                        }
                    }
                }
            }
        }

        // Popular Indian Web Series Row
        if (state.indianSeries.isNotEmpty()) {
            item(span = { GridItemSpan(2) }) {
                Column {
                    SectionHeading("Popular Indian Series", "OTT")
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(state.indianSeries, key = { "ser-${it.tmdbId}" }) { item ->
                            val inVault = "tv-${item.tmdbId}" in vaultTmdbKeys
                            PosterTile(
                                title = item.title,
                                subtitle = item.year.takeIf { it != "—" } ?: "Series",
                                posterUrl = item.poster,
                                rating = item.rating,
                                badge = "SERIES",
                                inVault = inVault,
                                onClick = { onOpenPreview(item) },
                                onQuickAdd = { onQuickAdd(item) },
                                modifier = Modifier.width(128.dp)
                            )
                        }
                    }
                }
            }
        }

        // Special Shows Shelf (Top-rated Originals & Specials)
        if (state.specialShows.isNotEmpty()) {
            item(span = { GridItemSpan(2) }) {
                Column {
                    SectionHeading("Special Shows", "TOP RATED")
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(state.specialShows, key = { "sp-${it.tmdbId}" }) { item ->
                            val inVault = "tv-${item.tmdbId}" in vaultTmdbKeys
                            PosterTile(
                                title = item.title,
                                subtitle = item.year.takeIf { it != "—" } ?: "Special",
                                posterUrl = item.poster,
                                rating = item.rating,
                                badge = "SPECIAL",
                                inVault = inVault,
                                onClick = { onOpenPreview(item) },
                                onQuickAdd = { onQuickAdd(item) },
                                modifier = Modifier.width(128.dp)
                            )
                        }
                    }
                }
            }
        }

        // Your Watchlist Preview directly on Home
        if (state.vault.isNotEmpty()) {
            item(span = { GridItemSpan(2) }) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("Your Watchlist", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text(
                            text = "See All (${state.vault.size})",
                            color = c.primary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable(onClick = onOpenWatchlist)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(state.vault.take(10), key = { "home-v-${it.id}" }) { movie ->
                            PosterTile(
                                title = movie.title,
                                subtitle = movie.status.replaceFirstChar { it.uppercase() },
                                posterUrl = movie.poster,
                                rating = if (movie.userRating > 0) movie.userRating else movie.tmdbRating,
                                badge = if (movie.isSeries) "TV" else null,
                                progress = if (movie.isSeries && movie.effectiveTotalEpisodes > 0) movie.episodeProgressPercent / 100f else null,
                                onClick = { onOpenDetail(movie.id) },
                                modifier = Modifier.width(122.dp)
                            )
                        }
                    }
                }
            }
        }

        // Feed Toggle: Trending in India | Upcoming India
        item(span = { GridItemSpan(2) }) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilterChipPill("Trending in India", feedTab == 0, { feedTab = 0 })
                FilterChipPill("Upcoming", feedTab == 1, { feedTab = 1 })
                Spacer(Modifier.weight(1f))
                if (state.isLoadingHome) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = c.primary)
                } else {
                    Text(
                        text = "Refresh",
                        color = c.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.clickable(onClick = onRefresh)
                    )
                }
            }
        }

        if (state.homeError != null && state.trendingMovies.isEmpty() && state.hindiMovies.isEmpty()) {
            item(span = { GridItemSpan(2) }) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp)
                ) {
                    Text(state.homeError, color = c.textSecondary, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = onRefresh) {
                        Text("Retry", color = c.primary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else if (feedTab == 0) {
            items(state.trendingMovies, key = { "tr-${it.source}-${it.sourceId}-${it.type}" }) { item ->
                val key = "${if (item.isSeries) "tv" else "m"}-${item.tmdbId}"
                val inVault = key in vaultTmdbKeys
                PosterTile(
                    title = item.title,
                    subtitle = listOfNotNull(
                        item.year.takeIf { it.isNotBlank() && it != "—" },
                        if (item.isSeries) "Series" else "Movie"
                    ).joinToString(" • "),
                    posterUrl = item.poster,
                    rating = item.rating,
                    inVault = inVault,
                    onClick = { onOpenPreview(item) },
                    onQuickAdd = { onQuickAdd(item) }
                )
            }
        } else {
            items(state.upcomingReleases, key = { "up-${it.id}" }) { up ->
                val asResult = SearchResultItem(
                    source = "tmdb",
                    sourceId = up.id.toString(),
                    tmdbId = up.id,
                    type = "movie",
                    title = up.title,
                    year = up.releaseDate.take(4),
                    releaseDate = up.releaseDate,
                    poster = up.poster,
                    backdrop = "",
                    overview = up.overview,
                    rating = up.rating
                )
                val inVault = "m-${up.id}" in vaultTmdbKeys
                PosterTile(
                    title = up.title,
                    subtitle = up.releaseDate.ifBlank { "Coming soon" },
                    posterUrl = up.poster,
                    rating = up.rating,
                    inVault = inVault,
                    onClick = { onOpenPreview(asResult) },
                    onQuickAdd = { onQuickAdd(asResult) }
                )
            }
        }
    }
}

@Composable
private fun SectionHeading(title: String, tag: String) {
    val c = LocalCvColors.current
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(title, color = c.text, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Text(
            text = tag,
            color = c.textSecondary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(c.surfaceElevated)
                .border(0.8.dp, c.border, RoundedCornerShape(6.dp))
                .padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun ContinueWatchingCard(
    movie: MovieItem,
    onOpen: () -> Unit,
    onNextEp: () -> Unit
) {
    val c = LocalCvColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .width(248.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(c.surface)
            .border(1.dp, c.border, RoundedCornerShape(16.dp))
            .clickable(onClick = onOpen)
            .padding(10.dp)
    ) {
        Box(
            modifier = Modifier
                .width(48.dp)
                .height(68.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(c.surfaceElevated)
        ) {
            if (movie.poster.isNotBlank()) {
                AsyncImage(model = movie.poster, contentDescription = movie.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(movie.title, color = c.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            if (movie.isSeries && movie.effectiveTotalEpisodes > 0) {
                Text(
                    "${movie.watchedEpisodesCount}/${movie.effectiveTotalEpisodes} episodes",
                    color = c.textSecondary,
                    fontSize = 11.sp
                )
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { movie.episodeProgressPercent / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(99.dp)),
                    color = c.primary,
                    trackColor = c.surfaceElevated
                )
            } else {
                Text(movie.year.ifBlank { "Watching" }, color = c.textSecondary, fontSize = 11.sp)
            }
        }
        if (movie.isSeries) {
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.primary.copy(alpha = 0.16f))
                    .border(0.8.dp, c.primary.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                    .clickable(onClick = onNextEp),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Next episode", tint = c.primary, modifier = Modifier.size(18.dp))
            }
        }
    }
}
