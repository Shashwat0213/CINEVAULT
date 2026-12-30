package com.cinevault.app.data

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class TmdbClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val warmClient = client.newBuilder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val cache = ConcurrentHashMap<String, CacheEntry>()
    private val cacheTtlMs = 5 * 60 * 1000L

    fun clearCache() {
        cache.clear()
    }

    @Volatile
    private var activeSearchCall: Call? = null

    @Volatile
    var status: TmdbStatus = TmdbStatus.UNKNOWN
        private set

    private data class CacheEntry(val body: String, val expiresAt: Long)

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun posterUrl(path: String?, size: String = "w500"): String =
        if (path.isNullOrBlank()) "" else "https://image.tmdb.org/t/p/$size$path"

    private fun getCached(url: String): String? {
        val entry = cache[url] ?: return null
        return if (entry.expiresAt > System.currentTimeMillis()) entry.body else {
            cache.remove(url)
            null
        }
    }

    private fun putCache(url: String, body: String) {
        if (cache.size > 200) cache.clear()
        cache[url] = CacheEntry(body, System.currentTimeMillis() + cacheTtlMs)
    }

    suspend fun prewarm(): TmdbStatus = withContext(Dispatchers.IO) {
        status = TmdbStatus.WAKING
        val req = Request.Builder()
            .url("${CineVaultConfig.TMDB_BACKEND_ORIGIN}/health")
            .get()
            .build()
        runCatching {
            warmClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    status = TmdbStatus.OFFLINE
                    return@withContext status
                }
                val body = res.body?.string().orEmpty()
                val json = JsonParser.parseString(body).asJsonObject
                val ok = !json.has("tmdbConfigured") || json.get("tmdbConfigured").asBoolean
                status = if (ok) TmdbStatus.ONLINE else TmdbStatus.OFFLINE
            }
        }.onFailure {
            status = TmdbStatus.OFFLINE
        }
        status
    }

    suspend fun searchMovies(query: String): List<SearchResultItem>? = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.length < 2) return@withContext emptyList()

        activeSearchCall?.cancel()
        val url = "${CineVaultConfig.TMDB_API_URL}/search/multi?query=${enc(q)}&include_adult=false&language=en-US&page=1"
        val tmdbResults = runCatching {
            val cached = getCached(url)
            val body = if (cached != null) {
                status = TmdbStatus.ONLINE
                cached
            } else {
                val req = Request.Builder().url(url).get().build()
                val call = client.newCall(req)
                activeSearchCall = call
                call.execute().use { res ->
                    if (!res.isSuccessful) {
                        status = TmdbStatus.OFFLINE
                        return@runCatching null
                    }
                    val text = res.body?.string().orEmpty()
                    status = TmdbStatus.ONLINE
                    putCache(url, text)
                    text
                }
            }

            val root = JsonParser.parseString(body).asJsonObject
            val arr = root.getAsJsonArray("results") ?: return@runCatching emptyList()
            arr.mapNotNull { el ->
                val o = el.asJsonObject
                val mediaType = o.str("media_type")
                if (mediaType != "movie" && mediaType != "tv") return@mapNotNull null
                val isTv = mediaType == "tv"
                val id = o.int("id") ?: return@mapNotNull null
                val title = if (isTv) {
                    o.str("name").ifBlank { o.str("original_name").ifBlank { "Untitled" } }
                } else {
                    o.str("title").ifBlank { o.str("original_title").ifBlank { "Untitled" } }
                }
                val dateStr = if (isTv) o.str("first_air_date") else o.str("release_date")
                SearchResultItem(
                    source = "tmdb",
                    sourceId = "tmdb-$id",
                    tmdbId = id,
                    type = if (isTv) "series" else "movie",
                    title = title,
                    year = dateStr.take(4).ifBlank { "—" },
                    releaseDate = dateStr,
                    poster = posterUrl(o.strOrNull("poster_path"), "w500"),
                    backdrop = posterUrl(o.strOrNull("backdrop_path"), "w780"),
                    overview = o.str("overview"),
                    rating = o.dbl("vote_average")
                )
            }.take(16)
        }.getOrElse { err ->
            if (err.message?.contains("Canceled", ignoreCase = true) == true) {
                return@withContext null // signal aborted
            }
            status = TmdbStatus.OFFLINE
            null
        }

        if (tmdbResults != null && tmdbResults.isNotEmpty()) return@withContext tmdbResults
        // Fallback to iTunes Search if TMDB is offline or empty
        searchiTunes(q)
    }

    private fun searchiTunes(query: String): List<SearchResultItem> {
        val url = "https://itunes.apple.com/search?term=${enc(query)}&media=movie&entity=movie&limit=12"
        return runCatching {
            val req = Request.Builder().url(url).get().build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return emptyList()
                val body = res.body?.string().orEmpty()
                val arr = JsonParser.parseString(body).asJsonObject.getAsJsonArray("results") ?: return emptyList()
                arr.mapNotNull { el ->
                    val o = el.asJsonObject
                    val trackId = o.int("trackId") ?: return@mapNotNull null
                    val art = o.str("artworkUrl100").replace("100x100bb", "600x900bb")
                    val date = o.str("releaseDate")
                    val millis = o.long("trackTimeMillis")
                    SearchResultItem(
                        source = "itunes",
                        sourceId = "itunes-$trackId",
                        tmdbId = null,
                        type = "movie",
                        title = o.str("trackName").ifBlank { "Untitled" },
                        year = date.take(4).ifBlank { "—" },
                        releaseDate = date.take(10),
                        poster = art,
                        backdrop = "",
                        overview = o.str("longDescription").ifBlank { o.str("shortDescription") },
                        rating = 0.0,
                        genre = o.str("primaryGenreName"),
                        runtime = if (millis > 0) (millis / 60000L).toInt() else 0,
                        trailerUrl = o.str("previewUrl")
                    )
                }
            }
        }.getOrElse { emptyList() }
    }

    suspend fun fetchDetails(tmdbId: Int, isTv: Boolean): TmdbDetailsExtra? = withContext(Dispatchers.IO) {
        val mediaType = if (isTv) "tv" else "movie"
        val base = "${CineVaultConfig.TMDB_API_URL}/$mediaType/$tmdbId"
        val (detailsJson, creditsJson, videosJson) = coroutineScope {
            val d = async { fetchJsonObject(base) }
            val c = async { fetchJsonObject("$base/credits") }
            val v = async { fetchJsonObject("$base/videos") }
            Triple(d.await(), c.await(), v.await())
        }
        if (detailsJson == null) return@withContext null

        var trailerUrl = ""
        videosJson?.getAsJsonArray("results")?.let { vids ->
            val preferred = vids.map { it.asJsonObject }
                .firstOrNull { it.str("site") == "YouTube" && it.str("type") == "Trailer" }
                ?: vids.map { it.asJsonObject }.firstOrNull { it.str("site") == "YouTube" }
            val key = preferred?.str("key").orEmpty()
            if (key.isNotBlank()) trailerUrl = "https://www.youtube.com/watch?v=$key"
        }

        val cast = creditsJson?.getAsJsonArray("cast")
            ?.map { it.asJsonObject.str("name") }
            ?.filter { it.isNotBlank() }
            ?.take(10)
            .orEmpty()

        var director = creditsJson?.getAsJsonArray("crew")
            ?.map { it.asJsonObject }
            ?.firstOrNull { it.str("job") == "Director" }
            ?.str("name")
            .orEmpty()

        if (director.isBlank()) {
            director = detailsJson.getAsJsonArray("created_by")
                ?.map { it.asJsonObject.str("name") }
                ?.filter { it.isNotBlank() }
                ?.joinToString(", ")
                .orEmpty()
        }

        val genre = detailsJson.getAsJsonArray("genres")
            ?.map { it.asJsonObject.str("name") }
            ?.filter { it.isNotBlank() }
            ?.joinToString(", ")
            .orEmpty()

        val runtime = detailsJson.int("runtime")?.takeIf { it > 0 }
            ?: detailsJson.getAsJsonArray("episode_run_time")?.firstOrNull()?.asInt
            ?: 0

        val seasons = if (isTv) {
            detailsJson.getAsJsonArray("seasons")?.mapNotNull { el ->
                val s = el.asJsonObject
                val num = s.int("season_number") ?: 0
                val count = s.int("episode_count") ?: 0
                if (num > 0 && count > 0) {
                    SeasonInfo(number = num, name = s.str("name").ifBlank { "Season $num" }, episodeCount = count)
                } else null
            }.orEmpty()
        } else {
            emptyList()
        }

        TmdbDetailsExtra(
            runtime = runtime,
            genre = genre,
            overview = detailsJson.str("overview"),
            tmdbRating = detailsJson.dbl("vote_average"),
            trailerUrl = trailerUrl,
            cast = cast,
            director = director,
            releaseDate = detailsJson.str("release_date").ifBlank { detailsJson.str("first_air_date") },
            totalEpisodes = detailsJson.int("number_of_episodes") ?: 0,
            totalSeasons = detailsJson.int("number_of_seasons") ?: 0,
            seasons = seasons
        )
    }

    suspend fun fetchSimilar(tmdbId: Int, isTv: Boolean): List<SearchResultItem> = withContext(Dispatchers.IO) {
        val mediaType = if (isTv) "tv" else "movie"
        val url = "${CineVaultConfig.TMDB_API_URL}/$mediaType/$tmdbId/similar?language=en-US&page=1"
        val root = fetchJsonObject(url) ?: return@withContext emptyList()
        val arr = root.getAsJsonArray("results") ?: return@withContext emptyList()
        arr.mapNotNull { el ->
            val o = el.asJsonObject
            val id = o.int("id") ?: return@mapNotNull null
            val title = if (isTv) o.str("name").ifBlank { o.str("original_name") } else o.str("title").ifBlank { o.str("original_title") }
            val dateStr = if (isTv) o.str("first_air_date") else o.str("release_date")
            SearchResultItem(
                source = "tmdb",
                sourceId = "tmdb-$id",
                tmdbId = id,
                type = if (isTv) "series" else "movie",
                title = title.ifBlank { "Untitled" },
                year = dateStr.take(4).ifBlank { "—" },
                releaseDate = dateStr,
                poster = posterUrl(o.strOrNull("poster_path"), "w342"),
                backdrop = posterUrl(o.strOrNull("backdrop_path"), "w780"),
                overview = o.str("overview"),
                rating = o.dbl("vote_average")
            )
        }.take(8)
    }

    suspend fun fetchWatchProviders(tmdbId: Int, isTv: Boolean): WatchProvidersData? = withContext(Dispatchers.IO) {
        val mediaType = if (isTv) "tv" else "movie"
        val url = "${CineVaultConfig.TMDB_API_URL}/$mediaType/$tmdbId/watch/providers"
        val root = fetchJsonObject(url) ?: return@withContext null
        val india = root.getAsJsonObject("results")?.getAsJsonObject("IN") ?: return@withContext null

        fun parseList(key: String): List<WatchProvider> =
            india.getAsJsonArray(key)?.mapNotNull { el ->
                val o = el.asJsonObject
                val name = o.str("provider_name")
                if (name.isBlank()) null else WatchProvider(name, o.str("logo_path"))
            }.orEmpty()

        WatchProvidersData(
            streaming = parseList("flatrate"),
            free = (parseList("free") + parseList("ads")).distinctBy { it.name },
            rentBuy = (parseList("rent") + parseList("buy")).distinctBy { it.name }
        )
    }

    suspend fun fetchUpcomingReleases(): List<UpcomingRelease> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        val today = fmt.format(java.util.Date(now))
        val later = fmt.format(java.util.Date(now + 120L * 24L * 60L * 60L * 1000L))
        val indiaUrl = "${CineVaultConfig.TMDB_API_URL}/discover/movie?with_original_language=hi%7Cte%7Cta%7Cml%7Ckn&region=IN&sort_by=popularity.desc&primary_release_date.gte=$today&primary_release_date.lte=$later&page=1"
        val globalUrl = "${CineVaultConfig.TMDB_API_URL}/discover/movie?language=en-US&region=IN&sort_by=popularity.desc&primary_release_date.gte=$today&primary_release_date.lte=$later&page=1"
        val root = fetchJsonObject(indiaUrl)
            ?.takeIf { (it.getAsJsonArray("results")?.size() ?: 0) >= 4 }
            ?: fetchJsonObject(globalUrl)
            ?: return@withContext emptyList()
        val arr = root.getAsJsonArray("results") ?: return@withContext emptyList()
        arr.mapNotNull { el ->
            val o = el.asJsonObject
            val id = o.int("id") ?: return@mapNotNull null
            val release = o.str("release_date")
            if (release.isBlank()) return@mapNotNull null
            UpcomingRelease(
                id = id,
                title = o.str("title").ifBlank { o.str("original_title").ifBlank { "Untitled" } },
                releaseDate = release,
                poster = posterUrl(o.strOrNull("poster_path"), "w342"),
                rating = o.dbl("vote_average"),
                overview = o.str("overview")
            )
        }.take(16)
    }

    suspend fun fetchTrending(): List<SearchResultItem> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        val today = fmt.format(java.util.Date(now))
        val yearAgo = fmt.format(java.util.Date(now - 365L * 24L * 60L * 60L * 1000L))
        // Pan-India popular cinema (Bollywood + Telugu + Tamil + Malayalam + Kannada)
        val panIndiaUrl = "${CineVaultConfig.TMDB_API_URL}/discover/movie?with_original_language=hi%7Cte%7Cta%7Cml%7Ckn&region=IN&sort_by=popularity.desc&primary_release_date.gte=$yearAgo&primary_release_date.lte=$today&vote_count.gte=10&page=1"
        val globalIndiaUrl = "${CineVaultConfig.TMDB_API_URL}/trending/all/week?region=IN&language=en-US&page=1"

        val panIndia = fetchJsonObject(panIndiaUrl)?.getAsJsonArray("results")?.mapNotNull { el ->
            val o = el.asJsonObject
            val id = o.int("id") ?: return@mapNotNull null
            val poster = posterUrl(o.strOrNull("poster_path"), "w500")
            if (poster.isBlank()) return@mapNotNull null
            val date = o.str("release_date")
            SearchResultItem(
                source = "tmdb",
                sourceId = "tmdb_m_$id",
                tmdbId = id,
                type = "movie",
                title = o.str("title").ifBlank { o.str("original_title").ifBlank { "Untitled" } },
                year = date.take(4).ifBlank { "—" },
                releaseDate = date,
                poster = poster,
                backdrop = posterUrl(o.strOrNull("backdrop_path"), "w780"),
                overview = o.str("overview"),
                rating = o.dbl("vote_average")
            )
        }.orEmpty()

        val globalHits = fetchJsonObject(globalIndiaUrl)?.getAsJsonArray("results")?.mapNotNull { el ->
            val o = el.asJsonObject
            val mediaType = o.str("media_type").ifBlank { "movie" }
            if (mediaType == "person") return@mapNotNull null
            val id = o.int("id") ?: return@mapNotNull null
            val isTv = mediaType.equals("tv", ignoreCase = true)
            val poster = posterUrl(o.strOrNull("poster_path"), "w500")
            if (poster.isBlank()) return@mapNotNull null
            val title = if (isTv) {
                o.str("name").ifBlank { o.str("original_name").ifBlank { "Untitled" } }
            } else {
                o.str("title").ifBlank { o.str("original_title").ifBlank { "Untitled" } }
            }
            val date = if (isTv) o.str("first_air_date") else o.str("release_date")
            SearchResultItem(
                source = "tmdb",
                sourceId = "tmdb_${if (isTv) "tv" else "m"}_$id",
                tmdbId = id,
                type = if (isTv) "series" else "movie",
                title = title,
                year = date.take(4).ifBlank { "—" },
                releaseDate = date,
                poster = poster,
                backdrop = posterUrl(o.strOrNull("backdrop_path"), "w780"),
                overview = o.str("overview"),
                rating = o.dbl("vote_average")
            )
        }.orEmpty()

        // Blend: prioritize Indian cinema heavily with top India-trending global hits mixed in
        (panIndia.take(14) + globalHits.take(6))
            .distinctBy { "${it.type}-${it.tmdbId}" }
            .take(20)
    }

    suspend fun fetchLatestHindiMovies(): List<SearchResultItem> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        val today = fmt.format(java.util.Date(now))
        val tenMonthsAgo = fmt.format(java.util.Date(now - 300L * 24L * 60L * 60L * 1000L))
        val url = "${CineVaultConfig.TMDB_API_URL}/discover/movie?with_original_language=hi&region=IN&sort_by=popularity.desc&primary_release_date.gte=$tenMonthsAgo&primary_release_date.lte=$today&vote_count.gte=5&page=1"
        val fallbackUrl = "${CineVaultConfig.TMDB_API_URL}/discover/movie?with_original_language=hi&region=IN&sort_by=popularity.desc&page=1"
        val root = fetchJsonObject(url)
            ?.takeIf { (it.getAsJsonArray("results")?.size() ?: 0) >= 4 }
            ?: fetchJsonObject(fallbackUrl)
            ?: return@withContext emptyList()
        val arr = root.getAsJsonArray("results") ?: return@withContext emptyList()
        arr.mapNotNull { el ->
            val o = el.asJsonObject
            val id = o.int("id") ?: return@mapNotNull null
            val poster = posterUrl(o.strOrNull("poster_path"), "w500")
            if (poster.isBlank()) return@mapNotNull null
            val date = o.str("release_date")
            SearchResultItem(
                source = "tmdb",
                sourceId = "tmdb_m_$id",
                tmdbId = id,
                type = "movie",
                title = o.str("title").ifBlank { o.str("original_title").ifBlank { "Untitled" } },
                year = date.take(4).ifBlank { "—" },
                releaseDate = date,
                poster = poster,
                backdrop = posterUrl(o.strOrNull("backdrop_path"), "w780"),
                overview = o.str("overview"),
                rating = o.dbl("vote_average")
            )
        }.take(16)
    }

    suspend fun fetchIndianWebSeries(): List<SearchResultItem> = withContext(Dispatchers.IO) {
        val url = "${CineVaultConfig.TMDB_API_URL}/discover/tv?with_original_language=hi&sort_by=popularity.desc&vote_count.gte=5&page=1"
        val root = fetchJsonObject(url) ?: return@withContext emptyList()
        val arr = root.getAsJsonArray("results") ?: return@withContext emptyList()
        arr.mapNotNull { el ->
            val o = el.asJsonObject
            val id = o.int("id") ?: return@mapNotNull null
            val poster = posterUrl(o.strOrNull("poster_path"), "w500")
            if (poster.isBlank()) return@mapNotNull null
            val date = o.str("first_air_date")
            SearchResultItem(
                source = "tmdb",
                sourceId = "tmdb_tv_$id",
                tmdbId = id,
                type = "series",
                title = o.str("name").ifBlank { o.str("original_name").ifBlank { "Untitled" } },
                year = date.take(4).ifBlank { "—" },
                releaseDate = date,
                poster = poster,
                backdrop = posterUrl(o.strOrNull("backdrop_path"), "w780"),
                overview = o.str("overview"),
                rating = o.dbl("vote_average")
            )
        }.take(14)
    }

    suspend fun fetchSpecialShows(): List<SearchResultItem> = withContext(Dispatchers.IO) {
        val url = "${CineVaultConfig.TMDB_API_URL}/discover/tv?region=IN&sort_by=popularity.desc&vote_average.gte=7.4&vote_count.gte=80&page=1"
        val root = fetchJsonObject(url) ?: return@withContext emptyList()
        val arr = root.getAsJsonArray("results") ?: return@withContext emptyList()
        arr.mapNotNull { el ->
            val o = el.asJsonObject
            val id = o.int("id") ?: return@mapNotNull null
            val poster = posterUrl(o.strOrNull("poster_path"), "w500")
            if (poster.isBlank()) return@mapNotNull null
            val date = o.str("first_air_date")
            SearchResultItem(
                source = "tmdb",
                sourceId = "tmdb_tv_$id",
                tmdbId = id,
                type = "series",
                title = o.str("name").ifBlank { o.str("original_name").ifBlank { "Untitled" } },
                year = date.take(4).ifBlank { "—" },
                releaseDate = date,
                poster = poster,
                backdrop = posterUrl(o.strOrNull("backdrop_path"), "w780"),
                overview = o.str("overview"),
                rating = o.dbl("vote_average")
            )
        }.take(14)
    }

    suspend fun fetchSeasonEpisodes(tmdbId: Int, seasonNumber: Int): List<Episode> = withContext(Dispatchers.IO) {
        val url = "${CineVaultConfig.TMDB_API_URL}/tv/$tmdbId/season/$seasonNumber?language=en-US"
        val root = fetchJsonObject(url) ?: return@withContext emptyList()
        val arr = root.getAsJsonArray("episodes") ?: return@withContext emptyList()
        arr.mapNotNull { el ->
            val o = el.asJsonObject
            val num = o.int("episode_number") ?: return@mapNotNull null
            Episode(
                season = seasonNumber,
                number = num,
                title = o.str("name").ifBlank { "Episode $num" },
                watched = false
            )
        }
    }

    private fun fetchJsonObject(url: String): JsonObject? {
        return runCatching {
            val cached = getCached(url)
            val body = if (cached != null) {
                cached
            } else {
                val req = Request.Builder().url(url).get().build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return null
                    val text = res.body?.string().orEmpty()
                    putCache(url, text)
                    text
                }
            }
            JsonParser.parseString(body).asJsonObject
        }.getOrNull()
    }

    private fun JsonObject.str(key: String): String =
        if (has(key) && !get(key).isJsonNull) get(key).asString else ""

    private fun JsonObject.strOrNull(key: String): String? =
        if (has(key) && !get(key).isJsonNull) get(key).asString else null

    private fun JsonObject.int(key: String): Int? =
        if (has(key) && !get(key).isJsonNull) runCatching { get(key).asInt }.getOrNull() else null

    private fun JsonObject.long(key: String): Long =
        if (has(key) && !get(key).isJsonNull) runCatching { get(key).asLong }.getOrDefault(0L) else 0L

    private fun JsonObject.dbl(key: String): Double =
        if (has(key) && !get(key).isJsonNull) runCatching { get(key).asDouble }.getOrDefault(0.0) else 0.0
}
