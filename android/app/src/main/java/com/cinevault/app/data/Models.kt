package com.cinevault.app.data

import com.google.gson.annotations.SerializedName

enum class MovieStatus(val key: String, val labelEn: String, val labelHi: String, val emoji: String) {
    WANT("want", "Want", "चाहिए", "🎯"),
    WATCHING("watching", "Watching", "देख रहा हूँ", "▶️"),
    WATCHED("watched", "Watched", "देख लिया", "✅"),
    DROPPED("dropped", "Dropped", "छोड़ दिया", "⏸️");

    companion object {
        fun fromKey(key: String?): MovieStatus =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: WANT
    }
}

enum class AccentTheme(val key: String, val displayName: String, val isSpecial: Boolean = false) {
    GOLD("gold", "Cinema Gold"),
    CYAN("cyan", "Midnight Blue"),
    PURPLE("purple", "Royal Purple"),
    GREEN("green", "Emerald"),
    RED("red", "Classic Red"),
    PINK("pink", "Rose Pink"),
    TOKYO("tokyo", "Neo Tokyo", isSpecial = true),
    PAPER("paper", "Editorial Paper", isSpecial = true),
    VHS("vhs", "Retro VHS", isSpecial = true),
    EMERALD("emerald", "Deep Emerald", isSpecial = true);

    companion object {
        val STANDARD: List<AccentTheme> = entries.filter { !it.isSpecial }
        val SPECIAL: List<AccentTheme> = entries.filter { it.isSpecial }

        fun fromKey(key: String?): AccentTheme =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: GOLD
    }
}

enum class SortOption(val key: String, val label: String) {
    RECENT("recent", "Recent"),
    TITLE("title", "Title"),
    YEAR("year", "Year"),
    MY_RATING("rating", "My Rating"),
    TMDB_RATING("tmdb", "TMDB Rating"),
    RUNTIME("runtime", "Runtime"),
    PROGRESS("progress", "Progress")
}

enum class VaultViewMode { GRID, LIST, WALL }

enum class TmdbStatus { UNKNOWN, WAKING, ONLINE, OFFLINE }

data class SeasonInfo(
    val number: Int = 1,
    val name: String = "Season 1",
    val episodeCount: Int = 0
)

data class Episode(
    val season: Int? = null,
    val number: Int = 1,
    val title: String = "",
    val watched: Boolean = false,
    val watchedAt: Long? = null,
    val rating: Int = 0
)

data class Review(
    val id: String = "",
    val rating: Int = 0,
    val text: String = "",
    val spoiler: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long? = null
)

data class MovieItem(
    val id: String = "",
    val sourceId: String = "",
    val tmdbId: Int? = null,
    val type: String = "movie", // "movie" or "series"
    val title: String = "Untitled",
    val year: String = "—",
    val releaseDate: String = "",
    val poster: String = "",
    val backdrop: String = "",
    val overview: String = "",
    val tmdbRating: Double = 0.0,
    val genre: String = "",
    val runtime: Int = 0,
    val cast: List<String> = emptyList(),
    val director: String = "",
    val trailerUrl: String = "",
    val watchUrl: String = "",
    val downloadUrl: String = "",
    val userRating: Double = 0.0,
    val notes: String = "",
    val status: String = "want",
    val favorite: Boolean = false,
    val addedAt: Long = System.currentTimeMillis(),
    val watchedAt: Long? = null,
    val lastWatched: Long? = null,
    val totalEpisodes: Int = 0,
    val totalSeasons: Int = 0,
    val seasons: List<SeasonInfo> = emptyList(),
    val episodes: List<Episode> = emptyList(),
    val reviews: List<Review> = emptyList()
) {
    val isSeries: Boolean
        get() = type.equals("series", ignoreCase = true) || type.equals("tv", ignoreCase = true)

    val statusEnum: MovieStatus
        get() = MovieStatus.fromKey(status)

    val watchedEpisodesCount: Int
        get() = episodes.count { it.watched }

    val effectiveTotalEpisodes: Int
        get() = if (episodes.isNotEmpty()) episodes.size else totalEpisodes

    val episodeProgressPercent: Int
        get() {
            val total = effectiveTotalEpisodes
            return if (total <= 0) 0 else ((watchedEpisodesCount * 100f) / total).toInt().coerceIn(0, 100)
        }

    val genreList: List<String>
        get() = genre.split(",").map { it.trim() }.filter { it.isNotEmpty() }
}

