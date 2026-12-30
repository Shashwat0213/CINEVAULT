package com.cinevault.app.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cinevault.app.BuildConfig
import com.cinevault.app.data.AppSettings
import com.cinevault.app.data.AppUpdateInfo
import com.cinevault.app.data.AppUpdater
import com.cinevault.app.data.AuthUser
import com.cinevault.app.data.CineVaultConfig
import com.cinevault.app.data.CineVaultStore
import com.cinevault.app.data.CloudVaultSnapshot
import com.cinevault.app.data.Episode
import com.cinevault.app.data.FirebaseSyncClient
import com.cinevault.app.data.ImportSummary
import com.cinevault.app.data.MovieItem
import com.cinevault.app.data.MovieStatus
import com.cinevault.app.data.NetworkMonitor
import com.cinevault.app.data.PersistedData
import com.cinevault.app.data.SearchResultItem
import com.cinevault.app.data.SeasonInfo
import com.cinevault.app.data.ShareCardGenerator
import com.cinevault.app.data.TmdbClient
import com.cinevault.app.data.UpcomingRelease
import com.cinevault.app.data.WatchProvidersData
import com.cinevault.app.data.WatchReminderHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

enum class NavTab { HOME, SEARCH, WATCHLIST, SETTINGS }
enum class WatchlistFilter { ALL, WANT, WATCHING, WATCHED, FAVORITES }
enum class WatchlistSort { RECENT, RATING, YEAR, TITLE }

data class DetailExtras(
    val watchProviders: WatchProvidersData? = null,
    val seasons: List<SeasonInfo> = emptyList(),
    val selectedSeason: Int = 1,
    val loadingSeason: Boolean = false,
    val loadingExtras: Boolean = false
)

data class AppUiState(
    val activeTab: NavTab = NavTab.HOME,
    val vault: List<MovieItem> = emptyList(),
    val settings: AppSettings = AppSettings(),
    val authUser: AuthUser? = null,
    val cloudStatus: String = "Local",
    val isOnline: Boolean = true,

    // Home / Discover
    val trendingMovies: List<SearchResultItem> = emptyList(),
    val hindiMovies: List<SearchResultItem> = emptyList(),
    val indianSeries: List<SearchResultItem> = emptyList(),
    val specialShows: List<SearchResultItem> = emptyList(),
    val upcomingReleases: List<UpcomingRelease> = emptyList(),
    val isLoadingHome: Boolean = false,
    val homeError: String? = null,
    val lastHomeRefreshMs: Long = 0L,

    // Search
    val searchQuery: String = "",
    val searchFilter: String = "all", // "all", "movie", "tv"
    val searchResults: List<SearchResultItem> = emptyList(),
    val isSearching: Boolean = false,
    val searchError: String? = null,

    // Watchlist
    val watchlistFilter: WatchlistFilter = WatchlistFilter.ALL,
    val watchlistSort: WatchlistSort = WatchlistSort.RECENT,

    // Detail screen (either a saved Watchlist item OR a read-only previewMovie)
    val selectedMovieId: String? = null,
    val previewMovie: MovieItem? = null,
    val detailExtras: DetailExtras = DetailExtras(),

    // Dialogs
    val showAppGuide: Boolean = false,
    val showAuthDialog: Boolean = false,
    val authBusy: Boolean = false,
    val authMessage: String? = null,
    val authIsError: Boolean = false,
    val showManualAddDialog: Boolean = false,
    val pendingImport: ImportSummary? = null,

    // Updater
    val updateInfo: AppUpdateInfo? = null,
    val showUpdatePopup: Boolean = false,
    val isCheckingUpdate: Boolean = false,
    val isDownloadingUpdate: Boolean = false,
    val downloadProgress: Float = 0f,
    val downloadedUpdateFile: java.io.File? = null,
    val updateInstallError: String? = null,
    val updateStatusMessage: String? = null,

    // Feedback
    val toastMessage: String? = null,
    val isSharingCard: Boolean = false
)

