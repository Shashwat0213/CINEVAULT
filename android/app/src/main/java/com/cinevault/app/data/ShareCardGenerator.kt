package com.cinevault.app.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.cinevault.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

object ShareCardGenerator {
    const val WEBSITE_URL = "https://shashwat0213.github.io/CINEVAULT/"
    const val ANDROID_APK_URL = "https://github.com/Shashwat0213/CINEVAULT/releases/latest"

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun shareMovieWithPreview(context: Context, movie: MovieItem) {
        val shareText = buildMovieShareText(movie)
        val file = withContext(Dispatchers.IO) {
            runCatching { createMovieCardPng(context, movie) }.getOrNull()
        }
        if (file != null && file.exists()) {
            launchImageShare(context, file, movie.title, shareText)
        } else {
            launchTextShare(context, movie.title, shareText)
        }
    }

    suspend fun shareVaultWithPreview(
        context: Context,
        displayName: String,
        totalCount: Int,
        watchedCount: Int,
        totalHours: Int,
        avgRating: Double,
        topGenre: String
    ) {
        val summary = buildString {
            append("🎬 My CineVault Movie Stats\n")
            append("• $totalCount titles saved • $watchedCount watched\n")
            append("• ${totalHours}h watched")
            if (avgRating > 0) append(" • Avg ★ ${"%.1f".format(avgRating)}/5")
            if (topGenre.isNotBlank() && topGenre != "—") append("\n• Top genre: $topGenre")
            append("\n\n🌐 Open Website:\n$WEBSITE_URL")
            append("\n📱 Download Android App:\n$ANDROID_APK_URL")
        }
        val file = withContext(Dispatchers.IO) {
            runCatching {
                createVaultCardPng(context, displayName, totalCount, watchedCount, totalHours, avgRating, topGenre)
            }.getOrNull()
        }
        if (file != null && file.exists()) {
            launchImageShare(context, file, "My CineVault", summary)
        } else {
            launchTextShare(context, "My CineVault", summary)
        }
    }

    fun shareWebsiteLink(context: Context) {
        val text = buildString {
            append("🎬 CineVault — Track movies & web series, rate favorites, and sync everywhere.\n\n")
            append("🌐 Website: $WEBSITE_URL\n")
            append("📱 Download Android App: $ANDROID_APK_URL")
        }
        launchTextShare(context, "CineVault", text)
    }

    private fun buildMovieDeepLink(movie: MovieItem): String {
        val kind = if (movie.isSeries) "tv" else "movie"
        return if (movie.tmdbId != null) {
            "${WEBSITE_URL}?movie=${movie.tmdbId}&type=$kind"
        } else {
            val q = java.net.URLEncoder.encode(movie.title, "UTF-8")
            "${WEBSITE_URL}?q=$q&type=$kind"
        }
    }

    private fun buildMovieShareText(movie: MovieItem): String = buildString {
        append("🎬 ${movie.title}")
        if (movie.year.isNotBlank()) append(" (${movie.year})")
        if (movie.tmdbRating > 0) append("\n⭐ TMDB: ${"%.1f".format(movie.tmdbRating)}/10")
        if (movie.userRating > 0) append(" • My rating: ${"%.1f".format(movie.userRating)}/5")
        if (movie.genre.isNotBlank()) append("\n🎭 ${movie.genre}")
        if (movie.overview.isNotBlank()) {
            val snippet = movie.overview.trim().take(160).let {
                if (movie.overview.length > 160) "$it…" else it
            }
            append("\n\n$snippet")
        }
        append("\n\n🔗 View on CineVault: ${buildMovieDeepLink(movie)}")
        append("\n📱 Download Android App: $ANDROID_APK_URL")
    }

