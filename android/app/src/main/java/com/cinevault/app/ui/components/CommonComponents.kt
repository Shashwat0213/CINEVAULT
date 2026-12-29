package com.cinevault.app.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.cinevault.app.data.AppUpdateInfo
import com.cinevault.app.data.MovieItem
import com.cinevault.app.data.TmdbStatus
import com.cinevault.app.ui.theme.LocalCinePalette

fun safeOpenUrl(context: Context, rawUrl: String) {
    val trimmed = rawUrl.trim()
    val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return
    val scheme = uri.scheme?.lowercase()
    if (scheme != "https" && scheme != "http") return
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

fun sharePlainText(context: Context, title: String, text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    runCatching {
        context.startActivity(Intent.createChooser(send, "Share $title"))
    }
}

fun genreTint(genre: String): Color {
    val g = genre.lowercase()
    return when {
        "action" in g -> Color(0xFFEF4444)
        "sci-fi" in g || "science fiction" in g -> Color(0xFF06B6D4)
        "horror" in g -> Color(0xFF9333EA)
        "comedy" in g -> Color(0xFFF59E0B)
        "romance" in g -> Color(0xFFEC4899)
        "drama" in g -> Color(0xFF3B82F6)
        "thriller" in g || "mystery" in g -> Color(0xFF8B5CF6)
        "animation" in g -> Color(0xFF22C55E)
        "fantasy" in g -> Color(0xFFA855F7)
        else -> Color(0xFFFFB800)
    }
}

@Composable
fun Modifier.bounceClick(
    enabled: Boolean = true,
    @Suppress("UNUSED_PARAMETER") scaleDown: Float = 0.96f,
    onClick: () -> Unit
): Modifier = this.clickable(enabled = enabled, onClick = onClick)

@Composable
fun TmdbStatusPill(status: TmdbStatus, onClick: (() -> Unit)? = null) {
    val p = LocalCinePalette.current
    val (label, color) = when (status) {
        TmdbStatus.ONLINE -> "TMDB Live" to p.success
        TmdbStatus.WAKING -> "Waking…" to p.primary
        TmdbStatus.OFFLINE -> "Fallback" to p.warning
        TmdbStatus.UNKNOWN -> "Syncing…" to p.textDim
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.42f), RoundedCornerShape(99.dp))
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(label, color = color, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
fun PosterArtwork(
    posterUrl: String,
    title: String,
    modifier: Modifier = Modifier
) {
    val p = LocalCinePalette.current
    Box(
        modifier = modifier.background(
            Brush.verticalGradient(listOf(p.surfaceHigh, p.bgElevated))
        ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title.ifBlank { "Movie" },
            color = p.primary.copy(alpha = 0.85f),
            fontWeight = FontWeight.Black,
            fontSize = 13.sp,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(12.dp)
        )
        if (posterUrl.isNotBlank()) {
            AsyncImage(
                model = posterUrl,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
fun MoviePosterCard(
    movie: MovieItem,
    onClick: () -> Unit,
    onToggleFav: () -> Unit,
    compactWall: Boolean = false,
    modifier: Modifier = Modifier
) {
    val p = LocalCinePalette.current
    val accent = genreTint(movie.genre)
    Column(
        modifier = modifier
            .bounceClick { onClick() }
            .clip(RoundedCornerShape(p.cardRadius))
            .background(p.surface)
            .border(1.dp, if (p.theme.isSpecial) p.border else accent.copy(alpha = 0.28f), RoundedCornerShape(p.cardRadius))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
        ) {
            PosterArtwork(
                posterUrl = movie.poster,
                title = movie.title,
                modifier = Modifier.fillMaxSize()
            )
            // Top badges
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent))
                    )
                    .padding(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!compactWall) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black.copy(alpha = 0.7f))
                                .padding(horizontal = 6.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = movie.statusEnum.emoji,
                                fontSize = 11.sp
                            )
                        }
                    } else {
                        Spacer(Modifier.size(1.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.65f))
                            .clickable { onToggleFav() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (movie.favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (movie.favorite) Color(0xFFFF4D6D) else Color.White,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
            // Bottom overlay for series badge
            if (movie.isSeries && !compactWall) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(p.accent.copy(alpha = 0.9f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        "TV",
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.6.sp
                    )
                }
            }
        }
        if (!compactWall) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = movie.title,
                    color = p.text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 16.sp
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(movie.year, color = p.textDim, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    if (movie.tmdbRating > 0.0) {
                        Text(
                            "★ ${"%.1f".format(movie.tmdbRating)}",
                            color = p.primary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (movie.userRating > 0.0) {
                        Text(
                            "• ${if (movie.userRating % 1.0 == 0.0) movie.userRating.toInt() else movie.userRating}/5",
                            color = p.accent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                if (movie.isSeries && movie.effectiveTotalEpisodes > 0) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        LinearProgressIndicator(
                            progress = { movie.episodeProgressPercent / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(99.dp)),
                            color = if (movie.episodeProgressPercent == 100) p.success else p.primary,
                            trackColor = p.surfaceHigh
                        )
                        Text(
                            "${movie.watchedEpisodesCount}/${movie.effectiveTotalEpisodes} ep • ${movie.episodeProgressPercent}%",
                            color = p.textMute,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val p = LocalCinePalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(title, color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, color = p.textMute, fontSize = 11.sp)
            }
        }
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) {
                Text(actionLabel, color = p.primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun StarRatingPicker(
    rating: Double,
    onSelect: (Int) -> Unit,
    starSize: Dp = 32.dp
) {
    val p = LocalCinePalette.current
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        (1..5).forEach { value ->
            val filled = value <= rating.toInt()
            Icon(
                imageVector = if (filled) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                contentDescription = "$value stars",
                tint = if (filled) Color(0xFFFFC933) else p.textMute,
                modifier = Modifier
                    .size(starSize)
                    .clip(CircleShape)
                    .clickable { onSelect(value) }
                    .padding(2.dp)
            )
        }
    }
}

@Composable
fun EmptyStateCard(
    emoji: String,
    title: String,
    description: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val p = LocalCinePalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(p.surface)
            .border(1.dp, p.border, RoundedCornerShape(20.dp))
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(emoji, fontSize = 40.sp)
        Text(title, color = p.text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text(description, color = p.textDim, fontSize = 13.sp)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(6.dp))
            Button(
                onClick = onAction,
                colors = ButtonDefaults.buttonColors(containerColor = p.primary, contentColor = Color(0xFF0A0614)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(actionLabel, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun MovieFormDialog(
    initial: MovieItem?,
    onDismiss: () -> Unit,
    onSave: (MovieItem) -> Unit
) {
    val p = LocalCinePalette.current
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var year by remember { mutableStateOf(initial?.year?.takeIf { it != "—" } ?: "") }
    var isSeries by remember { mutableStateOf(initial?.isSeries ?: false) }
    var genre by remember { mutableStateOf(initial?.genre ?: "") }
    var totalEps by remember { mutableStateOf(initial?.effectiveTotalEpisodes?.takeIf { it > 0 }?.toString() ?: "8") }
    var poster by remember { mutableStateOf(initial?.poster ?: "") }
    var overview by remember { mutableStateOf(initial?.overview ?: "") }
    var trailerUrl by remember { mutableStateOf(initial?.trailerUrl ?: "") }
    var watchUrl by remember { mutableStateOf(initial?.watchUrl ?: "") }
    var downloadUrl by remember { mutableStateOf(initial?.downloadUrl ?: "") }
    var runtime by remember { mutableStateOf(initial?.runtime?.takeIf { it > 0 }?.toString() ?: "") }
    var userRating by remember { mutableStateOf(initial?.userRating?.takeIf { it > 0 }?.toString() ?: "") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 680.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(p.surface)
                .border(1.dp, p.border, RoundedCornerShape(24.dp))
                .padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (initial == null) "Add Manually" else "Edit Title",
                    color = p.primary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Black
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = p.textDim)
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title, onValueChange = { title = it; errorMsg = null },
                    label = { Text("Title *") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = year, onValueChange = { year = it.filter(Char::isDigit).take(4) },
                        label = { Text("Year") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = runtime, onValueChange = { runtime = it.filter(Char::isDigit).take(4) },
                        label = { Text("Runtime (min)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(
                        selected = !isSeries, onClick = { isSeries = false },
                        label = { Text("🎬 Movie") }
                    )
                    FilterChip(
                        selected = isSeries, onClick = { isSeries = true },
                        label = { Text("📺 Web Series") }
                    )
                }
                if (isSeries) {
                    OutlinedTextField(
                        value = totalEps, onValueChange = { totalEps = it.filter(Char::isDigit).take(3) },
                        label = { Text("Total Episodes") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = genre, onValueChange = { genre = it },
                        label = { Text("Genre (comma-sep)") }, singleLine = true, modifier = Modifier.weight(1.3f)
                    )
                    OutlinedTextField(
                        value = userRating, onValueChange = { userRating = it },
                        label = { Text("Rating 0–5") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(0.9f)
                    )
                }
                OutlinedTextField(
                    value = poster, onValueChange = { poster = it },
                    label = { Text("Poster URL") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = overview, onValueChange = { overview = it },
                    label = { Text("Synopsis") }, maxLines = 3, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = trailerUrl, onValueChange = { trailerUrl = it },
                    label = { Text("YouTube Trailer URL") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = watchUrl, onValueChange = { watchUrl = it },
                    label = { Text("Watch Link (https://…)") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = downloadUrl, onValueChange = { downloadUrl = it },
                    label = { Text("Personal Download Link") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                if (errorMsg != null) {
                    Text(errorMsg!!, color = p.danger, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        if (title.trim().isEmpty()) {
                            errorMsg = "Title is required"
                            return@Button
                        }
                        onSave(
                            (initial ?: MovieItem()).copy(
                                title = title.trim(),
                                year = year.ifBlank { "—" },
                                type = if (isSeries) "series" else "movie",
                                genre = genre.trim(),
                                poster = poster.trim(),
                                overview = overview.trim(),
                                trailerUrl = trailerUrl.trim(),
                                watchUrl = watchUrl.trim(),
                                downloadUrl = downloadUrl.trim(),
                                runtime = runtime.toIntOrNull() ?: 0,
                                userRating = (userRating.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 5.0),
                                totalEpisodes = if (isSeries) (totalEps.toIntOrNull() ?: 6) else 0
                            )
                        )
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = p.primary, contentColor = Color(0xFF0A0614)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Save", fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
fun rememberCineHaptics(enabled: Boolean): () -> Unit {
    val haptics = LocalHapticFeedback.current
    return remember(enabled, haptics) {
        {
            if (enabled) {
                runCatching { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            }
        }
    }
}

@Composable
fun CinemaBackdrop(modifier: Modifier = Modifier) {
    val p = LocalCinePalette.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(p.bg)
            .drawWithCache {
                val alphaScale = if (p.isDark) 1f else 0.35f
                val b1 = Brush.radialGradient(
                    colors = listOf(p.glowTopLeft.copy(alpha = 0.16f * alphaScale), Color.Transparent),
                    center = Offset(size.width * 0.10f, size.height * 0.04f),
                    radius = size.width * 0.90f
                )
                val b2 = Brush.radialGradient(
                    colors = listOf(p.glowTopRight.copy(alpha = 0.12f * alphaScale), Color.Transparent),
                    center = Offset(size.width * 0.92f, size.height * 0.12f),
                    radius = size.width * 0.80f
                )
                onDrawBehind {
                    drawRect(brush = b1)
                    drawRect(brush = b2)
                }
            }
    )
}

@Composable
fun GoogleLogoIcon(size: Dp = 20.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val scale = this.size.minDimension / 48f
        val p1 = PathParser().parsePathString(
            "M43.611 20.083H42V20H24v8h11.303c-1.649 4.657-6.08 8-11.303 8-6.627 0-12-5.373-12-12s5.373-12 12-12c3.059 0 5.842 1.154 7.961 3.039l5.657-5.657C34.046 6.053 29.268 4 24 4 12.955 4 4 12.955 4 24s8.955 20 20 20 20-8.955 20-20c0-1.341-.138-2.65-.389-3.917z"
        ).toPath()
        val p2 = PathParser().parsePathString(
            "M6.306 14.691l6.571 4.819C14.655 15.108 18.961 12 24 12c3.059 0 5.842 1.154 7.961 3.039l5.657-5.657C34.046 6.053 29.268 4 24 4 16.318 4 9.656 8.337 6.306 14.691z"
        ).toPath()
        val p3 = PathParser().parsePathString(
            "M24 44c5.166 0 9.86-1.977 13.409-5.192l-6.19-5.238A11.91 11.91 0 0 1 24 36c-5.202 0-9.619-3.317-11.283-7.946l-6.522 5.025C9.505 39.556 16.227 44 24 44z"
        ).toPath()
        val p4 = PathParser().parsePathString(
            "M43.611 20.083H42V20H24v8h11.303a12.04 12.04 0 0 1-4.087 5.571l.003-.002 6.19 5.238C36.971 39.205 44 34 44 24c0-1.341-.138-2.65-.389-3.917z"
        ).toPath()

        val mat = android.graphics.Matrix().apply { setScale(scale, scale) }
        listOf(
            p1 to Color(0xFFFFC107),
            p2 to Color(0xFFFF3D00),
            p3 to Color(0xFF4CAF50),
            p4 to Color(0xFF1976D2)
        ).forEach { (path, color) ->
            path.asAndroidPath().transform(mat)
            drawPath(path = path, color = color)
        }
    }
}

@Composable
fun FullscreenPosterDialog(
    posterUrl: String,
    title: String,
    onDismiss: () -> Unit
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.94f))
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (scale * zoom).coerceIn(1f, 4f)
                        scale = nextScale
                        offset = if (nextScale > 1f) offset + pan else Offset.Zero
                    }
                }
        ) {
            AsyncImage(
                model = posterUrl,
                contentDescription = title,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y
                    )
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(16.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.6f))
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Close poster", tint = Color.White)
            }
            Text(
                text = "Pinch to zoom • $title",
                color = Color.White.copy(alpha = 0.78f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 20.dp)
            )
        }
    }
}

@Composable
fun UpdateAvailableDialog(
    info: AppUpdateInfo,
    isDownloading: Boolean,
    progress: Float,
    onUpdateNow: () -> Unit,
    onLater: () -> Unit
) {
    val p = LocalCinePalette.current
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    Dialog(
        onDismissRequest = { if (!isDownloading) onLater() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .clip(RoundedCornerShape(24.dp))
                .background(p.surface)
                .border(1.dp, p.primary.copy(alpha = 0.45f), RoundedCornerShape(24.dp))
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(p.primary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = p.primary,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Update Available",
                        color = p.text,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        "v${info.currentVersion} → v${info.latestVersion}" +
                            if (info.apkSizeBytes > 0L) "  •  ${"%.1f".format(info.apkSizeBytes / (1024f * 1024f))} MB" else "",
                        color = p.primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (info.releaseNotes.isNotBlank()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(p.surfaceHigh)
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp)
                ) {
                    Text(
                        info.releaseNotes.take(900),
                        color = p.textDim,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                }
            }

            if (isDownloading) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(99.dp)),
                        color = p.primary,
                        trackColor = p.surfaceHigh
                    )
                    Text(
                        "Downloading update… ${(progress * 100).toInt()}%",
                        color = p.primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onLater,
                    enabled = !isDownloading,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(0.8f)
                ) {
                    Text("Later", fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onUpdateNow,
                    enabled = !isDownloading,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = p.primary,
                        contentColor = onPrimary
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1.2f)
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isDownloading) "Downloading…" else "Update Now", fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}


