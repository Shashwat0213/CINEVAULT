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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.cinevault.app.data.MovieItem
import com.cinevault.app.data.SearchResultItem
import com.cinevault.app.ui.components.FilterChipPill
import com.cinevault.app.ui.components.PosterTile
import com.cinevault.app.ui.theme.LocalCvColors
import com.cinevault.app.viewmodel.AppUiState
import com.cinevault.app.viewmodel.WatchlistFilter
import com.cinevault.app.viewmodel.WatchlistSort

@Composable
fun SearchScreen(
    state: AppUiState,
    onQueryChange: (String) -> Unit,
    onFilterChange: (String) -> Unit,
    onOpenPreview: (SearchResultItem) -> Unit,
    onQuickAdd: (SearchResultItem) -> Unit,
    onOpenManualAdd: () -> Unit
) {
    val c = LocalCvColors.current
    val vaultTmdbKeys = remember(state.vault) {
        state.vault.mapNotNull { m -> m.tmdbId?.let { "${if (m.isSeries) "tv" else "m"}-$it" } }.toSet()
    }
    val rawList = if (state.searchQuery.trim().length >= 2) state.searchResults else state.trendingMovies
    val filtered = remember(rawList, state.searchFilter) {
        when (state.searchFilter) {
            "movie" -> rawList.filter { !it.isSeries }
            "tv" -> rawList.filter { it.isSeries }
            else -> rawList
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Search",
                color = c.text,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onOpenManualAdd) {
                Icon(Icons.Rounded.Add, null, tint = c.primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add Manually", color = c.primary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(10.dp))

        // Clean pill search bar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(c.surface)
                .border(1.dp, c.border, RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp)
        ) {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (state.searchQuery.isEmpty()) {
                    Text("Search movies, series, anime…", color = c.textMuted, fontSize = 14.sp)
                }
                BasicTextField(
                    value = state.searchQuery,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(color = c.text, fontSize = 14.sp),
                    cursorBrush = SolidColor(c.primary),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (state.isSearching) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = c.primary)
            } else if (state.searchQuery.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Rounded.Close, "Clear", tint = c.textSecondary, modifier = Modifier.size(18.dp))
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChipPill("All", state.searchFilter == "all", { onFilterChange("all") })
            FilterChipPill("Movies", state.searchFilter == "movie", { onFilterChange("movie") })
            FilterChipPill("TV Series", state.searchFilter == "tv", { onFilterChange("tv") })
        }
        Spacer(Modifier.height(12.dp))

        if (state.searchError != null) {
            Box(modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp), contentAlignment = Alignment.Center) {
                Text(state.searchError, color = c.textSecondary, fontSize = 13.sp)
            }
        } else if (filtered.isEmpty() && !state.isSearching) {
            Box(modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                Text(
                    if (state.searchQuery.trim().length >= 2) "No results found" else "Start typing to search TMDB",
                    color = c.textSecondary,
                    fontSize = 14.sp
                )
            }
        } else {
            Text(
                text = if (state.searchQuery.trim().length >= 2) "Results" else "Popular right now",
                color = c.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 10.dp)
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(filtered, key = { "${it.source}-${it.sourceId}-${it.type}" }) { item ->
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
            }
        }
    }
}

