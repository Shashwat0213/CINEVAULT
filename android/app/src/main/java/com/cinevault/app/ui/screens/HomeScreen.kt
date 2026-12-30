package com.cinevault.app.ui.screens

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Check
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

@Composable
fun HomeScreen(
    state: AppUiState,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAuth: () -> Unit,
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
    val featured = state.trendingMovies.firstOrNull()

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Minimal Header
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
                IconButton(onClick = onPickRandom) {
                    Icon(Icons.Rounded.Casino, contentDescription = "Random pick", tint = c.textSecondary)
                }
                IconButton(onClick = onOpenSearch) {
                    Icon(Icons.Rounded.Search, contentDescription = "Search", tint = c.text)
                }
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

        // Clean Featured Hero Card
        if (featured != null) {
            item(span = { GridItemSpan(2) }) {
                val key = "${if (featured.isSeries) "tv" else "m"}-${featured.tmdbId}"
                val inVault = key in vaultTmdbKeys
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(c.surfaceElevated)
                        .clickable { onAddResult(featured, true) }
                ) {
                    AsyncImage(
                        model = featured.backdrop.ifBlank { featured.poster },
                        contentDescription = featured.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(alpha = 0.08f), Color.Black.copy(alpha = 0.88f))
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(18.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "FEATURED",
                                color = Color(0xFFF5B700),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.2.sp
                            )
                            if (featured.rating > 0) {
                                Spacer(Modifier.width(8.dp))
                                Icon(Icons.Rounded.Star, null, tint = Color(0xFFF5B700), modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(2.dp))
                                Text("%.1f".format(featured.rating), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = featured.title,
                            color = Color.White,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { onAddResult(featured, inVault) },
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (inVault) Color(0xFF22C55E) else Color(0xFFF5B700),
                                contentColor = Color(0xFF0B0B0F)
                            ),
                            modifier = Modifier.height(36.dp)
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
        }

        // Continue Watching (only visible when user has watching items)
        if (continueWatching.isNotEmpty()) {
            item(span = { GridItemSpan(2) }) {
                Column {
                    Text(
                        text = "Continue Watching",
                        color = c.text,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(continueWatching, key = { it.id }) { movie ->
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

        // Simple Feed Toggle: Trending | Upcoming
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

        if (state.homeError != null && state.trendingMovies.isEmpty()) {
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
            val list = state.trendingMovies.drop(if (featured != null) 1 else 0)
            items(list, key = { "${it.source}-${it.sourceId}-${it.type}" }) { item ->
                val key = "${if (item.isSeries) "tv" else "m"}-${item.tmdbId}"
                val inVault = key in vaultTmdbKeys
                PosterTile(
                    title = item.title,
                    subtitle = listOfNotNull(
                        item.year.takeIf { it.isNotBlank() },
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