class CineVaultViewModel(app: Application) : AndroidViewModel(app) {
    private val store = CineVaultStore(app)
    private val tmdb = TmdbClient()
    private val firebase = FirebaseSyncClient()
    val updater = AppUpdater(app)
    private val authPrefs = app.getSharedPreferences("cinevault_auth_prefs", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(AppUiState())
    val state: StateFlow<AppUiState> = _state.asStateFlow()

    private var searchJob: Job? = null
    private var cloudSaveJob: Job? = null
    private var vaultUpdatedAt: Long = 0L
    private var lastUid: String? = null

    init {
        WatchReminderHelper.ensureChannels(app)
        val seenGuide = authPrefs.getBoolean("has_seen_guide_v41", false)
        _state.update { it.copy(showAppGuide = !seenGuide) }
        viewModelScope.launch {
            val loaded = store.load()
            vaultUpdatedAt = loaded.vaultUpdatedAt
            lastUid = loaded.lastUid
            _state.update {
                it.copy(
                    vault = loaded.vault,
                    settings = loaded.settings,
                    authUser = loaded.authUser,
                    cloudStatus = if (loaded.authUser != null) "Synced" else "Local"
                )
            }
            WatchReminderHelper.setDailyReminder(app, loaded.settings.dailyReminderEnabled)
            if (loaded.authUser != null) {
                syncFromCloud()
            }
        }

        observeNetwork()
        loadHomeData()
        checkForUpdates(silent = true)
    }

    fun openAppGuide() {
        _state.update { it.copy(showAppGuide = true) }
    }

    fun dismissAppGuide() {
        authPrefs.edit().putBoolean("has_seen_guide_v41", true).apply()
        _state.update { it.copy(showAppGuide = false) }
    }

    private fun observeNetwork() {
        viewModelScope.launch {
            NetworkMonitor.observeOnline(getApplication()).collect { online ->
                _state.update { it.copy(isOnline = online) }
                if (online && _state.value.trendingMovies.isEmpty()) {
                    loadHomeData()
                }
            }
        }
    }

    // ---- Navigation ----
    fun selectTab(tab: NavTab) {
        _state.update { it.copy(activeTab = tab, selectedMovieId = null, previewMovie = null) }
    }

    fun openDetail(movieId: String) {
        val movie = _state.value.vault.find { it.id == movieId } ?: return
        _state.update { it.copy(selectedMovieId = movieId, previewMovie = null, detailExtras = DetailExtras(loadingExtras = true)) }
        fetchDetailExtras(movie)
    }

    fun openPreview(result: SearchResultItem) {
        val existing = _state.value.vault.find {
            (result.tmdbId != null && it.tmdbId == result.tmdbId && it.isSeries == result.isSeries) ||
                (it.title.equals(result.title, ignoreCase = true) && it.year == result.year)
        }
        if (existing != null) {
            openDetail(existing.id)
            return
        }
        val preview = MovieItem(
            id = "preview-${result.type}-${result.tmdbId ?: result.sourceId}",
            sourceId = result.sourceId,
            tmdbId = result.tmdbId,
            type = if (result.isSeries) "series" else "movie",
            title = result.title,
            year = result.year,
            releaseDate = result.releaseDate,
            poster = result.poster,
            backdrop = result.backdrop,
            overview = result.overview,
            tmdbRating = result.rating,
            genre = result.genre,
            runtime = result.runtime,
            trailerUrl = result.trailerUrl,
            status = "want"
        )
        _state.update {
            it.copy(
                selectedMovieId = null,
                previewMovie = preview,
                detailExtras = DetailExtras(loadingExtras = true)
            )
        }
        fetchPreviewExtras(preview)
    }

    fun addPreviewToWatchlist(status: MovieStatus = MovieStatus.WANT) {
        val preview = _state.value.previewMovie ?: return
        val newId = UUID.randomUUID().toString()
        val savedItem = preview.copy(
            id = newId,
            status = status.key,
            addedAt = System.currentTimeMillis(),
            watchedAt = if (status == MovieStatus.WATCHED) System.currentTimeMillis() else null
        )
        mutateVault { listOf(savedItem) + it }
        _state.update { it.copy(selectedMovieId = newId, previewMovie = null) }
        showToast("Added \"${savedItem.title}\" to Watchlist")
    }

    private fun fetchPreviewExtras(preview: MovieItem) {
        val tmdbId = preview.tmdbId ?: run {
            _state.update { it.copy(detailExtras = DetailExtras(loadingExtras = false)) }
            return
        }
        viewModelScope.launch {
            val prov = runCatching { tmdb.fetchWatchProviders(tmdbId, preview.isSeries) }.getOrNull()
            val extra = runCatching { tmdb.fetchDetails(tmdbId, preview.isSeries) }.getOrNull()
            _state.update { s ->
                val cur = s.previewMovie
                val updatedPreview = if (cur != null && cur.id == preview.id && extra != null) {
                    cur.copy(
                        runtime = if (extra.runtime > 0) extra.runtime else cur.runtime,
                        genre = extra.genre.ifBlank { cur.genre },
                        overview = extra.overview.ifBlank { cur.overview },
                        tmdbRating = if (extra.tmdbRating > 0) extra.tmdbRating else cur.tmdbRating,
                        trailerUrl = extra.trailerUrl.ifBlank { cur.trailerUrl },
                        cast = extra.cast.ifEmpty { cur.cast },
                        director = extra.director.ifBlank { cur.director },
                        totalEpisodes = if (extra.totalEpisodes > 0) extra.totalEpisodes else cur.totalEpisodes,
                        totalSeasons = if (extra.totalSeasons > 0) extra.totalSeasons else cur.totalSeasons,
                        seasons = extra.seasons.ifEmpty { cur.seasons }
                    )
                } else cur
                s.copy(
                    previewMovie = updatedPreview,
                    detailExtras = DetailExtras(
                        watchProviders = prov,
                        seasons = extra?.seasons.orEmpty(),
                        loadingExtras = false
                    )
                )
            }
        }
    }

    fun closeDetail() {
        _state.update { it.copy(selectedMovieId = null, previewMovie = null, detailExtras = DetailExtras()) }
    }

    // ---- Home / Discovery ----
    fun refreshHomeIfStale() {
        val ageMs = System.currentTimeMillis() - _state.value.lastHomeRefreshMs
        if (ageMs > 15 * 60 * 1000L || _state.value.trendingMovies.isEmpty()) {
            loadHomeData(forceRefresh = true)
        }
    }

    fun loadHomeData(forceRefresh: Boolean = false) {
        if (_state.value.isLoadingHome) return
        viewModelScope.launch {
            if (forceRefresh) tmdb.clearCache()
            _state.update { it.copy(isLoadingHome = true, homeError = null) }
            coroutineScope {
                val trendJob = async { runCatching { tmdb.fetchTrending() }.getOrDefault(emptyList()) }
                val hindiJob = async { runCatching { tmdb.fetchLatestHindiMovies() }.getOrDefault(emptyList()) }
                val seriesJob = async { runCatching { tmdb.fetchIndianWebSeries() }.getOrDefault(emptyList()) }
                val specialJob = async { runCatching { tmdb.fetchSpecialShows() }.getOrDefault(emptyList()) }
                val upJob = async { runCatching { tmdb.fetchUpcomingReleases() }.getOrDefault(emptyList()) }
                val trend = trendJob.await()
                val hindi = hindiJob.await()
                val series = seriesJob.await()
                val special = specialJob.await()
                val up = upJob.await()
                _state.update {
                    it.copy(
                        trendingMovies = trend.ifEmpty { it.trendingMovies },
                        hindiMovies = hindi.ifEmpty { it.hindiMovies },
                        indianSeries = series.ifEmpty { it.indianSeries },
                        specialShows = special.ifEmpty { it.specialShows },
                        upcomingReleases = up.ifEmpty { it.upcomingReleases },
                        isLoadingHome = false,
                        lastHomeRefreshMs = System.currentTimeMillis(),
                        homeError = if (trend.isEmpty() && hindi.isEmpty() && it.trendingMovies.isEmpty()) {
                            "Could not load latest movies. Check your connection."
                        } else null
                    )
                }
            }
        }
    }

    // ---- Search ----
    fun onSearchQueryChange(query: String) {
        _state.update { it.copy(searchQuery = query, searchError = null) }
        searchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            _state.update { it.copy(searchResults = emptyList(), isSearching = false) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(320L)
            _state.update { it.copy(isSearching = true, searchError = null) }
            val results = tmdb.searchMovies(trimmed)
            if (results != null) {
                _state.update { it.copy(searchResults = results, isSearching = false) }
            } else {
                _state.update { it.copy(isSearching = false, searchError = "Search failed. Please retry.") }
            }
        }
    }

    fun setSearchFilter(filter: String) {
        _state.update { it.copy(searchFilter = filter) }
    }

    fun addFromSearch(result: SearchResultItem, openAfter: Boolean = false) {
        val existing = _state.value.vault.find {
            (result.tmdbId != null && it.tmdbId == result.tmdbId && it.isSeries == result.isSeries) ||
                (it.title.equals(result.title, ignoreCase = true) && it.year == result.year)
        }
        if (existing != null) {
            showToast("Already in your Watchlist")
            if (openAfter) openDetail(existing.id)
            return
        }

        val id = UUID.randomUUID().toString()
        val newItem = MovieItem(
            id = id,
            sourceId = result.sourceId,
            tmdbId = result.tmdbId,
            type = if (result.isSeries) "series" else "movie",
            title = result.title,
            year = result.year,
            releaseDate = result.releaseDate,
            poster = result.poster,
            backdrop = result.backdrop,
            overview = result.overview,
            tmdbRating = result.rating,
            genre = result.genre,
            runtime = result.runtime,
            trailerUrl = result.trailerUrl,
            status = "want",
            addedAt = System.currentTimeMillis()
        )
        mutateVault { listOf(newItem) + it }
        showToast("Added \"${result.title}\"")
        if (openAfter) openDetail(id)

        if (result.tmdbId != null) {
            viewModelScope.launch {
                val extra = tmdb.fetchDetails(result.tmdbId, result.isSeries) ?: return@launch
                mutateVault(scheduleSync = true) { list ->
                    list.map { item ->
                        if (item.id != id) item
                        else item.copy(
                            runtime = if (extra.runtime > 0) extra.runtime else item.runtime,
                            genre = extra.genre.ifBlank { item.genre },
                            overview = extra.overview.ifBlank { item.overview },
                            tmdbRating = if (extra.tmdbRating > 0) extra.tmdbRating else item.tmdbRating,
                            trailerUrl = extra.trailerUrl.ifBlank { item.trailerUrl },
                            cast = extra.cast.ifEmpty { item.cast },
                            director = extra.director.ifBlank { item.director },
                            releaseDate = extra.releaseDate.ifBlank { item.releaseDate },
                            totalEpisodes = if (extra.totalEpisodes > 0) extra.totalEpisodes else item.totalEpisodes,
                            totalSeasons = if (extra.totalSeasons > 0) extra.totalSeasons else item.totalSeasons,
                            seasons = extra.seasons.ifEmpty { item.seasons }
                        )
                    }
                }
                if (_state.value.selectedMovieId == id) {
                    _state.update { s ->
                        s.copy(detailExtras = s.detailExtras.copy(seasons = extra.seasons))
                    }
                }
            }
        }
    }

    fun addManual(title: String, year: String, type: String, genre: String, notes: String) {
        val clean = title.trim()
        if (clean.isBlank()) return
        val item = MovieItem(
            id = UUID.randomUUID().toString(),
            type = type,
            title = clean,
            year = year.trim().ifBlank { "—" },
            genre = genre.trim(),
            notes = notes.trim(),
            status = "want",
            addedAt = System.currentTimeMillis()
        )
        mutateVault { listOf(item) + it }
        _state.update { it.copy(showManualAddDialog = false) }
        showToast("Added \"$clean\"")
    }

    fun setShowManualAdd(show: Boolean) {
        _state.update { it.copy(showManualAddDialog = show) }
    }

    fun pickRandomMovie() {
        val pool = _state.value.vault.filter { it.status == "want" }.ifEmpty { _state.value.vault }
        val chosen = pool.randomOrNull()
        if (chosen == null) {
            showToast("Add a few movies first!")
            selectTab(NavTab.SEARCH)
        } else {
            showToast("Tonight's pick: ${chosen.title}")
            openDetail(chosen.id)
        }
    }

    // ---- Watchlist Filters & Updates ----
    fun setWatchlistFilter(filter: WatchlistFilter) {
        _state.update { it.copy(watchlistFilter = filter) }
    }

    fun setWatchlistSort(sort: WatchlistSort) {
        _state.update { it.copy(watchlistSort = sort) }
    }

    fun toggleViewMode() {
        val next = if (_state.value.settings.viewMode == "GRID") "LIST" else "GRID"
        updateSettings { it.copy(viewMode = next) }
    }

    fun updateStatus(movieId: String, status: MovieStatus) {
        val now = System.currentTimeMillis()
        mutateVault { list ->
            list.map { item ->
                if (item.id != movieId) item
                else item.copy(
                    status = status.key,
                    watchedAt = if (status == MovieStatus.WATCHED) now else item.watchedAt
                )
            }
        }
    }

    fun toggleFavorite(movieId: String) {
        mutateVault { list ->
            list.map { if (it.id == movieId) it.copy(favorite = !it.favorite) else it }
        }
    }

    fun updateRating(movieId: String, rating: Double) {
        mutateVault { list ->
            list.map { if (it.id == movieId) it.copy(userRating = rating) else it }
        }
    }

    fun updateNotes(movieId: String, notes: String) {
        mutateVault { list ->
            list.map { if (it.id == movieId) it.copy(notes = notes) else it }
        }
    }

    fun deleteMovie(movieId: String) {
        mutateVault { list -> list.filterNot { it.id == movieId } }
        if (_state.value.selectedMovieId == movieId) closeDetail()
        showToast("Removed from Watchlist")
    }

    fun incrementEpisode(movieId: String) {
        val movie = _state.value.vault.find { it.id == movieId } ?: return
        val next = movie.episodes.firstOrNull { !it.watched }
        if (next != null) {
            toggleEpisode(movieId, next.season ?: 1, next.number)
        } else {
            openDetail(movieId)
        }
    }

    fun toggleEpisode(movieId: String, season: Int, episodeNumber: Int) {
        mutateVault { list ->
            list.map { item ->
                if (item.id != movieId) item
                else {
                    val updated = item.episodes.map { ep ->
                        if ((ep.season ?: 1) == season && ep.number == episodeNumber) {
                            ep.copy(
                                watched = !ep.watched,
                                watchedAt = if (!ep.watched) System.currentTimeMillis() else null
                            )
                        } else ep
                    }
                    val anyWatched = updated.any { it.watched }
                    val allWatched = updated.isNotEmpty() && updated.all { it.watched }
                    item.copy(
                        episodes = updated,
                        status = when {
                            allWatched -> "watched"
                            anyWatched && item.status == "want" -> "watching"
                            else -> item.status
                        },
                        watchedAt = if (allWatched) System.currentTimeMillis() else item.watchedAt
                    )
                }
            }
        }
    }

    fun markSeasonWatched(movieId: String, season: Int, watched: Boolean) {
        mutateVault { list ->
            list.map { item ->
                if (item.id != movieId) item
                else {
                    val now = System.currentTimeMillis()
                    val updated = item.episodes.map { ep ->
                        if ((ep.season ?: 1) == season) {
                            ep.copy(watched = watched, watchedAt = if (watched) now else null)
                        } else ep
                    }
                    item.copy(
                        episodes = updated,
                        status = if (watched && item.status == "want") "watching" else item.status
                    )
                }
            }
        }
    }

    private fun fetchDetailExtras(movie: MovieItem) {
        val tmdbId = movie.tmdbId ?: run {
            _state.update { it.copy(detailExtras = DetailExtras(loadingExtras = false)) }
            return
        }
        viewModelScope.launch {
            val prov = runCatching { tmdb.fetchWatchProviders(tmdbId, movie.isSeries) }.getOrNull()
            val extra = runCatching { tmdb.fetchDetails(tmdbId, movie.isSeries) }.getOrNull()
            if (extra != null) {
                mutateVault(scheduleSync = false) { list ->
                    list.map { item ->
                        if (item.id != movie.id) item
                        else item.copy(
                            runtime = if (extra.runtime > 0) extra.runtime else item.runtime,
                            genre = extra.genre.ifBlank { item.genre },
                            overview = extra.overview.ifBlank { item.overview },
                            tmdbRating = if (extra.tmdbRating > 0) extra.tmdbRating else item.tmdbRating,
                            trailerUrl = extra.trailerUrl.ifBlank { item.trailerUrl },
                            cast = extra.cast.ifEmpty { item.cast },
                            director = extra.director.ifBlank { item.director },
                            totalEpisodes = if (extra.totalEpisodes > 0) extra.totalEpisodes else item.totalEpisodes,
                            totalSeasons = if (extra.totalSeasons > 0) extra.totalSeasons else item.totalSeasons,
                            seasons = extra.seasons.ifEmpty { item.seasons }
                        )
                    }
                }
            }
            val seasons = extra?.seasons?.ifEmpty { movie.seasons } ?: movie.seasons
            val firstSeason = seasons.firstOrNull { it.number > 0 }?.number ?: 1
            _state.update {
                it.copy(
                    detailExtras = it.detailExtras.copy(
                        watchProviders = prov,
                        seasons = seasons,
                        selectedSeason = firstSeason,
                        loadingExtras = false
                    )
                )
            }
            if (movie.isSeries && seasons.isNotEmpty() && movie.episodes.none { (it.season ?: 1) == firstSeason }) {
                loadSeasonEpisodes(movie.id, tmdbId, firstSeason)
            }
        }
    }

    fun selectSeason(movieId: String, seasonNumber: Int) {
        val movie = _state.value.vault.find { it.id == movieId } ?: return
        _state.update { it.copy(detailExtras = it.detailExtras.copy(selectedSeason = seasonNumber)) }
        val tmdbId = movie.tmdbId ?: return
        if (movie.episodes.none { (it.season ?: 1) == seasonNumber }) {
            loadSeasonEpisodes(movieId, tmdbId, seasonNumber)
        }
    }

    private fun loadSeasonEpisodes(movieId: String, tmdbId: Int, seasonNumber: Int) {
        viewModelScope.launch {
            _state.update { it.copy(detailExtras = it.detailExtras.copy(loadingSeason = true)) }
            val fetched = runCatching { tmdb.fetchSeasonEpisodes(tmdbId, seasonNumber) }.getOrDefault(emptyList())
            if (fetched.isNotEmpty()) {
                mutateVault(scheduleSync = false) { list ->
                    list.map { item ->
                        if (item.id != movieId) item
                        else {
                            val existingKeys = item.episodes.map { "${it.season ?: 1}-${it.number}" }.toSet()
                            val toAdd = fetched.filterNot { "${it.season ?: 1}-${it.number}" in existingKeys }
                            val merged = (item.episodes + toAdd)
                                .sortedWith(compareBy<Episode> { it.season ?: 1 }.thenBy { it.number })
                            item.copy(episodes = merged)
                        }
                    }
                }
            }
            _state.update { it.copy(detailExtras = it.detailExtras.copy(loadingSeason = false)) }
        }
    }

    // ---- Rich Share (PNG Preview Image + Website Link) ----
    fun shareMovieCard(movie: MovieItem) {
        if (_state.value.isSharingCard) return
        viewModelScope.launch {
            _state.update { it.copy(isSharingCard = true) }
            showToast("Preparing share card…")
            ShareCardGenerator.shareMovieWithPreview(getApplication(), movie)
            _state.update { it.copy(isSharingCard = false) }
        }
    }

    fun shareVaultSummaryCard() {
        if (_state.value.isSharingCard) return
        val vault = _state.value.vault
        val watched = vault.filter { it.status == "watched" }
        val totalHours = watched.sumOf { if (it.runtime > 0) it.runtime else 110 } / 60
        val rated = vault.filter { it.userRating > 0 }
        val avgRating = if (rated.isNotEmpty()) rated.map { it.userRating }.average() else 0.0
        val topGenre = vault.flatMap { it.genreList }
            .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: "—"
        val name = _state.value.authUser?.displayName?.ifBlank { "Movie Lover" } ?: "Movie Lover"

        viewModelScope.launch {
            _state.update { it.copy(isSharingCard = true) }
            showToast("Preparing summary card…")
            ShareCardGenerator.shareVaultWithPreview(
                getApplication(), name, vault.size, watched.size, totalHours, avgRating, topGenre
            )
            _state.update { it.copy(isSharingCard = false) }
        }
    }

    fun shareAppWebsite() {
        ShareCardGenerator.shareWebsiteLink(getApplication())
    }

    // ---- Settings ----
    fun setThemeMode(mode: String) = updateSettings { it.copy(themeMode = mode) }
    fun setRefreshRateMode(mode: String) = updateSettings { it.copy(refreshRateMode = mode) }
    fun toggleNotifications(enabled: Boolean) = updateSettings { it.copy(notificationsEnabled = enabled) }

    fun toggleDailyReminder(enabled: Boolean) {
        updateSettings { it.copy(dailyReminderEnabled = enabled) }
        WatchReminderHelper.setDailyReminder(getApplication(), enabled)
        showToast(if (enabled) "Daily 8:30 PM reminder on" else "Daily reminder off")
    }

    fun toggleHaptics(enabled: Boolean) = updateSettings { it.copy(hapticsEnabled = enabled) }

    fun scheduleTonightReminder(title: String) {
        WatchReminderHelper.scheduleTonightReminder(getApplication(), title)
        showToast("Reminder set for tonight (8:30 PM)")
    }

    private fun updateSettings(transform: (AppSettings) -> AppSettings) {
        _state.update { it.copy(settings = transform(it.settings)) }
        persistAsync()
    }

    // ---- Auth & Firebase Cloud Sync ----
    fun setShowAuthDialog(show: Boolean) {
        _state.update { it.copy(showAuthDialog = show, authMessage = null, authIsError = false) }
    }

    fun setAuthBusy(busy: Boolean, message: String? = null) {
        _state.update { it.copy(authBusy = busy, authMessage = message, authIsError = false) }
    }

    fun setAuthError(message: String, isError: Boolean = true) {
        _state.update { it.copy(authBusy = false, authMessage = message, authIsError = isError) }
    }

    fun signInWithNativeGoogleIdToken(idToken: String) {
        viewModelScope.launch {
            _state.update { it.copy(authBusy = true, authMessage = "Signing in with Google…", authIsError = false) }
            firebase.signInWithGoogle(idToken, null)
                .onSuccess { user -> onAuthSuccess(user) }
                .onFailure { err ->
                    _state.update {
                        it.copy(authBusy = false, authMessage = err.message ?: "Google Sign-In failed", authIsError = true)
                    }
                }
        }
    }

    fun buildGoogleAuthUrl(): String {
        val nonce = UUID.randomUUID().toString()
        authPrefs.edit().putString("pending_google_state", nonce).apply()
        return "${CineVaultConfig.GOOGLE_AUTH_BRIDGE_URL}?state=${Uri.encode(nonce)}"
    }

    fun handleGoogleOAuthCallback(uri: Uri) {
        if (uri.getQueryParameter("cancelled") == "1") {
            authPrefs.edit().remove("pending_google_state").apply()
            _state.update { it.copy(authBusy = false, authMessage = "Google Sign-In cancelled", authIsError = false) }
            return
        }
        val frag = parseFragment(uri.fragment.orEmpty())
        val idToken = frag["id_token"].orEmpty().ifBlank { uri.getQueryParameter("id_token").orEmpty() }
        val accessToken = frag["access_token"].orEmpty().ifBlank { uri.getQueryParameter("access_token").orEmpty() }
        val returnedState = frag["state"].orEmpty().ifBlank { uri.getQueryParameter("state").orEmpty() }
        val expected = authPrefs.getString("pending_google_state", "").orEmpty()
        authPrefs.edit().remove("pending_google_state").apply()

        if (expected.isNotBlank() && returnedState != expected) {
            _state.update { it.copy(authBusy = false, authMessage = "Sign-In session expired. Try again.", authIsError = true) }
            return
        }
        if (idToken.isBlank() && accessToken.isBlank()) {
            _state.update { it.copy(authBusy = false, authMessage = "No Google token returned. Try again.", authIsError = true) }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(authBusy = true, authMessage = "Signing in…", authIsError = false) }
            firebase.signInWithGoogle(idToken.ifBlank { null }, accessToken.ifBlank { null })
                .onSuccess { user -> onAuthSuccess(user) }
                .onFailure { err ->
                    _state.update {
                        it.copy(authBusy = false, authMessage = err.message ?: "Google Sign-In failed", authIsError = true)
                    }
                }
        }
    }