@Composable
fun WatchlistScreen(
    state: AppUiState,
    onFilterChange: (WatchlistFilter) -> Unit,
    onSortChange: (WatchlistSort) -> Unit,
    onToggleViewMode: () -> Unit,
    onOpenDetail: (String) -> Unit,
    onGoSearch: () -> Unit
) {
    val c = LocalCvColors.current
    var sortMenuExpanded by remember { mutableStateOf(false) }
    val isGrid = state.settings.viewMode != "LIST"

    val items = remember(state.vault, state.watchlistFilter, state.watchlistSort) {
        val base = when (state.watchlistFilter) {
            WatchlistFilter.ALL -> state.vault
            WatchlistFilter.WANT -> state.vault.filter { it.status == "want" }
            WatchlistFilter.WATCHING -> state.vault.filter { it.status == "watching" }
            WatchlistFilter.WATCHED -> state.vault.filter { it.status == "watched" }
            WatchlistFilter.FAVORITES -> state.vault.filter { it.favorite }
        }
        when (state.watchlistSort) {
            WatchlistSort.RECENT -> base.sortedByDescending { it.addedAt }
            WatchlistSort.RATING -> base.sortedByDescending { if (it.userRating > 0) it.userRating else it.tmdbRating / 2.0 }
            WatchlistSort.YEAR -> base.sortedByDescending { it.year.toIntOrNull() ?: 0 }
            WatchlistSort.TITLE -> base.sortedBy { it.title.lowercase() }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Watchlist", color = c.text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text("${state.vault.size} saved titles", color = c.textSecondary, fontSize = 12.sp)
            }
            Box {
                IconButton(onClick = { sortMenuExpanded = true }) {
                    Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "Sort", tint = c.text)
                }
                DropdownMenu(expanded = sortMenuExpanded, onDismissRequest = { sortMenuExpanded = false }) {
                    val options = listOf(
                        WatchlistSort.RECENT to "Recently Added",
                        WatchlistSort.RATING to "Highest Rated",
                        WatchlistSort.YEAR to "Newest Year",
                        WatchlistSort.TITLE to "Title (A–Z)"
                    )
                    options.forEach { (sort, label) ->
                        DropdownMenuItem(
                            text = { Text(label, fontWeight = if (state.watchlistSort == sort) FontWeight.Bold else FontWeight.Normal) },
                            onClick = {
                                onSortChange(sort)
                                sortMenuExpanded = false
                            }
                        )
                    }
                }
            }
            IconButton(onClick = onToggleViewMode) {
                Icon(
                    if (isGrid) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                    contentDescription = "Toggle layout",
                    tint = c.text
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { FilterChipPill("All", state.watchlistFilter == WatchlistFilter.ALL, { onFilterChange(WatchlistFilter.ALL) }) }
            item { FilterChipPill("Want", state.watchlistFilter == WatchlistFilter.WANT, { onFilterChange(WatchlistFilter.WANT) }) }
            item { FilterChipPill("Watching", state.watchlistFilter == WatchlistFilter.WATCHING, { onFilterChange(WatchlistFilter.WATCHING) }) }
            item { FilterChipPill("Watched", state.watchlistFilter == WatchlistFilter.WATCHED, { onFilterChange(WatchlistFilter.WATCHED) }) }
            item { FilterChipPill("Favorites", state.watchlistFilter == WatchlistFilter.FAVORITES, { onFilterChange(WatchlistFilter.FAVORITES) }) }
        }
        Spacer(Modifier.height(14.dp))

        if (items.isEmpty()) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                Icon(Icons.Rounded.Movie, null, tint = c.textMuted, modifier = Modifier.size(48.dp))
                Spacer(Modifier.height(12.dp))
                Text(
                    if (state.vault.isEmpty()) "Your watchlist is empty" else "Nothing in this filter",
                    color = c.text,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Search movies or series to start tracking",
                    color = c.textSecondary,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = onGoSearch,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary)
                ) {
                    Icon(Icons.Rounded.Search, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Browse Movies", fontWeight = FontWeight.Bold)
                }
            }
        } else if (isGrid) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(items, key = { it.id }) { movie ->
                    val statusLabel = when (movie.status) {
                        "watching" -> "Watching"
                        "watched" -> "Watched"
                        "dropped" -> "Dropped"
                        else -> "Want"
                    }
                    PosterTile(
                        title = movie.title,
                        subtitle = listOfNotNull(movie.year.takeIf { it.isNotBlank() }, statusLabel).joinToString(" • "),
                        posterUrl = movie.poster,
                        rating = if (movie.userRating > 0) movie.userRating else movie.tmdbRating,
                        badge = if (movie.isSeries) "TV" else null,
                        progress = if (movie.isSeries && movie.effectiveTotalEpisodes > 0) movie.episodeProgressPercent / 100f else null,
                        onClick = { onOpenDetail(movie.id) }
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(items, key = { it.id }) { movie ->
                    WatchlistRowItem(movie = movie, onClick = { onOpenDetail(movie.id) })
                }
            }
        }
    }
}

@Composable
private fun WatchlistRowItem(movie: MovieItem, onClick: () -> Unit) {
    val c = LocalCvColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(c.surface)
            .border(1.dp, c.border, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(10.dp)
    ) {
        Box(
            modifier = Modifier
                .width(56.dp)
                .height(82.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(c.surfaceElevated)
        ) {
            if (movie.poster.isNotBlank()) {
                AsyncImage(model = movie.poster, contentDescription = movie.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    movie.title,
                    color = c.text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (movie.favorite) {
                    Icon(Icons.Rounded.Favorite, null, tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                }
            }
            Spacer(Modifier.height(3.dp))
            Text(
                listOfNotNull(
                    movie.year.takeIf { it.isNotBlank() },
                    if (movie.isSeries) "TV Series" else "Movie",
                    movie.status.replaceFirstChar { it.uppercase() }
                ).joinToString(" • "),
                color = c.textSecondary,
                fontSize = 12.sp
            )
            if (movie.isSeries && movie.effectiveTotalEpisodes > 0) {
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { movie.episodeProgressPercent / 100f },
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(99.dp)),
                    color = c.primary,
                    trackColor = c.surfaceElevated
                )
            }
            val score = if (movie.userRating > 0) "My ★ ${"%.1f".format(movie.userRating)}" else if (movie.tmdbRating > 0) "TMDB ★ ${"%.1f".format(movie.tmdbRating)}" else ""
            if (score.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Star, null, tint = c.primary, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(score, color = c.primary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
