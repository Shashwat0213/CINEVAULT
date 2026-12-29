package com.cinevault.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinevault.app.data.MovieItem
import com.cinevault.app.data.SortOption
import com.cinevault.app.data.VaultViewMode
import com.cinevault.app.ui.components.EmptyStateCard
import com.cinevault.app.ui.components.MoviePosterCard
import com.cinevault.app.ui.components.PosterArtwork
import com.cinevault.app.ui.theme.CvStrings
import com.cinevault.app.ui.theme.LocalCinePalette
import com.cinevault.app.viewmodel.VaultUiState

@Composable
fun VaultScreen(
    state: VaultUiState,
    strings: CvStrings,
    onOpenMovie: (String) -> Unit,
    onToggleFav: (String) -> Unit,
    onSetFilter: (String) -> Unit,
    onSetGenre: (String) -> Unit,
    onSetQuery: (String) -> Unit,
    onSetSort: (SortOption) -> Unit,
    onSetViewMode: (VaultViewMode) -> Unit,
    onClearCollection: () -> Unit,
    onClearAllFilters: () -> Unit,
    onOpenManualAdd: () -> Unit
) {
    val p = LocalCinePalette.current
    val items = state.filteredVault
    val watchedCount = state.vault.count { it.status == "watched" }
    val totalCount = state.vault.size
    val progressPct = if (totalCount == 0) 0 else (watchedCount * 100) / totalCount
    var showSortMenu by remember { mutableStateOf(false) }

    val filterOptions = listOf(
        "all" to "All",
        "movie" to "Movies",
        "series" to "Series",
        "want" to "Want",
        "watching" to "Watching",
        "watched" to "Watched",
        "dropped" to "Dropped",
        "favorites" to "Favorites"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(strings.vault, color = p.text, fontSize = 24.sp, fontWeight = FontWeight.Black)
                Text("${items.size} of $totalCount shown", color = p.textMute, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box {
                    IconButton(onClick = { showSortMenu = true }) {
                        Icon(Icons.Rounded.Sort, contentDescription = "Sort", tint = p.primary)
                    }
                    DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                        SortOption.entries.forEach { opt ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        (if (state.sortOption == opt) "✓ " else "") + opt.label,
                                        fontWeight = if (state.sortOption == opt) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    onSetSort(opt)
                                    showSortMenu = false
                                }
                            )
                        }
                    }
                }
                IconButton(onClick = {
                    val next = when (state.viewMode) {
                        VaultViewMode.GRID -> VaultViewMode.LIST
                        VaultViewMode.LIST -> VaultViewMode.WALL
                        VaultViewMode.WALL -> VaultViewMode.GRID
                    }
                    onSetViewMode(next)
                }) {
                    Icon(
                        imageVector = when (state.viewMode) {
                            VaultViewMode.GRID -> Icons.Rounded.GridView
                            VaultViewMode.LIST -> Icons.Rounded.ViewAgenda
                            VaultViewMode.WALL -> Icons.Rounded.ViewComfy
                        },
                        contentDescription = "Toggle View",
                        tint = p.textDim
                    )
                }
                IconButton(onClick = onOpenManualAdd) {
                    Icon(Icons.Rounded.AddCircle, contentDescription = strings.addManually, tint = p.primary)
                }
            }
        }

        // Progress Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(p.surface)
                .border(1.dp, p.border, RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("🎯 ${strings.watchProgress}", color = p.textDim, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text("$watchedCount / $totalCount ($progressPct%)", color = p.primary, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
            }
            LinearProgressIndicator(
                progress = { progressPct / 100f },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)),
                color = p.primary,
                trackColor = p.surfaceHigh
            )
        }

        Spacer(Modifier.height(10.dp))

        // Filter inside vault
        OutlinedTextField(
            value = state.vaultQuery,
            onValueChange = onSetQuery,
            placeholder = { Text("Filter your vault…", color = p.textMute, fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Rounded.FilterList, contentDescription = null, tint = p.textMute, modifier = Modifier.size(18.dp)) },
            trailingIcon = {
                if (state.vaultQuery.isNotEmpty()) {
                    IconButton(onClick = { onSetQuery("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = p.textDim, modifier = Modifier.size(18.dp))
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = p.surface,
                unfocusedContainerColor = p.surface,
                focusedBorderColor = p.primary,
                unfocusedBorderColor = p.border
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(filterOptions) { (key, label) ->
                FilterChip(
                    selected = state.vaultFilter == key,
                    onClick = { onSetFilter(key) },
                    label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                )
            }
        }

        // Genre pills when available
        if (state.allGenres.size >= 2) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 2.dp)) {
                item {
                    FilterChip(
                        selected = state.vaultGenreFilter.isEmpty(),
                        onClick = { onSetGenre("") },
                        label = { Text("All Genres", fontSize = 10.sp) }
                    )
                }
                items(state.allGenres.take(12)) { (genre, count) ->
                    FilterChip(
                        selected = state.vaultGenreFilter.equals(genre, ignoreCase = true),
                        onClick = { onSetGenre(if (state.vaultGenreFilter == genre) "" else genre) },
                        label = { Text("$genre ($count)", fontSize = 10.sp) }
                    )
                }
            }
        }

        // Active Collection Banner
        state.collectionFilter?.let { cf ->
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(p.primary.copy(alpha = 0.14f))
                    .border(1.dp, p.primary.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("📚 ${cf.name}", color = p.primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(
                    "✕ Clear",
                    color = p.text,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { onClearCollection() }
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        if (items.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                EmptyStateCard(
                    emoji = "🎬",
                    title = if (state.vault.isEmpty()) strings.emptyVaultTitle else "No matches found",
                    description = if (state.vault.isEmpty()) strings.emptyVaultDesc else "Try changing or resetting your active filters.",
                    actionLabel = if (state.vault.isEmpty()) strings.addManually else strings.clearFilters,
                    onAction = if (state.vault.isEmpty()) onOpenManualAdd else onClearAllFilters
                )
            }
        } else {
            when (state.viewMode) {
                VaultViewMode.GRID -> {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 104.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(items, key = { it.id }) { movie ->
                            MoviePosterCard(
                                movie = movie,
                                onClick = { onOpenMovie(movie.id) },
                                onToggleFav = { onToggleFav(movie.id) }
                            )
                        }
                    }
                }
                VaultViewMode.WALL -> {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 104.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(items, key = { it.id }) { movie ->
                            MoviePosterCard(
                                movie = movie,
                                compactWall = true,
                                onClick = { onOpenMovie(movie.id) },
                                onToggleFav = { onToggleFav(movie.id) }
                            )
                        }
                    }
                }
                VaultViewMode.LIST -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 104.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(items, key = { it.id }) { movie ->
                            VaultListRow(movie = movie, onClick = { onOpenMovie(movie.id) }, onToggleFav = { onToggleFav(movie.id) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VaultListRow(movie: MovieItem, onClick: () -> Unit, onToggleFav: () -> Unit) {
    val p = LocalCinePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(p.surface)
            .border(1.dp, p.border, RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PosterArtwork(
            posterUrl = movie.poster,
            title = movie.title,
            modifier = Modifier.width(52.dp).height(76.dp).clip(RoundedCornerShape(10.dp))
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(movie.title, color = p.text, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${movie.statusEnum.emoji} ${movie.statusEnum.labelEn} • ${movie.year}" +
                    if (movie.tmdbRating > 0) " • ★ ${"%.1f".format(movie.tmdbRating)}" else "",
                color = p.textDim,
                fontSize = 11.sp
            )
            if (movie.isSeries && movie.effectiveTotalEpisodes > 0) {
                LinearProgressIndicator(
                    progress = { movie.episodeProgressPercent / 100f },
                    modifier = Modifier.fillMaxWidth(0.75f).height(4.dp).clip(RoundedCornerShape(99.dp)),
                    color = p.primary,
                    trackColor = p.surfaceHigh
                )
            }
        }
        IconButton(onClick = onToggleFav) {
            Icon(
                imageVector = if (movie.favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = "Favorite",
                tint = if (movie.favorite) Color(0xFFFF4D6D) else p.textMute
            )
        }
    }
}