    fun signInWithEmail(email: String, password: String) {
        viewModelScope.launch {
            _state.update { it.copy(authBusy = true, authMessage = null, authIsError = false) }
            firebase.signIn(email.trim(), password)
                .onSuccess { onAuthSuccess(it) }
                .onFailure { err ->
                    _state.update { it.copy(authBusy = false, authMessage = err.message, authIsError = true) }
                }
        }
    }

    fun signUpWithEmail(name: String, email: String, password: String) {
        viewModelScope.launch {
            _state.update { it.copy(authBusy = true, authMessage = null, authIsError = false) }
            firebase.signUp(name.trim(), email.trim(), password)
                .onSuccess { onAuthSuccess(it) }
                .onFailure { err ->
                    _state.update { it.copy(authBusy = false, authMessage = err.message, authIsError = true) }
                }
        }
    }

    fun sendPasswordReset(email: String) {
        if (email.isBlank()) {
            _state.update { it.copy(authMessage = "Enter your email first", authIsError = true) }
            return
        }
        viewModelScope.launch {
            firebase.sendPasswordReset(email.trim())
                .onSuccess { _state.update { it.copy(authMessage = "Reset email sent! Check your inbox.", authIsError = false) } }
                .onFailure { err -> _state.update { it.copy(authMessage = err.message, authIsError = true) } }
        }
    }

