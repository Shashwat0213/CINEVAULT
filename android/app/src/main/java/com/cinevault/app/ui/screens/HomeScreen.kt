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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.cinevault.app.ui.components.PosterTile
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
    onAddResult: (SearchResultItem, Boolean) -> Unit,
    onOpenDetail: (String) -> Unit,
    onIncrementEpisode: (String) -> Unit
) {
    val c = LocalCvColors.current
    var feedTab by remember { mutableIntStateOf(0) } // 0 = Trending, 1 = Upcoming

    val vaultTmdbKeys = remember(state.vault) {
        state.vault.mapNotNull { m -> m.tmdbId?.let { "${if (m.isSeries) "tv" else "m"}-$it" } }.toSet()
    }
    val continueWatching = remember(state.vault) {
        state.vault.filter { it.status == "watching" }.take(10)
    }
    val bannerItems = remember(state.hindiMovies, state.trendingMovies) {
        val hi = state.hindiMovies.filter { it.backdrop.isNotBlank() || it.poster.isNotBlank() }.take(3)
        val tr = state.trendingMovies.filter { it.backdrop.isNotBlank() || it.poster.isNotBlank() }.take(4)
        (hi + tr).distinctBy { "${it.type}-${it.tmdbId}" }.take(6)
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header with Logo, Random Pick, Guide, Search & Account
        item(span = { GridItemSpan(2) }) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Image(
                    painter = painterResource(R.drawable.cinevault_logo),
                    contentDescription = "CineVault",
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "CineVault",
                    color = c.text,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onOpenGuide, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.HelpOutline, contentDescription = "App Guide", tint = c.textSecondary, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onPickRandom, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.Casino, contentDescription = "Random pick", tint = c.primary, modifier = Modifier.size(21.dp))
                }
                IconButton(onClick = onOpenSearch, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.Search, contentDescription = "Search", tint = c.text, modifier = Modifier.size(21.dp))
                }
                Spacer(Modifier.width(4.dp))
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(c.surfaceElevated)
                        .border(1.dp, c.border, CircleShape)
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
                        Icon(Icons.Rounded.Person, contentDescription = "Sign in", tint = c.textSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Continuously Auto-Sliding Banner Carousel (Latest Hindi + Hot Trending)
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
                            .height(216.dp)
                    ) { page ->
                        val item = bannerItems[page]
                        val key = "${if (item.isSeries) "tv" else "m"}-${item.tmdbId}"
                        val inVault = key in vaultTmdbKeys
                        val isHindi = state.hindiMovies.any { it.tmdbId == item.tmdbId && !item.isSeries }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(22.dp))
                                .background(c.surfaceElevated)
                                .border(1.dp, c.border, RoundedCornerShape(22.dp))
                                .clickable { onAddResult(item, true) }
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
                                            listOf(Color.Black.copy(alpha = 0.08f), Color.Black.copy(alpha = 0.90f))
                                        )
                                    )
                            )
                            // Top tag pill
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(14.dp)
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(Color.Black.copy(alpha = 0.62f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = if (isHindi) "LATEST HINDI" else "TRENDING NOW",
                                    color = c.primary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp
                                )
                                if (item.rating > 0) {
                                    Spacer(Modifier.width(6.dp))
                                    Icon(Icons.Rounded.Star, null, tint = c.primary, modifier = Modifier.size(12.dp))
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
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (item.year.isNotBlank() && item.year != "—") {
                                    Text(
                                        text = "${item.year} • ${if (item.isSeries) "TV Series" else "Movie"}",
                                        color = Color.White.copy(alpha = 0.78f),
                                        fontSize = 12.sp
                                    )
                                }
                                Spacer(Modifier.height(10.dp))
                                Button(
                                    onClick = { onAddResult(item, inVault) },
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (inVault) c.success else c.primary,
                                        contentColor = if (inVault) Color.White else c.onPrimary
                                    ),
                                    modifier = Modifier.height(35.dp)
                                ) {
                                    Icon(
                                        if (inVault) Icons.Rounded.Check else Icons.Rounded.Add,
                                        null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        if (inVault) "In Watchlist" else "Add to Watchlist",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    // Indicator Dots
                    if (bannerItems.size > 1) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            repeat(bannerItems.size) { idx ->
                                val active = pagerState.currentPage == idx
                                Box(
                                    modifier = Modifier
                                        .padding(horizontal = 3.dp)
                                        .height(6.dp)
                                        .width(if (active) 20.dp else 6.dp)
                                        .animateContentSize()
                                        .clip(RoundedCornerShape(99.dp))
                                        .background(if (active) c.primary else c.textMuted.copy(alpha = 0.45f))
                                )
                            }
                        }
                    }
                }
            }
        }

        // Latest Hindi Movies Horizontal Shelf
        if (state.hindiMovies.isNotEmpty()) {
            item(span = { GridItemSpan(2) }) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("Latest Hindi Movies", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text("NEW", color = c.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(state.hindiMovies, key = { "hi-${it.tmdbId}" }) { item ->
                            val inVault = "m-${item.tmdbId}" in vaultTmdbKeys
                            PosterTile(
                                title = item.title,
                                subtitle = item.year.takeIf { it != "—" } ?: "Hindi",
                                posterUrl = item.poster,
                                rating = item.rating,
                                badge = "HI",
                                inVault = inVault,
                                onClick = { onAddResult(item, true) },
                                onQuickAdd = { onAddResult(item, false) },
                                modifier = Modifier.width(126.dp)
                            )
                        }
                    }
                }
            }
        }

        // Continue Watching (only visible when user has watching items)
        if (continueWatching.isNotEmpty()) {
            item(span = { GridItemSpan(2) }) {
                Column {
                    Text("Continue Watching", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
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
                                modifier = Modifier.width(120.dp)
                            )
                        }
                    }
                }
            }
        }

        // Feed Toggle: Trending | Upcoming
        item(span = { GridItemSpan(2) }) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilterChipPill("Trending", feedTab == 0, { feedTab = 0 })
                FilterChipPill("Upcoming", feedTab == 1, { feedTab = 1 })
                Spacer(Modifier.weight(1f))
                if (state.isLoadingHome) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = c.primary)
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
                    onClick = { onAddResult(item, true) },
                    onQuickAdd = { onAddResult(item, false) }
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
                    onClick = { onAddResult(asResult, true) },
                    onQuickAdd = { onAddResult(asResult, false) }
                )
            }
        }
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
                    .clip(CircleShape)
                    .background(c.primary.copy(alpha = 0.16f))
                    .clickable(onClick = onNextEp),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Next episode", tint = c.primary, modifier = Modifier.size(18.dp))
            }
        }
    }
}
