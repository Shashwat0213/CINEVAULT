package com.cinevault.app.ui.screens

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
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinevault.app.data.MovieCollection
import com.cinevault.app.data.MovieItem
import com.cinevault.app.data.SmartCollection
import com.cinevault.app.ui.components.EmptyStateCard
import com.cinevault.app.ui.components.PosterArtwork
import com.cinevault.app.ui.components.SectionHeader
import com.cinevault.app.ui.theme.CvStrings
import com.cinevault.app.ui.theme.LocalCinePalette
import com.cinevault.app.viewmodel.VaultUiState

@Composable
fun ListsScreen(
    state: VaultUiState,
    strings: CvStrings,
    onCreateCollection: (String) -> Unit,
    onDeleteCollection: (String) -> Unit,
    onOpenCollectionInVault: (name: String, ids: List<String>) -> Unit,
    onOpenMovie: (String) -> Unit
) {
    val p = LocalCinePalette.current
    var showCreateDialog by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<MovieCollection?>(null) }
    val movieById = remember(state.vault) { state.vault.associateBy { it.id } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        strings.lists,
                        color = p.text,
                        fontWeight = FontWeight.Black,
                        fontSize = 26.sp
                    )
                    Text(
                        "${state.collections.size} custom • ${state.smartCollections.size} smart",
                        color = p.textDim,
                        fontSize = 12.sp
                    )
                }
                Button(
                    onClick = { showCreateDialog = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = p.primary,
                        contentColor = Color(0xFF0A0614)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New List", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                }
            }
        }

        // Custom Collections
        item {
            SectionHeader(
                title = strings.customCollections,
                subtitle = "Curate watchlists for any mood, weekend, or franchise"
            )
        }

        if (state.collections.isEmpty()) {
            item {
                EmptyStateCard(
                    emoji = "📚",
                    title = "No custom collections yet",
                    description = "Create a list like \"Weekend Binge\" or \"Sci-Fi Classics\" and organize your vault.",
                    actionLabel = "+ Create Collection",
                    onAction = { showCreateDialog = true }
                )
            }
        } else {
            items(state.collections, key = { it.id }) { col ->
                val resolved = col.movies.mapNotNull { movieById[it] }
                CustomCollectionCard(
                    collection = col,
                    movies = resolved,
                    onView = { onOpenCollectionInVault(col.name, col.movies) },
                    onDelete = { deleteTarget = col },
                    onOpenMovie = onOpenMovie
                )
            }
        }

        // Smart Playlists
        item {
            Spacer(Modifier.height(4.dp))
            SectionHeader(
                title = strings.smartCollections,
                subtitle = "Auto-generated playlists based on your ratings, genres, and runtime"
            )
        }

        if (state.smartCollections.isEmpty()) {
            item {
                EmptyStateCard(
                    emoji = "✨",
                    title = "No smart playlists yet",
                    description = "Add movies, rate titles, or mark favorites to unlock automatic smart collections."
                )
            }
        } else {
            items(state.smartCollections.chunked(2)) { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    pair.forEach { smart ->
                        SmartCollectionCard(
                            smart = smart,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                onOpenCollectionInVault(
                                    "${smart.emoji} ${smart.name}",
                                    smart.movies.map { it.id }
                                )
                            }
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        item { Spacer(Modifier.height(112.dp)) }
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = p.surface,
            title = {
                Text("New Collection", color = p.primary, fontWeight = FontWeight.Black)
            },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Collection Name") },
                    placeholder = { Text("e.g. Weekend Classics") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.trim().isNotEmpty()) {
                            onCreateCollection(name.trim())
                            showCreateDialog = false
                        }
                    },
                    enabled = name.trim().isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = p.primary,
                        contentColor = Color(0xFF0A0614)
                    )
                ) {
                    Text("Create", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("Cancel", color = p.textDim)
                }
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = p.surface,
            title = { Text("Delete Collection?", color = p.text, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Remove \"${target.name}\"? Your movies will stay safely inside your vault.",
                    color = p.textDim
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteCollection(target.id)
                        deleteTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = p.danger, contentColor = Color.White)
                ) {
                    Text("Delete", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("Cancel", color = p.textDim)
                }
            }
        )
    }
}

@Composable
private fun CustomCollectionCard(
    collection: MovieCollection,
    movies: List<MovieItem>,
    onView: () -> Unit,
    onDelete: () -> Unit,
    onOpenMovie: (String) -> Unit
) {
    val p = LocalCinePalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(p.surface)
            .border(1.dp, p.border, RoundedCornerShape(18.dp))
            .clickable { onView() }
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(p.primary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.VideoLibrary,
                        contentDescription = null,
                        tint = p.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column {
                    Text(
                        collection.name,
                        color = p.text,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${movies.size} title${if (movies.size == 1) "" else "s"}",
                        color = p.textDim,
                        fontSize = 11.sp
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = onView,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text("View", color = p.primary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Spacer(Modifier.width(2.dp))
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowForwardIos,
                        contentDescription = null,
                        tint = p.primary,
                        modifier = Modifier.size(11.dp)
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete collection",
                        tint = p.textMute,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        if (movies.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(movies.take(10), key = { it.id }) { m ->
                    PosterArtwork(
                        posterUrl = m.poster,
                        title = m.title,
                        modifier = Modifier
                            .width(56.dp)
                            .height(84.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, p.border, RoundedCornerShape(8.dp))
                            .clickable { onOpenMovie(m.id) }
                    )
                }
            }
        } else {
            Text(
                "Open any movie or series detail page and tap \"List\" to add titles here.",
                color = p.textMute,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun SmartCollectionCard(
    smart: SmartCollection,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val p = LocalCinePalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.linearGradient(
                    listOf(p.surfaceHigh, p.surface)
                )
            )
            .border(1.dp, p.border, RoundedCornerShape(18.dp))
            .clickable { onClick() }
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(smart.emoji, fontSize = 24.sp)
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(p.primary.copy(alpha = 0.16f))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    "${smart.movies.size}",
                    color = p.primary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                smart.name,
                color = p.text,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val preview = smart.movies.take(2).joinToString(", ") { it.title }
            Text(
                preview.ifBlank { "Tap to view" },
                color = p.textMute,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy((-10).dp)) {
            smart.movies.take(4).forEach { m ->
                PosterArtwork(
                    posterUrl = m.poster,
                    title = m.title,
                    modifier = Modifier
                        .size(width = 34.dp, height = 50.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .border(1.5.dp, p.surface, RoundedCornerShape(6.dp))
                )
            }
        }
    }
}