    private fun onAuthSuccess(user: AuthUser) {
        if (!lastUid.isNullOrBlank() && lastUid != user.uid) {
            _state.update { it.copy(vault = emptyList()) }
            vaultUpdatedAt = 0L
        }
        lastUid = user.uid
        _state.update {
            it.copy(
                authUser = user,
                authBusy = false,
                showAuthDialog = false,
                authMessage = null,
                cloudStatus = "Syncing…"
            )
        }
        persistAsync()
        showToast("Signed in as ${user.displayName.ifBlank { user.email }}")
        syncFromCloud()
    }

    fun logout() {
        cloudSaveJob?.cancel()
        lastUid = null
        vaultUpdatedAt = 0L
        _state.update { it.copy(authUser = null, cloudStatus = "Local") }
        persistAsync()
        showToast("Signed out")
    }

    fun syncFromCloud() {
        val user = _state.value.authUser ?: return
        viewModelScope.launch {
            _state.update { it.copy(cloudStatus = "Syncing…") }
            val activeUser = refreshIfNeeded(user) ?: run {
                _state.update { it.copy(cloudStatus = "Sign in again") }
                return@launch
            }
            val result = firebase.loadCloudVault(activeUser)
            result.onSuccess { cloud ->
                if (cloud != null) {
                    val cloudTs = cloud.effectiveUpdatedAt
                    if (cloudTs >= vaultUpdatedAt || _state.value.vault.isEmpty()) {
                        vaultUpdatedAt = cloudTs
                        _state.update { it.copy(vault = cloud.movies, cloudStatus = "Synced") }
                        persistAsync()
                    } else {
                        pushCloudNow()
                    }
                } else {
                    pushCloudNow()
                }
            }.onFailure {
                _state.update { it.copy(cloudStatus = "Offline") }
            }
        }
    }

