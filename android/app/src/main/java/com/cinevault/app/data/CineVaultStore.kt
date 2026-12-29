package com.cinevault.app.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

class CineVaultStore(context: Context) {
    private val file = File(context.filesDir, "cinevault_state.json")
    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()

    suspend fun load(): PersistedData = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext PersistedData()
        runCatching {
            val raw = file.readText(Charsets.UTF_8)
            gson.fromJson(raw, PersistedData::class.java) ?: PersistedData()
        }.getOrElse { PersistedData() }
    }

    suspend fun save(data: PersistedData) = withContext(Dispatchers.IO) {
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(gson.toJson(data), Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            file.writeText(gson.toJson(data), Charsets.UTF_8)
            tmp.delete()
        }
    }

    fun exportBackupJson(data: PersistedData): String {
        val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date())
        val payload = BackupPayload(
            app = "CineVault",
            version = "5.0",
            exportedAt = iso,
            vault = data.vault,
            collections = data.collections,
            goals = data.goals,
            achievements = data.achievements,
            watchHistory = data.watchHistory
        )
        return gson.toJson(payload)
    }

    fun parseBackupJson(rawJson: String): Result<ImportSummary> = runCatching {
        val root = JsonParser.parseString(rawJson)
        require(root.isJsonObject) { "Invalid backup JSON format" }
        val payload = gson.fromJson(rawJson, BackupPayload::class.java)
            ?: error("Could not parse backup file")

        val validMovies = mutableListOf<MovieItem>()
        var skipped = 0
        payload.vault.orEmpty().forEach { item ->
            val cleanTitle = item.title.trim()
            if (cleanTitle.isEmpty()) {
                skipped++
            } else {
                val id = item.id.ifBlank { "cv-imp-${UUID.randomUUID()}" }
                val sourceId = item.sourceId.ifBlank {
                    "import-${cleanTitle.lowercase(Locale.US).replace(Regex("\\s+"), "-")}-${item.year}"
                }
                val type = if (item.isSeries) "series" else "movie"
                val status = MovieStatus.fromKey(item.status).key
                val rating = item.userRating.coerceIn(0.0, 5.0)
                @Suppress("USELESS_ELVIS")
                validMovies.add(
                    item.copy(
                        id = id,
                        sourceId = sourceId,
                        title = cleanTitle,
                        type = type,
                        status = status,
                        userRating = rating,
                        cast = item.cast ?: emptyList(),
                        seasons = item.seasons ?: emptyList(),
                        episodes = item.episodes ?: emptyList(),
                        reviews = item.reviews ?: emptyList()
                    )
                )
            }
        }

        ImportSummary(
            validMovies = validMovies,
            collections = payload.collections.orEmpty().filter { it.id.isNotBlank() && it.name.isNotBlank() },
            goals = payload.goals.orEmpty().filter { it.id.isNotBlank() && it.name.isNotBlank() },
            achievements = payload.achievements.orEmpty(),
            watchHistory = payload.watchHistory.orEmpty(),
            skippedCount = skipped
        )
    }

    companion object {
        fun buildSmartCollections(vault: List<MovieItem>): List<SmartCollection> {
            val out = mutableListOf<SmartCollection>()

            val mcuKeywords = listOf(
                "avengers", "iron man", "thor", "captain america", "black panther",
                "spider-man", "guardians of the galaxy", "doctor strange", "ant-man",
                "captain marvel", "black widow", "eternals", "shang-chi", "loki",
                "wandavision", "deadpool", "fantastic four", "thunderbolts"
            )
            val mcu = vault.filter { m -> mcuKeywords.any { m.title.contains(it, ignoreCase = true) } }
            if (mcu.size >= 2) out.add(SmartCollection("mcu", "Marvel Universe", "🦸", mcu))

            val hp = vault.filter {
                it.title.contains("harry potter", ignoreCase = true) ||
                    it.title.contains("fantastic beasts", ignoreCase = true)
            }
            if (hp.size >= 2) out.add(SmartCollection("hp", "Harry Potter", "⚡", hp))

            val sw = vault.filter { it.title.contains("star wars", ignoreCase = true) }
            if (sw.size >= 2) out.add(SmartCollection("sw", "Star Wars", "🌌", sw))

            val topRated = vault.filter { it.userRating >= 4.0 || it.tmdbRating >= 8.0 }
            if (topRated.size >= 2) out.add(SmartCollection("top_rated", "Top Rated Gems", "🏆", topRated))

            val thirtyDaysAgo = System.currentTimeMillis() - 30L * 24L * 60L * 60L * 1000L
            val recent = vault.filter { it.addedAt > thirtyDaysAgo }
            if (recent.size >= 2) out.add(SmartCollection("recent", "Recently Added", "🆕", recent))

            val favs = vault.filter { it.favorite }
            if (favs.isNotEmpty()) out.add(SmartCollection("favs", "My Favorites", "❤️", favs))

            val series = vault.filter { it.isSeries }
            if (series.isNotEmpty()) out.add(SmartCollection("series", "Web Series", "📺", series))

            val movies = vault.filter { !it.isSeries }
            if (movies.isNotEmpty()) out.add(SmartCollection("movies", "All Movies", "🎬", movies))

            val genreMap = mutableMapOf<String, MutableList<MovieItem>>()
            vault.forEach { m ->
                m.genreList.forEach { g ->
                    genreMap.getOrPut(g) { mutableListOf() }.add(m)
                }
            }
            genreMap.entries
                .filter { it.value.size >= 2 }
                .sortedByDescending { it.value.size }
                .take(4)
                .forEach { (genre, list) ->
                    out.add(SmartCollection("genre-${genre.lowercase(Locale.US)}", "$genre Hits", "🎭", list))
                }

            return out
        }

        fun historyKey(timestampMs: Long): String {
            return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(timestampMs))
        }

        fun buildMovieItem(
            result: SearchResultItem,
            extra: TmdbDetailsExtra? = null,
            status: String = "want"
        ): MovieItem {
            val isSeries = result.isSeries
            val seasons = extra?.seasons.orEmpty()
            val episodes = if (isSeries) {
                if (seasons.isNotEmpty()) {
                    seasons.flatMap { s ->
                        (1..s.episodeCount).map { epNum ->
                            Episode(season = s.number, number = epNum)
                        }
                    }
                } else {
                    val count = (extra?.totalEpisodes ?: 0).takeIf { it > 0 } ?: 6
                    (1..count).map { epNum -> Episode(number = epNum) }
                }
            } else {
                emptyList()
            }

            return MovieItem(
                id = "cv-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(5)}",
                sourceId = result.sourceId,
                tmdbId = result.tmdbId,
                type = if (isSeries) "series" else "movie",
                title = result.title,
                year = result.year,
                releaseDate = extra?.releaseDate?.ifBlank { result.releaseDate } ?: result.releaseDate,
                poster = result.poster,
                backdrop = result.backdrop,
                overview = extra?.overview?.ifBlank { result.overview } ?: result.overview,
                tmdbRating = extra?.tmdbRating?.takeIf { it > 0.0 } ?: result.rating,
                genre = extra?.genre?.ifBlank { result.genre } ?: result.genre,
                runtime = extra?.runtime?.takeIf { it > 0 } ?: result.runtime,
                cast = extra?.cast.orEmpty(),
                director = extra?.director.orEmpty(),
                trailerUrl = extra?.trailerUrl?.ifBlank { result.trailerUrl } ?: result.trailerUrl,
                status = status,
                addedAt = System.currentTimeMillis(),
                totalEpisodes = episodes.size,
                totalSeasons = if (seasons.isNotEmpty()) seasons.size else (extra?.totalSeasons ?: 0),
                seasons = seasons,
                episodes = episodes
            )
        }
    }
}
