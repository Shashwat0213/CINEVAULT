package com.cinevault.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinevault.app.data.SearchResultItem
import com.cinevault.app.ui.components.EmptyStateCard
import com.cinevault.app.ui.components.PosterArtwork
import com.cinevault.app.ui.components.TmdbStatusPill
import com.cinevault.app.ui.theme.CvStrings
import com.cinevault.app.ui.theme.LocalCinePalette
import com.cinevault.app.viewmodel.VaultUiState

private val POPULAR_SEARCHES = listOf("Inception", "Loki", "RRR", "Oppenheimer", "Interstellar", "Money Heist", "Stranger Things", "Dune")

@Composable
fun SearchScreen(
    state: VaultUiState,
    strings: CvStrings,
    onQueryChange: (String) -> Unit,
    onTypeFilterChange: (String) -> Unit,
    onAddOrOpen: (SearchResultItem) -> Unit,
    onRetryTmdb: () -> Unit,
    onOpenManualAdd: () -> Unit
) {
    val p = LocalCinePalette.current
    val existingIds = state.vault.map { it.sourceId }.toSet()
    val filteredResults = when (state.searchTypeFilter) {
        "movie" -> state.searchResults.filter { !it.isSeries }
        "series" -> state.searchResults.filter { it.isSeries }
        else -> state.searchResults
    }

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
            Text(strings.search, color = p.text, fontSize = 24.sp, fontWeight = FontWeight.Black)
            TmdbStatusPill(state.tmdbStatus, onClick = onRetryTmdb)
        }
        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = onQueryChange,
            placeholder = { Text(strings.searchPlaceholder, color = p.textMute) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = p.primary) },
            trailingIcon = {
                if (state.isSearching) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = p.primary)
                } else if (state.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = p.textDim)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = p.surface,
                unfocusedContainerColor = p.surface,
                focusedBorderColor = p.primary,
                unfocusedBorderColor = p.border
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("all" to "All", "movie" to "🎬 Movies", "series" to "📺 Series").forEach { (key, label) ->
                FilterChip(
                    selected = state.searchTypeFilter == key,
                    onClick = { onTypeFilterChange(key) },
                    label = { Text(label, fontSize = 12.sp) }
                )
            }
        }
        Spacer(Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(top = 4.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (state.searchQuery.trim().length < 2) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 8.dp)) {
                        Text("Popular Searches", color = p.textDim, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(POPULAR_SEARCHES) { q ->
                                AssistChip(
                                    onClick = { onQueryChange(q) },
                                    label = { Text(q, fontWeight = FontWeight.SemiBold) }
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        EmptyStateCard(
                            emoji = "🍿",
                            title = "Search TMDB live",
                            description = "Find any movie or TV series with full cast, seasons, ratings, trailer, and watch links.",
                            actionLabel = strings.addManually,
                            onAction = onOpenManualAdd
                        )
                    }
                }
            } else if (!state.isSearching && state.searchAttempted && filteredResults.isEmpty()) {
                item {
                    EmptyStateCard(
                        emoji = "🔍",
                        title = "No matches found",
                        description = "Try a different title or add \"${state.searchQuery.trim()}\" manually.",
                        actionLabel = strings.addManually,
                        onAction = onOpenManualAdd
                    )
                }
            } else {
                items(filteredResults, key = { it.sourceId }) { item ->
                    val inVault = item.sourceId in existingIds
                    SearchResultCard(item = item, inVault = inVault, onAction = { onAddOrOpen(item) })
                }
            }
        }
    }
}

@Composable
private fun SearchResultCard(
    item: SearchResultItem,
    inVault: Boolean,
    onAction: () -> Unit
) {
    val p = LocalCinePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(p.surface)
            .border(1.dp, p.border, RoundedCornerShape(16.dp))
            .clickable { onAction() }
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PosterArtwork(
            posterUrl = item.poster,
            title = item.title,
            modifier = Modifier
                .width(66.dp)
                .height(98.dp)
                .clip(RoundedCornerShape(12.dp))
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background((if (item.isSeries) p.accent else p.primary).copy(alpha = 0.16f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        if (item.isSeries) "SERIES" else "MOVIE",
                        color = if (item.isSeries) p.accent else p.primary,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black
                    )
                }
                if (item.source == "itunes") {
                    Text("iTunes", color = p.warning, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
            Text(item.title, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(item.year, color = p.textDim, fontSize = 12.sp)
                if (item.rating > 0.0) {
                    Text("★ ${"%.1f".format(item.rating)}", color = p.primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (item.overview.isNotBlank()) {
                Text(item.overview, color = p.textMute, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Button(
            onClick = onAction,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (inVault) p.success.copy(alpha = 0.2f) else p.primary,
                contentColor = if (inVault) p.success else Color(0xFF0A0614)
            ),
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(if (inVault) "✓ Open" else "+ Add", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}