    private fun scheduleCloudSave() {
        if (_state.value.authUser == null) return
        cloudSaveJob?.cancel()
        cloudSaveJob = viewModelScope.launch {
            delay(1200L)
            pushCloudNow()
        }
    }

    private suspend fun pushCloudNow() {
        val user = _state.value.authUser ?: return
        _state.update { it.copy(cloudStatus = "Saving…") }
        val activeUser = refreshIfNeeded(user) ?: return
        val now = System.currentTimeMillis()
        vaultUpdatedAt = now
        val snapshot = CloudVaultSnapshot(
            movies = _state.value.vault,
            collections = emptyList(),
            goals = emptyList(),
            achievements = emptyMap(),
            watchHistory = emptyMap(),
            clientUpdatedAt = now
        )
        val result = firebase.saveCloudVault(activeUser, snapshot)
        _state.update { it.copy(cloudStatus = if (result.isSuccess) "Synced" else "Sync failed") }
        persistAsync()
    }

    private suspend fun refreshIfNeeded(user: AuthUser): AuthUser? {
        return firebase.refreshTokenIfNeeded(user).getOrNull()?.also { refreshed ->
            if (refreshed != user) {
                _state.update { it.copy(authUser = refreshed) }
                persistAsync()
            }
        }
    }

    // ---- Backup & Restore ----
    fun buildExportJson(): String {
        return store.exportBackupJson(currentPersistedData())
    }