    private fun createMovieCardPng(context: Context, movie: MovieItem): File {
        val w = 1080
        val h = 1350
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Obsidian background gradient
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                intArrayOf(Color.parseColor("#181520"), Color.parseColor("#0B0B0F"), Color.parseColor("#09090C")),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        // Subtle gold accent glow at top
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w.toFloat(), 420f,
                Color.argb(48, 245, 183, 0),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), 420f, glowPaint)

        // Outer subtle frame
        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = Color.argb(36, 255, 255, 255)
        }
        canvas.drawRoundRect(RectF(28f, 28f, w - 28f, h - 28f), 44f, 44f, framePaint)

        // Draw rounded poster centered at top
        val posterUrl = movie.poster.ifBlank { movie.backdrop }
        val posterBitmap = if (posterUrl.startsWith("http")) fetchBitmap(posterUrl) else null
        val posterRect = RectF(190f, 88f, w - 190f, 920f)
        if (posterBitmap != null) {
            drawRoundedCenterCropBitmap(canvas, posterBitmap, posterRect, 40f)
            posterBitmap.recycle()
        } else {
            val phPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1D1D26") }
            canvas.drawRoundRect(posterRect, 40f, 40f, phPaint)
            val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#6366F1")
                textSize = 140f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.DEFAULT_BOLD
            }
            canvas.drawText("🎬", w / 2f, posterRect.centerY() + 48f, iconPaint)
        }

        // Poster crisp border
        canvas.drawRoundRect(posterRect, 40f, 40f, framePaint)

        // Rating badge floating on poster top-right
        if (movie.tmdbRating > 0) {
            val badgeRect = RectF(posterRect.right - 188f, posterRect.top + 28f, posterRect.right - 28f, posterRect.top + 96f)
            val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(220, 11, 11, 15) }
            canvas.drawRoundRect(badgeRect, 34f, 34f, badgeBg)
            val badgeBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2f
                color = Color.parseColor("#6366F1")
            }
            canvas.drawRoundRect(badgeRect, 34f, 34f, badgeBorder)
            val badgeText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#6366F1")
                textSize = 36f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.DEFAULT_BOLD
            }
            canvas.drawText("★ ${"%.1f".format(movie.tmdbRating)}", badgeRect.centerX(), badgeRect.centerY() + 13f, badgeText)
        }

        // Title (wrapped nicely up to 2 lines)
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 54f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val titleLayout = StaticLayout.Builder.obtain(
            movie.title.ifBlank { "Untitled" },
            0, movie.title.ifBlank { "Untitled" }.length,
            titlePaint,
            w - 140
        )
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(2)
            .build()
        canvas.save()
        canvas.translate(70f, 958f)
        titleLayout.draw(canvas)
        canvas.restore()

        val metaY = 958f + titleLayout.height + 26f
        val metaParts = buildList {
            if (movie.year.isNotBlank()) add(movie.year)
            add(if (movie.isSeries) "TV Series" else "Movie")
            if (movie.runtime > 0 && !movie.isSeries) add("${movie.runtime} min")
            if (movie.genreList.isNotEmpty()) add(movie.genreList.take(2).joinToString(" • "))
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#A1A1B0")
            textSize = 30f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(metaParts.joinToString("  •  "), w / 2f, metaY + 26f, metaPaint)

        // Personal rating pill if rated
        if (movie.userRating > 0) {
            val myPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#6366F1")
                textSize = 32f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.DEFAULT_BOLD
            }
            canvas.drawText("My Rating: ★ ${"%.1f".format(movie.userRating)} / 5", w / 2f, metaY + 80f, myPaint)
        }

        // Bottom CineVault branding strip
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(35, 255, 255, 255)
            strokeWidth = 2f
        }
        canvas.drawLine(80f, h - 148f, w - 80f, h - 148f, dividerPaint)

        drawFooterLogo(context, canvas, 88f, h - 122f, w - 88f)

        return saveCardPng(context, bitmap, "cinevault_movie_${movie.id.hashCode() and 0x7FFFFFFF}.png")
    }

    private fun createVaultCardPng(
        context: Context,
        displayName: String,
        totalCount: Int,
        watchedCount: Int,
        totalHours: Int,
        avgRating: Double,
        topGenre: String
    ): File {
        val w = 1080
        val h = 1080
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                Color.parseColor("#14141D"),
                Color.parseColor("#0B0B0F"),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = Color.argb(40, 245, 183, 0)
        }
        canvas.drawRoundRect(RectF(36f, 36f, w - 36f, h - 36f), 48f, 48f, borderPaint)

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6366F1")
            textSize = 30f
            letterSpacing = 0.14f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("MY CINEVAULT SUMMARY", w / 2f, 160f, labelPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 62f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val cleanName = displayName.ifBlank { "Movie Lover" }.take(22)
        canvas.drawText(cleanName, w / 2f, 246f, titlePaint)

        val tiles = listOf(
            "SAVED" to "$totalCount",
            "WATCHED" to "$watchedCount",
            "HOURS" to "${totalHours}h",
            "AVG RATING" to if (avgRating > 0) "★ ${"%.1f".format(avgRating)}" else "—"
        )
        val tileBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1B1B25") }
        val tileStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.argb(26, 255, 255, 255)
        }
        val tileValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6366F1")
            textSize = 72f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val tileLblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#A1A1B0")
            textSize = 26f
            letterSpacing = 0.08f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }

        val startX = 96f
        val startY = 330f
        val tileW = 420f
        val tileH = 210f
        val gap = 48f
        tiles.forEachIndexed { i, (label, value) ->
            val col = i % 2
            val row = i / 2
            val l = startX + col * (tileW + gap)
            val t = startY + row * (tileH + gap)
            val rect = RectF(l, t, l + tileW, t + tileH)
            canvas.drawRoundRect(rect, 32f, 32f, tileBg)
            canvas.drawRoundRect(rect, 32f, 32f, tileStroke)
            canvas.drawText(value, rect.centerX(), rect.centerY() + 14f, tileValPaint)
            canvas.drawText(label, rect.centerX(), rect.centerY() + 62f, tileLblPaint)
        }

        if (topGenre.isNotBlank() && topGenre != "—") {
            val genrePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 34f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("Favorite Genre: $topGenre", w / 2f, 868f, genrePaint)
        }

        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(35, 255, 255, 255)
            strokeWidth = 2f
        }
        canvas.drawLine(96f, h - 150f, w - 96f, h - 150f, dividerPaint)
        drawFooterLogo(context, canvas, 96f, h - 122f, w - 96f)

        return saveCardPng(context, bitmap, "cinevault_stats_summary.png")
    }

    private fun drawFooterLogo(context: Context, canvas: Canvas, leftX: Float, topY: Float, rightX: Float) {
        val logoSize = 72
        val logoBmp = runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.cinevault_logo)
        }.getOrNull()
        if (logoBmp != null) {
            val dst = RectF(leftX, topY, leftX + logoSize, topY + logoSize)
            drawRoundedCenterCropBitmap(canvas, logoBmp, dst, 18f)
            logoBmp.recycle()
        }
        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 34f
            typeface = Typeface.DEFAULT_BOLD
        }
        canvas.drawText("CineVault", leftX + logoSize + 20f, topY + 34f, brandPaint)
        val urlPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#A1A1B0")
            textSize = 24f
        }
        canvas.drawText("shashwat0213.github.io/CINEVAULT", leftX + logoSize + 20f, topY + 66f, urlPaint)

        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6366F1")
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("WATCHLIST APP", rightX, topY + 46f, pillPaint)
    }

    private fun fetchBitmap(url: String): Bitmap? = runCatching {
        val req = Request.Builder().url(url).build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return null
            val bytes = res.body?.bytes() ?: return null
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }
    }.getOrNull()

    private fun drawRoundedCenterCropBitmap(canvas: Canvas, src: Bitmap, dst: RectF, radius: Float) {
        val path = Path().apply { addRoundRect(dst, radius, radius, Path.Direction.CW) }
        val save = canvas.save()
        canvas.clipPath(path)

        val srcRatio = src.width.toFloat() / src.height.toFloat().coerceAtLeast(1f)
        val dstRatio = dst.width() / dst.height().coerceAtLeast(1f)
        val srcRect = if (srcRatio > dstRatio) {
            val newW = (src.height * dstRatio).toInt()
            val x = ((src.width - newW) / 2).coerceAtLeast(0)
            Rect(x, 0, x + newW, src.height)
        } else {
            val newH = (src.width / dstRatio).toInt()
            val y = ((src.height - newH) / 2).coerceAtLeast(0)
            Rect(0, y, src.width, y + newH)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(src, srcRect, dst, paint)
        canvas.restoreToCount(save)
    }

    private fun saveCardPng(context: Context, bitmap: Bitmap, filename: String): File {
        val dir = File(context.cacheDir, "share_cards").apply { mkdirs() }
        dir.listFiles()?.forEach { runCatching { it.delete() } }
        val outFile = File(dir, filename)
        outFile.outputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 92, out)
        }
        bitmap.recycle()
        return outFile
    }

    private fun launchImageShare(context: Context, file: File, title: String, text: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(
            Intent.createChooser(intent, "Share $title")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    private fun launchTextShare(context: Context, title: String, text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(
            Intent.createChooser(intent, "Share $title")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