data class MovieCollection(
    val id: String = "",
    val name: String = "",
    val movies: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis()
)

data class SmartCollection(
    val id: String,
    val name: String,
    val emoji: String,
    val movies: List<MovieItem>
)

data class WatchGoal(
    val id: String = "",
    val name: String = "",
    val target: Int = 10,
    val type: String = "count", // "count", "runtime", "genre"
    val unit: String = "items",
    val genre: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

data class AchievementDef(
    val id: String,
    val name: String,
    val icon: String,
    val desc: String,
    val check: (List<MovieItem>, List<MovieCollection>) -> Boolean
)

data class SearchResultItem(
    val source: String, // "tmdb" or "itunes"
    val sourceId: String,
    val tmdbId: Int?,
    val type: String, // "movie" or "series"
    val title: String,
    val year: String,
    val releaseDate: String,
    val poster: String,
    val backdrop: String,
    val overview: String,
    val rating: Double,
    val genre: String = "",
    val runtime: Int = 0,
    val trailerUrl: String = ""
) {
    val isSeries: Boolean
        get() = type.equals("series", ignoreCase = true) || type.equals("tv", ignoreCase = true)
}

data class TmdbDetailsExtra(
    val runtime: Int = 0,
    val genre: String = "",
    val overview: String = "",
    val tmdbRating: Double = 0.0,
    val trailerUrl: String = "",
    val cast: List<String> = emptyList(),
    val director: String = "",
    val releaseDate: String = "",
    val totalEpisodes: Int = 0,
    val totalSeasons: Int = 0,
    val seasons: List<SeasonInfo> = emptyList()
)

data class WatchProvider(
    val name: String,
    val logoPath: String = ""
)

data class WatchProvidersData(
    val streaming: List<WatchProvider> = emptyList(),
    val free: List<WatchProvider> = emptyList(),
    val rentBuy: List<WatchProvider> = emptyList()
)

data class UpcomingRelease(
    val id: Int,
    val title: String,
    val releaseDate: String,
    val poster: String,
    val rating: Double,
    val overview: String
)

data class AuthUser(
    val uid: String = "",
    val email: String = "",
    val displayName: String = "",
    val photoUrl: String = "",
    val idToken: String = "",
    val refreshToken: String = "",
    val expiresAt: Long = 0L
)

data class AppSettings(
    val accent: String = "gold",
    val lightMode: Boolean = false,
    val language: String = "en",
    val hapticsEnabled: Boolean = true,
    val refreshRateMode: String = "auto", // "auto", "90", "60"
    val notificationsEnabled: Boolean = true,
    val dailyReminderEnabled: Boolean = false,
    val viewMode: String = "GRID"
)

data class PersistedData(
    val vault: List<MovieItem> = emptyList(),
    val collections: List<MovieCollection> = emptyList(),
    val goals: List<WatchGoal> = emptyList(),
    val achievements: Map<String, Long> = emptyMap(),
    val watchHistory: Map<String, Int> = emptyMap(),
    val vaultUpdatedAt: Long = 0L,
    val lastUid: String? = null,
    val settings: AppSettings = AppSettings(),
    val authUser: AuthUser? = null
)

data class BackupPayload(
    val app: String = "CineVault",
    val version: String = "5.0",
    val exportedAt: String = "",
    val vault: List<MovieItem> = emptyList(),
    val collections: List<MovieCollection> = emptyList(),
    val goals: List<WatchGoal> = emptyList(),
    val achievements: Map<String, Long> = emptyMap(),
    val watchHistory: Map<String, Int> = emptyMap()
)

object CineVaultConfig {
    const val TMDB_API_URL = "https://cinevault-o4v1.onrender.com/api/tmdb"
    const val TMDB_BACKEND_ORIGIN = "https://cinevault-o4v1.onrender.com"
    const val FIREBASE_API_KEY = "AIzaSyBXbtBNAie8rAWEOYqJ6Ff5--F_2pZhXG4"
    const val FIREBASE_PROJECT_ID = "cinevault-bd449"
    const val FIREBASE_WEB_CLIENT_ID = "974050580946-qj69d9b74uls2olc7urqnv0kfbusse6r.apps.googleusercontent.com"
    const val GOOGLE_AUTH_BRIDGE_URL = "https://shashwat0213.github.io/CINEVAULT/auth-bridge.html"

    val ACHIEVEMENTS: List<AchievementDef> = listOf(
        AchievementDef("first_movie", "First Steps", "🎬", "Add your first movie") { v, _ -> v.isNotEmpty() },
        AchievementDef("first_watch", "Lights, Camera, Action", "🎥", "Mark first movie as watched") { v, _ -> v.count { it.status == "watched" } >= 1 },
        AchievementDef("ten_movies", "Getting Started", "📽️", "Add 10 titles") { v, _ -> v.size >= 10 },
        AchievementDef("fifty_movies", "Cinephile", "🎞️", "Add 50 titles") { v, _ -> v.size >= 50 },
        AchievementDef("hundred_movies", "Century Club", "💯", "Add 100 titles") { v, _ -> v.size >= 100 },
        AchievementDef("ten_watched", "Regular Viewer", "🍿", "Watch 10 titles") { v, _ -> v.count { it.status == "watched" } >= 10 },
        AchievementDef("fifty_watched", "Movie Buff", "🏅", "Watch 50 titles") { v, _ -> v.count { it.status == "watched" } >= 50 },
        AchievementDef("hundred_watched", "Legend", "👑", "Watch 100 titles") { v, _ -> v.count { it.status == "watched" } >= 100 },
        AchievementDef("first_favorite", "Love at First Sight", "❤️", "Favorite a title") { v, _ -> v.any { it.favorite } },
        AchievementDef("ten_favorites", "Heart Collector", "💖", "Favorite 10 titles") { v, _ -> v.count { it.favorite } >= 10 },
        AchievementDef("hundred_hours", "Marathon Runner", "⏱️", "Watch 100 hours") { v, _ ->
            v.filter { it.status == "watched" }.sumOf { if (it.runtime > 0) it.runtime else 120 } >= 6000
        },
        AchievementDef("five_star", "Perfectionist", "⭐", "Give a title 5 stars") { v, _ -> v.any { it.userRating == 5.0 } },
        AchievementDef("critic", "The Critic", "📝", "Rate 25 titles") { v, _ -> v.count { it.userRating > 0 } >= 25 },
        AchievementDef("collector", "Collection Curator", "📚", "Create a collection") { _, c -> c.isNotEmpty() },
        AchievementDef("reviewer", "The Reviewer", "✍️", "Add notes to 10 titles") { v, _ -> v.count { it.notes.isNotBlank() } >= 10 }
    )
}

data class ImportSummary(
    val validMovies: List<MovieItem>,
    val collections: List<MovieCollection>,
    val goals: List<WatchGoal>,
    val achievements: Map<String, Long>,
    val watchHistory: Map<String, Int>,
    val skippedCount: Int
)

data class WatchPlatformLink(
    val id: String,
    val name: String,
    val emoji: String,
    val searchUrlPrefix: String
) {
    companion object {
        val ALL = listOf(
            WatchPlatformLink("netflix", "Netflix", "🎬", "https://www.netflix.com/search?q="),
            WatchPlatformLink("prime", "Prime Video", "🎬", "https://www.primevideo.com/search?phrase="),
            WatchPlatformLink("hotstar", "JioHotstar", "🎬", "https://www.hotstar.com/in/search?q="),
            WatchPlatformLink("zee5", "ZEE5", "🎬", "https://www.zee5.com/search?q="),
            WatchPlatformLink("sonyliv", "Sony LIV", "🎬", "https://www.sonyliv.com/search?q="),
            WatchPlatformLink("youtube", "YouTube", "🆓", "https://www.youtube.com/results?search_query="),
            WatchPlatformLink("mxplayer", "MX Player", "🆓", "https://www.mxplayer.in/search?q="),
            WatchPlatformLink("archive", "Archive", "📚", "https://archive.org/search?query=")
        )
    }
}