    fun prepareImport(rawJson: String) {
        store.parseBackupJson(rawJson)
            .onSuccess { summary ->
                if (summary.validMovies.isEmpty()) showToast("No valid titles found in backup")
                else _state.update { it.copy(pendingImport = summary) }
            }
            .onFailure {
                showToast("Invalid backup file")
            }
    }

    fun dismissImport() {
        _state.update { it.copy(pendingImport = null) }
    }

    fun applyImport(replace: Boolean) {
        val imp = _state.value.pendingImport ?: return
        mutateVault { current ->
            if (replace) imp.validMovies
            else {
                val keys = current.map { "${it.title.lowercase()}-${it.year}" }.toSet()
                val added = imp.validMovies.filterNot { "${it.title.lowercase()}-${it.year}" in keys }
                added + current
            }
        }
        _state.update { it.copy(pendingImport = null) }
        showToast(if (replace) "Vault restored (${imp.validMovies.size} titles)" else "Backup merged!")
    }

    // ---- In-App Updates ----
    fun checkForUpdates(silent: Boolean = false) {
        if (_state.value.isCheckingUpdate) return
        viewModelScope.launch {
            _state.update {
                it.copy(
                    isCheckingUpdate = true,
                    updateInstallError = null,
                    updateStatusMessage = if (!silent) "Checking GitHub Releases…" else it.updateStatusMessage
                )
            }
            updater.checkForUpdates()
                .onSuccess { info ->
                    val cachedApk = if (info.isUpdateAvailable) updater.getExistingDownloadedApk(info.latestVersion) else null
                    _state.update {
                        it.copy(
                            updateInfo = info,
                            isCheckingUpdate = false,
                            downloadedUpdateFile = cachedApk,
                            showUpdatePopup = info.isUpdateAvailable,
                            updateStatusMessage = when {
                                cachedApk != null -> "v${info.latestVersion} downloaded — tap Install!"
                                info.isUpdateAvailable -> "New update v${info.latestVersion} available!"
                                else -> "You're up to date (v${BuildConfig.VERSION_NAME})"
                            }
                        )
                    }
                    if (info.isUpdateAvailable && _state.value.settings.notificationsEnabled) {
                        WatchReminderHelper.showNotification(
                            getApplication(),
                            "🚀 CineVault v${info.latestVersion} Available",
                            "Tap to open CineVault and install the latest update.",
                            WatchReminderHelper.CHANNEL_UPDATES
                        )
                    } else if (!silent && !info.isUpdateAvailable) {
                        showToast("You're up to date (v${BuildConfig.VERSION_NAME})")
                    }
                }
                .onFailure { err ->
                    _state.update {
                        it.copy(
                            isCheckingUpdate = false,
                            updateStatusMessage = err.message ?: "Could not check updates"
                        )
                    }
                    if (!silent) showToast("Could not check updates")
                }
        }
    }

    fun openUpdatePopup() { _state.update { it.copy(showUpdatePopup = true, updateInstallError = null) } }
    fun dismissUpdatePopup() { _state.update { it.copy(showUpdatePopup = false) } }

    fun setUpdateInstallError(msg: String?) {
        _state.update { it.copy(updateInstallError = msg) }
    }

    fun startUpdateDownload(
        onNeedPermission: () -> Unit,
        onReadyToInstall: (java.io.File) -> Unit
    ) {
        val info = _state.value.updateInfo ?: return
        val existing = _state.value.downloadedUpdateFile ?: updater.getExistingDownloadedApk(info.latestVersion)
        if (existing != null) {
            _state.update { it.copy(downloadedUpdateFile = existing, updateInstallError = null) }
            if (!updater.canRequestPackageInstalls()) {
                onNeedPermission()
            } else {
                onReadyToInstall(existing)
            }
            return
        }
        if (info.downloadUrl.isBlank()) {
            _state.update { it.copy(updateInstallError = "APK link missing on release. Tap Release Notes to download.") }
            return
        }
        viewModelScope.launch {
            _state.update {
                it.copy(
                    isDownloadingUpdate = true,
                    downloadProgress = 0f,
                    updateInstallError = null
                )
            }
            updater.downloadApk(info.downloadUrl, info.latestVersion, info.apkSizeBytes) { p ->
                _state.update { it.copy(downloadProgress = p) }
            }.onSuccess { file ->
                _state.update {
                    it.copy(
                        isDownloadingUpdate = false,
                        downloadedUpdateFile = file,
                        updateStatusMessage = "v${info.latestVersion} ready — tap Install!"
                    )
                }
                if (!updater.canRequestPackageInstalls()) {
                    onNeedPermission()
                } else {
                    onReadyToInstall(file)
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isDownloadingUpdate = false,
                        updateInstallError = err.message ?: "Download failed. Please retry."
                    )
                }
            }
        }
    }

    // ---- Helpers ----
    fun showToast(msg: String) { _state.update { it.copy(toastMessage = msg) } }
    fun clearToast() { _state.update { it.copy(toastMessage = null) } }

    private fun mutateVault(scheduleSync: Boolean = true, transform: (List<MovieItem>) -> List<MovieItem>) {
        vaultUpdatedAt = System.currentTimeMillis()
        _state.update { it.copy(vault = transform(it.vault)) }
        persistAsync()
        if (scheduleSync) scheduleCloudSave()
    }

    private fun currentPersistedData(): PersistedData {
        val s = _state.value
        return PersistedData(
            vault = s.vault,
            collections = emptyList(),
            goals = emptyList(),
            achievements = emptyMap(),
            watchHistory = emptyMap(),
            vaultUpdatedAt = vaultUpdatedAt,
            lastUid = lastUid,
            settings = s.settings,
            authUser = s.authUser
        )
    }

    private fun persistAsync() {
        val snapshot = currentPersistedData()
        viewModelScope.launch {
            store.save(snapshot)
        }
    }

    private fun parseFragment(fragment: String): Map<String, String> {
        if (fragment.isBlank()) return emptyMap()
        return fragment.split("&").mapNotNull { part ->
            val i = part.indexOf('=')
            if (i <= 0) null else Uri.decode(part.substring(0, i)) to Uri.decode(part.substring(i + 1))
        }.toMap()
    }
}
