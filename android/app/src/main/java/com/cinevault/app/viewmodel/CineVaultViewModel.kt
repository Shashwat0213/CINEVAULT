package com.cinevault.app.viewmodel

import android.app.Application
import android.media.AudioManager
import android.media.ToneGenerator
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cinevault.app.data.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale
import java.util.UUID

data class CollectionFilter(val name: String, val ids: Set<String>)

data class ToastMessage(
    val id: Long = System.nanoTime(),
    val text: String,
    val isError: Boolean = false,
    val undoAction: (() -> Unit)? = null
)

data class VaultUiState(
    val loaded: Boolean = false,
    val vault: List<MovieItem> = emptyList(),
    val collections: List<MovieCollection> = emptyList(),
    val goals: List<WatchGoal> = emptyList(),
    val achievements: Map<String, Long> = emptyMap(),
    val watchHistory: Map<String, Int> = emptyMap(),
    val settings: AppSettings = AppSettings(),
    val authUser: AuthUser? = null,
    val syncStatus: String = "Local mode",
    val isSyncing: Boolean = false,
    val tmdbStatus: TmdbStatus = TmdbStatus.UNKNOWN,
    // Search
    val searchQuery: String = "",
    val searchTypeFilter: String = "all", // all, movie, series
    val isSearching: Boolean = false,
    val searchResults: List<SearchResultItem> = emptyList(),
    val searchAttempted: Boolean = false,
    val addingSourceIds: Set<String> = emptySet(),
    // Upcoming
    val upcomingReleases: List<UpcomingRelease> = emptyList(),
    val isLoadingUpcoming: Boolean = false,
    // Vault filters
    val vaultFilter: String = "all",
    val vaultGenreFilter: String = "",
    val vaultQuery: String = "",
    val sortOption: SortOption = SortOption.RECENT,
    val collectionFilter: CollectionFilter? = null,
    val viewMode: VaultViewMode = VaultViewMode.GRID,
    // Detail live fetches
    val watchProviders: Map<String, WatchProvidersData> = emptyMap(),
    val loadingProvidersFor: Set<String> = emptySet(),
    val similarItems: Map<String, List<SearchResultItem>> = emptyMap(),
    // Auth feedback
    val authBusy: Boolean = false,
    val authMessage: String? = null,
    val authMessageIsError: Boolean = false,
    // Import
    val pendingImport: ImportSummary? = null,
    // Network & In-App Updater
    val isOnline: Boolean = true,
    val updateInfo: AppUpdateInfo? = null,
    val isCheckingUpdate: Boolean = false,
    val isDownloadingUpdate: Boolean = false,
    val updateProgress: Float = 0f,
    val needsInstallPermission: Boolean = false,
    // Snackbar/Toast
    val toast: ToastMessage? = null
) {
    val smartCollections: List<SmartCollection>
        get() = CineVaultStore.buildSmartCollections(vault)

    val allGenres: List<Pair<String, Int>>
        get() {
            val map = mutableMapOf<String, Int>()
            vault.forEach { m -> m.genreList.forEach { g -> map[g] = (map[g] ?: 0) + 1 } }
            return map.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                .map { it.key to it.value }
        }

    val filteredVault: List<MovieItem>
        get() {
            var list = vault
            collectionFilter?.let { cf -> list = list.filter { it.id in cf.ids } }
            list = when (vaultFilter) {
                "favorites" -> list.filter { it.favorite }
                "movie" -> list.filter { !it.isSeries }
                "series" -> list.filter { it.isSeries }
                "all" -> list
                else -> list.filter { it.status == vaultFilter }
            }
            if (vaultGenreFilter.isNotBlank()) {
                list = list.filter { m -> m.genreList.any { it.equals(vaultGenreFilter, ignoreCase = true) } }
            }
            if (vaultQuery.isNotBlank()) {
                val q = vaultQuery.trim().lowercase(Locale.US)
                list = list.filter {
                    it.title.lowercase(Locale.US).contains(q) ||
                        it.year.contains(q) ||
                        it.genre.lowercase(Locale.US).contains(q)
                }
            }
            return when (sortOption) {
                SortOption.RECENT -> list.sortedByDescending { it.addedAt }
                SortOption.TITLE -> list.sortedBy { it.title.lowercase(Locale.US) }
                SortOption.YEAR -> list.sortedByDescending { it.year.toIntOrNull() ?: 0 }
                SortOption.MY_RATING -> list.sortedByDescending { it.userRating }
                SortOption.TMDB_RATING -> list.sortedByDescending { it.tmdbRating }
                SortOption.RUNTIME -> list.sortedByDescending { it.runtime }
                SortOption.PROGRESS -> list.sortedByDescending {
                    if (it.isSeries) it.episodeProgressPercent else if (it.status == "watched") 100 else 0
                }
            }
        }
}

class CineVaultViewModel(app: Application) : AndroidViewModel(app) {
    private val store = CineVaultStore(app)
    private val tmdb = TmdbClient()
    private val firebase = FirebaseSyncClient()
    private val updater = AppUpdater(app)

    private val _state = MutableStateFlow(VaultUiState())
    val state: StateFlow<VaultUiState> = _state.asStateFlow()

    private var vaultUpdatedAt: Long = 0L
    private var lastUid: String? = null
    private var pendingGoogleState: String? = null
    private var searchJob: Job? = null
    private var searchSeq: Long = 0L
    private var cloudSaveJob: Job? = null
    private val tone by lazy { runCatching { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 28) }.getOrNull() }

    init {
        viewModelScope.launch {
            NetworkMonitor.observeOnline(app).collect { online ->
                val wasOffline = !_state.value.isOnline
                _state.update { it.copy(isOnline = online) }
                if (online && wasOffline && _state.value.loaded) {
                    prewarmAndLoadUpcoming()
                    if (_state.value.authUser != null) syncWithCloud(pullFirst = true)
                }
            }
        }
        viewModelScope.launch {
            val loaded = store.load()
            vaultUpdatedAt = loaded.vaultUpdatedAt
            lastUid = loaded.lastUid
            val mode = runCatching { VaultViewMode.valueOf(loaded.settings.viewMode) }.getOrDefault(VaultViewMode.GRID)
            _state.update {
                it.copy(
                    loaded = true,
                    vault = loaded.vault,
                    collections = loaded.collections,
                    goals = loaded.goals,
                    achievements = loaded.achievements,
                    watchHistory = loaded.watchHistory,
                    settings = loaded.settings,
                    authUser = loaded.authUser,
                    viewMode = mode,
                    syncStatus = if (loaded.authUser != null) "Ready to sync" else "Local mode"
                )
            }
            prewarmAndLoadUpcoming()
            loaded.authUser?.let { syncWithCloud(pullFirst = true) }
            checkForUpdates(silent = true)
        }
    }

    private fun beep(type: Int = ToneGenerator.TONE_PROP_BEEP) {
        if (!_state.value.settings.soundEnabled) return
        runCatching { tone?.startTone(type, 55) }
    }

    fun notify(text: String, isError: Boolean = false) = showToast(text, isError)

    private fun showToast(text: String, isError: Boolean = false, undoAction: (() -> Unit)? = null) {
        _state.update { it.copy(toast = ToastMessage(text = text, isError = isError, undoAction = undoAction)) }
    }

    fun clearToast() {
        _state.update { it.copy(toast = null) }
    }

    private fun persistAndSync(markDataChanged: Boolean = true) {
        val now = System.currentTimeMillis()
        if (markDataChanged) vaultUpdatedAt = now
        val s = _state.value
        val snapshot = PersistedData(
            vault = s.vault,
            collections = s.collections,
            goals = s.goals,
            achievements = s.achievements,
            watchHistory = s.watchHistory,
            vaultUpdatedAt = vaultUpdatedAt,
            lastUid = lastUid,
            settings = s.settings.copy(viewMode = s.viewMode.name),
            authUser = s.authUser
        )
        viewModelScope.launch { store.save(snapshot) }
        if (markDataChanged && s.authUser != null) {
            cloudSaveJob?.cancel()
            cloudSaveJob = viewModelScope.launch {
                delay(1200)
                syncWithCloud(pullFirst = false)
            }
        }
    }

    private fun evaluateAchievements(showPopup: Boolean = true) {
        val s = _state.value
        val updated = s.achievements.toMutableMap()
        val newlyUnlocked = mutableListOf<AchievementDef>()
        val now = System.currentTimeMillis()
        CineVaultConfig.ACHIEVEMENTS.forEach { ach ->
            if (!updated.containsKey(ach.id) && ach.check(s.vault, s.collections)) {
                updated[ach.id] = now
                newlyUnlocked.add(ach)
            }
        }
        if (newlyUnlocked.isNotEmpty()) {
            _state.update { it.copy(achievements = updated) }
            if (showPopup) {
                val first = newlyUnlocked.first()
                beep(ToneGenerator.TONE_PROP_ACK)
                showToast("🏆 ${first.name} unlocked!")
                if (s.settings.notificationsEnabled) {
                    WatchReminderHelper.showNotification(
                        context = getApplication(),
                        title = "🏆 Achievement Unlocked!",
                        body = "${first.icon} ${first.name} — ${first.desc}",
                        channelId = WatchReminderHelper.CHANNEL_ACHIEVEMENTS
                    )
                }
            }
        }
    }

    // ---- TMDB Pre-warm & Search ----
    fun prewarmAndLoadUpcoming() {
        viewModelScope.launch {
            _state.update { it.copy(tmdbStatus = TmdbStatus.WAKING) }
            val status = tmdb.prewarm()
            _state.update { it.copy(tmdbStatus = status) }
            if (status == TmdbStatus.ONLINE) {
                loadUpcomingReleases()
            }
        }
    }

    fun loadUpcomingReleases() {
        viewModelScope.launch {
            _state.update { it.copy(isLoadingUpcoming = true) }
            val list = tmdb.fetchUpcomingReleases()
            _state.update { it.copy(upcomingReleases = list, isLoadingUpcoming = false) }
        }
    }

    fun updateSearchQuery(query: String) {
        _state.update { it.copy(searchQuery = query) }
        searchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            searchSeq++
            _state.update { it.copy(isSearching = false, searchResults = emptyList(), searchAttempted = false) }
            return
        }
        val mySeq = ++searchSeq
        searchJob = viewModelScope.launch {
            delay(350)
            _state.update { it.copy(isSearching = true, searchAttempted = true) }
            val results = tmdb.searchMovies(trimmed)
            if (mySeq != searchSeq || results == null) return@launch
            _state.update {
                it.copy(
                    isSearching = false,
                    searchResults = results,
                    tmdbStatus = tmdb.status
                )
            }
        }
    }

    fun setSearchTypeFilter(type: String) {
        _state.update { it.copy(searchTypeFilter = type) }
    }

    fun addFromSearchResult(item: SearchResultItem, onAdded: ((String) -> Unit)? = null) {
        if (item.sourceId in _state.value.addingSourceIds) return
        val existing = _state.value.vault.firstOrNull {
            it.sourceId == item.sourceId ||
                (it.title.equals(item.title, ignoreCase = true) && it.year == item.year)
        }
        if (existing != null) {
            showToast("Already in your vault")
            onAdded?.invoke(existing.id)
            return
        }
        _state.update { it.copy(addingSourceIds = it.addingSourceIds + item.sourceId) }
        viewModelScope.launch {
            try {
                val extra = if (item.source == "tmdb" && item.tmdbId != null) {
                    tmdb.fetchDetails(item.tmdbId, item.isSeries)
                } else null
                val movie = CineVaultStore.buildMovieItem(item, extra, "want")
                _state.update { it.copy(vault = listOf(movie) + it.vault) }
                beep(ToneGenerator.TONE_PROP_ACK)
                evaluateAchievements()
                persistAndSync()
                showToast("✓ ${movie.title} added")
                onAdded?.invoke(movie.id)
            } catch (_: Exception) {
                showToast("Could not add ${item.title}. Please try again.", isError = true)
            } finally {
                _state.update { it.copy(addingSourceIds = it.addingSourceIds - item.sourceId) }
            }
        }
    }

    // ---- Vault Filters & Sorting ----
    fun setVaultFilter(filter: String) = _state.update { it.copy(vaultFilter = filter) }
    fun setVaultGenreFilter(genre: String) = _state.update { it.copy(vaultGenreFilter = genre) }
    fun setVaultQuery(query: String) = _state.update { it.copy(vaultQuery = query) }
    fun setSortOption(option: SortOption) = _state.update { it.copy(sortOption = option) }
    fun setViewMode(mode: VaultViewMode) {
        _state.update { it.copy(viewMode = mode) }
        persistAndSync(markDataChanged = false)
    }

    fun setCollectionFilter(name: String, ids: List<String>) {
        _state.update { it.copy(collectionFilter = CollectionFilter(name, ids.toSet()), vaultFilter = "all") }
    }

    fun clearCollectionFilter() = _state.update { it.copy(collectionFilter = null) }

    fun clearAllFilters() {
        _state.update {
            it.copy(
                vaultFilter = "all",
                vaultGenreFilter = "",
                vaultQuery = "",
                collectionFilter = null
            )
        }
    }

    fun pickRandom(): MovieItem? {
        val pool = _state.value.vault.filter { it.status == "want" || it.status == "watching" }
        if (pool.isEmpty()) {
            showToast("No unwatched items in your vault", isError = true)
            return null
        }
        val pick = pool.random()
        beep()
        showToast("🎲 Random pick: ${pick.title}")
        return pick
    }

    // ---- Movie CRUD ----
    fun addOrUpdateMovie(existingId: String?, updated: MovieItem) {
        if (existingId != null) {
            _state.update { s ->
                s.copy(vault = s.vault.map { m ->
                    if (m.id != existingId) m else {
                        val resizedEpisodes = if (updated.isSeries) {
                            val target = updated.totalEpisodes.takeIf { it > 0 } ?: m.effectiveTotalEpisodes.takeIf { it > 0 } ?: 6
                            when {
                                m.episodes.isEmpty() -> (1..target).map { Episode(number = it) }
                                target > m.episodes.size -> m.episodes + ((m.episodes.size + 1)..target).map { Episode(number = it) }
                                target < m.episodes.size -> m.episodes.take(target)
                                else -> m.episodes
                            }
                        } else emptyList()
                        m.copy(
                            title = updated.title.trim(),
                            year = updated.year.trim().ifBlank { "—" },
                            type = if (updated.isSeries) "series" else "movie",
                            genre = updated.genre.trim(),
                            poster = updated.poster.trim(),
                            overview = updated.overview.trim(),
                            trailerUrl = updated.trailerUrl.trim(),
                            watchUrl = updated.watchUrl.trim(),
                            downloadUrl = updated.downloadUrl.trim(),
                            runtime = updated.runtime.coerceAtLeast(0),
                            userRating = updated.userRating.coerceIn(0.0, 5.0),
                            totalEpisodes = resizedEpisodes.size,
                            episodes = resizedEpisodes
                        )
                    }
                })
            }
            showToast("✓ Updated")
        } else {
            val id = "cv-manual-${System.currentTimeMillis()}"
            val episodes = if (updated.isSeries) {
                val count = updated.totalEpisodes.takeIf { it > 0 } ?: 6
                (1..count).map { Episode(number = it) }
            } else emptyList()
            val item = updated.copy(
                id = id,
                sourceId = "manual-${System.currentTimeMillis()}",
                title = updated.title.trim(),
                year = updated.year.trim().ifBlank { "—" },
                type = if (updated.isSeries) "series" else "movie",
                userRating = updated.userRating.coerceIn(0.0, 5.0),
                addedAt = System.currentTimeMillis(),
                totalEpisodes = episodes.size,
                episodes = episodes
            )
            _state.update { it.copy(vault = listOf(item) + it.vault) }
            showToast("✓ ${item.title} added")
        }
        beep(ToneGenerator.TONE_PROP_ACK)
        evaluateAchievements()
        persistAndSync()
    }

    fun deleteMovieWithUndo(id: String) {
        val current = _state.value.vault
        val idx = current.indexOfFirst { it.id == id }
        if (idx == -1) return
        val removed = current[idx]
        val hadHistory = removed.status == "watched" && removed.watchedAt != null
        val newHistory = _state.value.watchHistory.toMutableMap()
        if (hadHistory) {
            val key = CineVaultStore.historyKey(removed.watchedAt!!)
            val next = (newHistory[key] ?: 0) - 1
            if (next <= 0) newHistory.remove(key) else newHistory[key] = next
        }
        _state.update {
            it.copy(
                vault = it.vault.filterNot { m -> m.id == id },
                watchHistory = newHistory
            )
        }
        persistAndSync()
        showToast(
            text = "Deleted \"${removed.title}\"",
            undoAction = {
                val rest = _state.value.vault.toMutableList()
                rest.add(idx.coerceAtMost(rest.size), removed)
                val restoredHist = _state.value.watchHistory.toMutableMap()
                if (hadHistory) {
                    val key = CineVaultStore.historyKey(removed.watchedAt!!)
                    restoredHist[key] = (restoredHist[key] ?: 0) + 1
                }
                _state.update { it.copy(vault = rest, watchHistory = restoredHist) }
                persistAndSync()
                showToast("✓ Restored \"${removed.title}\"")
            }
        )
    }

    fun toggleFavorite(id: String) {
        var nowFav = false
        _state.update { s ->
            s.copy(vault = s.vault.map { m ->
                if (m.id == id) {
                    nowFav = !m.favorite
                    m.copy(favorite = nowFav)
                } else m
            })
        }
        beep()
        evaluateAchievements()
        persistAndSync()
        showToast(if (nowFav) "❤️ Added to favorites" else "Removed from favorites")
    }

    fun setMovieStatus(id: String, newStatus: MovieStatus) {
        val now = System.currentTimeMillis()
        val hist = _state.value.watchHistory.toMutableMap()
        _state.update { s ->
            s.copy(vault = s.vault.map { m ->
                if (m.id != id) m else {
                    val prev = m.status
                    var watchedAt = m.watchedAt
                    var lastWatched = m.lastWatched
                    if (newStatus.key == "watched" && prev != "watched") {
                        watchedAt = now
                        lastWatched = now
                        val key = CineVaultStore.historyKey(now)
                        hist[key] = (hist[key] ?: 0) + 1
                    } else if (prev == "watched" && newStatus.key != "watched") {
                        if (watchedAt != null) {
                            val key = CineVaultStore.historyKey(watchedAt)
                            val dec = (hist[key] ?: 0) - 1
                            if (dec <= 0) hist.remove(key) else hist[key] = dec
                        }
                        watchedAt = null
                    }
                    if (newStatus.key == "watching") lastWatched = now
                    m.copy(status = newStatus.key, watchedAt = watchedAt, lastWatched = lastWatched)
                }
            }, watchHistory = hist)
        }
        beep()
        evaluateAchievements()
        persistAndSync()
    }

    fun setUserRating(id: String, rating: Double) {
        _state.update { s ->
            s.copy(vault = s.vault.map { m ->
                if (m.id == id) m.copy(userRating = rating.coerceIn(0.0, 5.0)) else m
            })
        }
        beep()
        evaluateAchievements()
        persistAndSync()
    }

    fun updateNote(id: String, note: String) {
        _state.update { s ->
            s.copy(vault = s.vault.map { m -> if (m.id == id) m.copy(notes = note) else m })
        }
        evaluateAchievements(showPopup = false)
        persistAndSync()
    }

    // ---- Detail Lazy Data ----
    fun loadDetailExtras(movie: MovieItem) {
        val tmdbId = movie.tmdbId ?: return
        if (!_state.value.watchProviders.containsKey(movie.id) && !_state.value.loadingProvidersFor.contains(movie.id)) {
            viewModelScope.launch {
                _state.update { it.copy(loadingProvidersFor = it.loadingProvidersFor + movie.id) }
                val providers = tmdb.fetchWatchProviders(tmdbId, movie.isSeries)
                val similar = tmdb.fetchSimilar(tmdbId, movie.isSeries)
                _state.update { s ->
                    s.copy(
                        watchProviders = if (providers != null) s.watchProviders + (movie.id to providers) else s.watchProviders,
                        similarItems = s.similarItems + (movie.id to similar),
                        loadingProvidersFor = s.loadingProvidersFor - movie.id
                    )
                }
            }
        }
    }

    // ---- Episode Tracker ----
    fun toggleEpisode(movieId: String, epIndex: Int) {
        val now = System.currentTimeMillis()
        var completedSeries = false
        val hist = _state.value.watchHistory.toMutableMap()
        _state.update { s ->
            s.copy(vault = s.vault.map { m ->
                if (m.id != movieId || epIndex !in m.episodes.indices) m else {
                    val eps = m.episodes.toMutableList()
                    val ep = eps[epIndex]
                    val nextWatched = !ep.watched
                    eps[epIndex] = ep.copy(watched = nextWatched, watchedAt = if (nextWatched) now else null)
                    val allDone = eps.isNotEmpty() && eps.all { it.watched }
                    var status = m.status
                    var watchedAt = m.watchedAt
                    if (allDone && status != "watched") {
                        status = "watched"
                        watchedAt = now
                        val key = CineVaultStore.historyKey(now)
                        hist[key] = (hist[key] ?: 0) + 1
                        completedSeries = true
                    } else if (nextWatched && status == "want") {
                        status = "watching"
                    }
                    m.copy(episodes = eps, status = status, watchedAt = watchedAt, lastWatched = now)
                }
            }, watchHistory = hist)
        }
        beep(if (completedSeries) ToneGenerator.TONE_PROP_ACK else ToneGenerator.TONE_PROP_BEEP)
        if (completedSeries) showToast("🎉 Series completed!")
        evaluateAchievements()
        persistAndSync()
    }

    fun rateEpisode(movieId: String, epIndex: Int, rating: Int) {
        _state.update { s ->
            s.copy(vault = s.vault.map { m ->
                if (m.id != movieId || epIndex !in m.episodes.indices) m else {
                    val eps = m.episodes.toMutableList()
                    eps[epIndex] = eps[epIndex].copy(rating = rating.coerceIn(0, 5))
                    m.copy(episodes = eps)
                }
            })
        }
        persistAndSync()
    }

    fun markAllEpisodesWatched(movieId: String) {
        val now = System.currentTimeMillis()
        val hist = _state.value.watchHistory.toMutableMap()
        _state.update { s ->
            s.copy(vault = s.vault.map { m ->
                if (m.id != movieId) m else {
                    val eps = m.episodes.mapIndexed { i, ep ->
                        if (ep.watched) ep else ep.copy(watched = true, watchedAt = now + i)
                    }
                    if (m.status != "watched") {
                        val key = CineVaultStore.historyKey(now)
                        hist[key] = (hist[key] ?: 0) + 1
                    }
                    m.copy(episodes = eps, status = "watched", watchedAt = m.watchedAt ?: now, lastWatched = now)
                }
            }, watchHistory = hist)
        }
        beep(ToneGenerator.TONE_PROP_ACK)
        evaluateAchievements()
        persistAndSync()
        showToast("🎉 All episodes marked watched!")
    }

    fun resetAllEpisodes(movieId: String) {
        _state.update { s ->
            s.copy(vault = s.vault.map { m ->
                if (m.id != movieId) m else {
                    val eps = m.episodes.map { it.copy(watched = false, watchedAt = null) }
                    m.copy(episodes = eps, status = if (m.status == "watched") "watching" else m.status)
                }
            })
        }
        persistAndSync()
        showToast("🔄 All episodes reset")
    }

    fun addEpisodes(movieId: String, count: Int) {
        val safeCount = count.coerceIn(1, 50)
        _state.update { s ->
            s.copy(vault = s.vault.map { m ->
                if (m.id != movieId) m else {
                    val hasSeasons = m.episodes.any { it.season != null && it.season > 0 }
                    val lastSeason = m.episodes.maxOfOrNull { it.season ?: 0 } ?: 1
                    val startNum = if (hasSeasons) {
                        m.episodes.filter { it.season == lastSeason }.maxOfOrNull { it.number } ?: 0
                    } else {
                        m.episodes.size
                    }
                    val extras = (1..safeCount).map {
                        Episode(season = if (hasSeasons) lastSeason else null, number = startNum + it)
                    }
                    val combined = m.episodes + extras
                    m.copy(episodes = combined, totalEpisodes = combined.size)
                }
            })
        }
        persistAndSync()
        showToast("➕ Added $safeCount episode(s)")
    }

    // ---- Reviews ----
    fun saveReview(movieId: String, reviewId: String?, rating: Int, text: String, spoiler: Boolean) {
        val cleanText = text.trim()
        if (rating <= 0 || cleanText.length < 3) {
            showToast("Select rating and enter at least 3 characters", isError = true)
            return
        }
        val now = System.currentTimeMillis()
        _state.update { s ->
            s.copy(vault = s.vault.map { m ->
                if (m.id != movieId) m else {
                    val updatedReviews = if (reviewId != null) {
                        m.reviews.map { r ->
                            if (r.id == reviewId) r.copy(rating = rating, text = cleanText, spoiler = spoiler, updatedAt = now) else r
                        }
                    } else {
                        listOf(Review(id = "rev-$now-${UUID.randomUUID().toString().take(4)}", rating = rating, text = cleanText, spoiler = spoiler, createdAt = now)) + m.reviews
                    }
                    m.copy(reviews = updatedReviews, userRating = if (reviewId == null) rating.toDouble() else m.userRating)
                }
            })
        }
        beep()
        evaluateAchievements()
        persistAndSync()
        showToast(if (reviewId != null) "✓ Review updated" else "✓ Review added")
    }

    fun deleteReview(movieId: String, reviewId: String) {
        _state.update { s ->
            s.copy(vault = s.vault.map { m ->
                if (m.id == movieId) m.copy(reviews = m.reviews.filterNot { it.id == reviewId }) else m
            })
        }
        persistAndSync()
        showToast("Review deleted")
    }

    // ---- Collections ----
    fun createCollection(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val col = MovieCollection(id = "col-${System.currentTimeMillis()}", name = clean)
        _state.update { it.copy(collections = it.collections + col) }
        evaluateAchievements()
        persistAndSync()
        showToast("✓ Collection created")
    }

    fun deleteCollection(id: String) {
        _state.update { it.copy(collections = it.collections.filterNot { c -> c.id == id }) }
        persistAndSync()
        showToast("Collection deleted")
    }

    fun toggleMovieInCollection(colId: String, movieId: String) {
        var added = false
        var colName = ""
        _state.update { s ->
            s.copy(collections = s.collections.map { c ->
                if (c.id != colId) c else {
                    colName = c.name
                    if (movieId in c.movies) {
                        c.copy(movies = c.movies - movieId)
                    } else {
                        added = true
                        c.copy(movies = c.movies + movieId)
                    }
                }
            })
        }
        persistAndSync()
        showToast(if (added) "✓ Added to $colName" else "Removed from $colName")
    }

    // ---- Goals ----
    fun addGoal(name: String, target: Int) {
        val clean = name.trim()
        if (clean.isEmpty() || target < 1) {
            showToast("Enter a valid goal name and target", isError = true)
            return
        }
        val isHours = clean.contains("hour", ignoreCase = true)
        val goal = WatchGoal(
            id = "goal-${System.currentTimeMillis()}",
            name = clean,
            target = target,
            type = if (isHours) "runtime" else "count",
            unit = if (isHours) "hours" else "items"
        )
        _state.update { it.copy(goals = it.goals + goal) }
        persistAndSync()
        showToast("🎯 Goal added!")
    }

    fun deleteGoal(id: String) {
        _state.update { it.copy(goals = it.goals.filterNot { g -> g.id == id }) }
        persistAndSync()
        showToast("Goal deleted")
    }

    fun calculateGoalProgress(goal: WatchGoal): Int {
        val watched = _state.value.vault.filter { it.status == "watched" }
        val done = when (goal.type) {
            "runtime" -> watched.sumOf { it.runtime } / 60
            "genre" -> watched.count { m -> m.genre.contains(goal.genre, ignoreCase = true) }
            else -> watched.size
        }
        return done.coerceAtMost(goal.target)
    }

    // ---- Settings ----
    fun setAccent(accent: AccentTheme) {
        _state.update { it.copy(settings = it.settings.copy(accent = accent.key)) }
        persistAndSync(markDataChanged = false)
    }

    fun toggleLightMode() {
        _state.update { it.copy(settings = it.settings.copy(lightMode = !it.settings.lightMode)) }
        persistAndSync(markDataChanged = false)
    }

    fun toggleLanguage() {
        val next = if (_state.value.settings.language == "hi") "en" else "hi"
        _state.update { it.copy(settings = it.settings.copy(language = next)) }
        persistAndSync(markDataChanged = false)
        showToast(if (next == "hi") "भाषा: हिंदी" else "Language: English")
    }

    fun toggleSound() {
        val next = !_state.value.settings.soundEnabled
        _state.update { it.copy(settings = it.settings.copy(soundEnabled = next)) }
        persistAndSync(markDataChanged = false)
        if (next) beep()
        showToast(if (next) "🔊 Sound On" else "🔇 Sound Off")
    }

    fun toggleHaptics() {
        val next = !_state.value.settings.hapticsEnabled
        _state.update { it.copy(settings = it.settings.copy(hapticsEnabled = next)) }
        persistAndSync(markDataChanged = false)
        showToast(if (next) "📳 Haptics On" else "Haptics Off")
    }

    fun toggleHighRefreshRate() {
        val next = !_state.value.settings.highRefreshRate
        _state.update { it.copy(settings = it.settings.copy(highRefreshRate = next)) }
        persistAndSync(markDataChanged = false)
        showToast(if (next) "⚡ High Refresh Rate On (90/120Hz)" else "Standard 60Hz mode")
    }

    fun toggleNotifications(enabled: Boolean) {
        _state.update { it.copy(settings = it.settings.copy(notificationsEnabled = enabled)) }
        if (!enabled) {
            WatchReminderHelper.setDailyReminder(getApplication(), false)
            _state.update { it.copy(settings = it.settings.copy(dailyReminderEnabled = false)) }
        }
        persistAndSync(markDataChanged = false)
        showToast(if (enabled) "🔔 Notifications Enabled" else "🔕 Notifications Muted")
    }

    fun toggleDailyReminder(enabled: Boolean) {
        _state.update {
            it.copy(
                settings = it.settings.copy(
                    dailyReminderEnabled = enabled,
                    notificationsEnabled = if (enabled) true else it.settings.notificationsEnabled
                )
            )
        }
        WatchReminderHelper.setDailyReminder(getApplication(), enabled)
        persistAndSync(markDataChanged = false)
        showToast(if (enabled) "🍿 Daily 8:30 PM reminder set!" else "Daily reminder turned off")
    }

    fun toggleKeepScreenOn() {
        val next = !_state.value.settings.keepScreenOn
        _state.update { it.copy(settings = it.settings.copy(keepScreenOn = next)) }
        persistAndSync(markDataChanged = false)
        showToast(if (next) "☀️ Keep Screen On enabled" else "Keep Screen On disabled")
    }

    // ---- Backup Export / Import ----
    fun buildExportJson(): String {
        val s = _state.value
        return store.exportBackupJson(
            PersistedData(
                vault = s.vault,
                collections = s.collections,
                goals = s.goals,
                achievements = s.achievements,
                watchHistory = s.watchHistory
            )
        )
    }

    fun parseImportJson(rawJson: String) {
        store.parseBackupJson(rawJson)
            .onSuccess { summary -> _state.update { it.copy(pendingImport = summary) } }
            .onFailure { showToast("❌ Invalid backup file", isError = true) }
    }

    fun dismissPendingImport() = _state.update { it.copy(pendingImport = null) }

    fun applyPendingImport(replace: Boolean) {
        val summary = _state.value.pendingImport ?: return
        var count = 0
        if (replace) {
            count = summary.validMovies.size
            _state.update {
                it.copy(
                    vault = summary.validMovies,
                    collections = summary.collections,
                    goals = summary.goals,
                    achievements = summary.achievements,
                    watchHistory = summary.watchHistory,
                    pendingImport = null
                )
            }
        } else {
            val s = _state.value
            val seenSource = s.vault.map { it.sourceId }.toMutableSet()
            val seenTitleYear = s.vault.map { "${it.title.lowercase(Locale.US)}|${it.year}" }.toMutableSet()
            val mergedVault = s.vault.toMutableList()
            summary.validMovies.forEach { m ->
                val key = "${m.title.lowercase(Locale.US)}|${m.year}"
                if (m.sourceId !in seenSource && key !in seenTitleYear) {
                    mergedVault.add(m)
                    seenSource.add(m.sourceId)
                    seenTitleYear.add(key)
                    count++
                }
            }
            val mergedCols = (s.collections + summary.collections).distinctBy { it.id }
            val mergedGoals = (s.goals + summary.goals).distinctBy { it.id }
            val mergedAch = summary.achievements + s.achievements
            val mergedHist = s.watchHistory.toMutableMap().apply {
                summary.watchHistory.forEach { (k, v) -> put(k, maxOf(this[k] ?: 0, v)) }
            }
            _state.update {
                it.copy(
                    vault = mergedVault,
                    collections = mergedCols,
                    goals = mergedGoals,
                    achievements = mergedAch,
                    watchHistory = mergedHist,
                    pendingImport = null
                )
            }
        }
        evaluateAchievements(showPopup = false)
        persistAndSync()
        showToast(if (replace) "✓ Backup restored ($count items)" else "✓ Merged $count new item(s)")
    }

    // ---- Firebase Auth & Cloud Sync ----
    fun signIn(email: String, password: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _state.update { it.copy(authBusy = true, authMessage = null) }
            firebase.signIn(email.trim(), password)
                .onSuccess { user ->
                    handleUserSignedIn(user)
                    onDone()
                }
                .onFailure { err ->
                    _state.update { it.copy(authBusy = false, authMessage = err.message, authMessageIsError = true) }
                }
        }
    }

    fun signUp(name: String, email: String, password: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _state.update { it.copy(authBusy = true, authMessage = null) }
            firebase.signUp(name.trim(), email.trim(), password)
                .onSuccess { user ->
                    handleUserSignedIn(user)
                    onDone()
                }
                .onFailure { err ->
                    _state.update { it.copy(authBusy = false, authMessage = err.message, authMessageIsError = true) }
                }
        }
    }

    fun prepareGoogleAuthUrl(): String {
        val nonce = UUID.randomUUID().toString().replace("-", "")
        pendingGoogleState = nonce
        _state.update { it.copy(authBusy = true, authMessage = null) }
        return "${CineVaultConfig.GOOGLE_AUTH_BRIDGE_URL}?state=$nonce"
    }

    fun onGoogleAuthCancelled() {
        pendingGoogleState = null
        _state.update { it.copy(authBusy = false, authMessage = "Google sign-in cancelled.", authMessageIsError = true) }
    }

    fun completeGoogleSignIn(idToken: String?, accessToken: String?, returnedState: String?, onDone: () -> Unit = {}) {
        val expected = pendingGoogleState
        if (expected != null && !returnedState.isNullOrBlank() && returnedState != expected) {
            pendingGoogleState = null
            _state.update {
                it.copy(authBusy = false, authMessage = "Security check failed. Please try Google Sign-In again.", authMessageIsError = true)
            }
            return
        }
        pendingGoogleState = null
        viewModelScope.launch {
            _state.update { it.copy(authBusy = true, authMessage = null) }
            firebase.signInWithGoogle(idToken, accessToken)
                .onSuccess { user ->
                    handleUserSignedIn(user)
                    showToast("✓ Signed in with Google!")
                    onDone()
                }
                .onFailure { err ->
                    _state.update {
                        it.copy(
                            authBusy = false,
                            authMessage = err.message ?: "Google Sign-In failed.",
                            authMessageIsError = true
                        )
                    }
                    showToast(err.message ?: "Google Sign-In failed", isError = true)
                }
        }
    }

    // ---- In-App Updater (GitHub Releases) ----
    fun checkForUpdates(silent: Boolean = false) {
        if (_state.value.isCheckingUpdate) return
        viewModelScope.launch {
            _state.update { it.copy(isCheckingUpdate = true) }
            updater.checkForUpdates()
                .onSuccess { info ->
                    _state.update { it.copy(updateInfo = info, isCheckingUpdate = false) }
                    if (info.isUpdateAvailable) {
                        showToast("⬆️ Update v${info.latestVersion} available!")
                        if (_state.value.settings.notificationsEnabled) {
                            WatchReminderHelper.showNotification(
                                context = getApplication(),
                                title = "⬆️ CineVault v${info.latestVersion} Available",
                                body = "Tap to open CineVault and install the latest update.",
                                channelId = WatchReminderHelper.CHANNEL_UPDATES
                            )
                        }
                    } else if (!silent) {
                        showToast("✓ You're on the latest version (v${info.currentVersion})")
                    }
                }
                .onFailure { err ->
                    _state.update { it.copy(isCheckingUpdate = false) }
                    if (!silent) {
                        showToast(err.message ?: "Could not check updates", isError = true)
                    }
                }
        }
    }

    fun downloadAndInstallUpdate() {
        val info = _state.value.updateInfo ?: return
        if (info.downloadUrl.isBlank()) {
            showToast("APK asset not found in release. Opening release page…", isError = true)
            return
        }
        if (!updater.canRequestPackageInstalls()) {
            _state.update { it.copy(needsInstallPermission = true) }
            showToast("Allow \"Install unknown apps\" for CineVault, then tap Update again.")
            updater.openUnknownSourcesSettings()
            return
        }
        _state.update { it.copy(isDownloadingUpdate = true, updateProgress = 0f, needsInstallPermission = false) }
        viewModelScope.launch {
            updater.downloadAndInstallApk(
                downloadUrl = info.downloadUrl,
                versionLabel = info.latestVersion,
                onProgress = { pct -> _state.update { it.copy(updateProgress = pct) } }
            ).onSuccess {
                _state.update { it.copy(isDownloadingUpdate = false, updateProgress = 1f) }
                showToast("✓ Installer opened for v${info.latestVersion}")
            }.onFailure { err ->
                _state.update { it.copy(isDownloadingUpdate = false, updateProgress = 0f) }
                showToast(err.message ?: "Update download failed", isError = true)
            }
        }
    }

    fun clearInstallPermissionHint() = _state.update { it.copy(needsInstallPermission = false) }

    fun forgotPassword(email: String) {
        val clean = email.trim()
        if (clean.isEmpty()) {
            _state.update { it.copy(authMessage = "Enter your email address first.", authMessageIsError = true) }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(authBusy = true, authMessage = null) }
            firebase.sendPasswordReset(clean)
                .onSuccess {
                    _state.update {
                        it.copy(
                            authBusy = false,
                            authMessage = "✓ Reset link sent to $clean. Check your inbox.",
                            authMessageIsError = false
                        )
                    }
                }
                .onFailure { err ->
                    _state.update { it.copy(authBusy = false, authMessage = err.message, authMessageIsError = true) }
                }
        }
    }

    fun clearAuthMessage() = _state.update { it.copy(authMessage = null) }

    private fun handleUserSignedIn(user: AuthUser) {
        if (lastUid != null && lastUid != user.uid) {
            // Account isolation: prevent previous user's local vault from leaking
            vaultUpdatedAt = 0L
            _state.update {
                it.copy(
                    vault = emptyList(),
                    collections = emptyList(),
                    goals = emptyList(),
                    achievements = emptyMap(),
                    watchHistory = emptyMap()
                )
            }
        }
        lastUid = user.uid
        _state.update { it.copy(authUser = user, authBusy = false, authMessage = null) }
        persistAndSync(markDataChanged = false)
        showToast("✓ Welcome, ${user.displayName}!")
        syncWithCloud(pullFirst = true)
    }

    fun signOut() {
        cloudSaveJob?.cancel()
        lastUid = null
        vaultUpdatedAt = 0L
        _state.update {
            it.copy(
                authUser = null,
                syncStatus = "Local mode",
                vault = emptyList(),
                collections = emptyList(),
                goals = emptyList(),
                achievements = emptyMap(),
                watchHistory = emptyMap(),
                collectionFilter = null
            )
        }
        persistAndSync(markDataChanged = false)
        showToast("Logged out")
    }

    private fun syncedTimeLabel(): String {
        val fmt = java.text.SimpleDateFormat("h:mm a", Locale.US)
        return "Synced • ${fmt.format(java.util.Date())}"
    }

    fun flushPendingSync() {
        val job = cloudSaveJob
        if (job != null && job.isActive && _state.value.authUser != null) {
            job.cancel()
            syncWithCloud(pullFirst = false)
        }
    }

    fun syncWithCloud(pullFirst: Boolean = true) {
        val currentUser = _state.value.authUser ?: return
        viewModelScope.launch {
            _state.update { it.copy(isSyncing = true, syncStatus = "Syncing…") }
            val refreshed = firebase.refreshTokenIfNeeded(currentUser).getOrElse { err ->
                _state.update { it.copy(isSyncing = false, syncStatus = "Sync failed") }
                showToast(err.message ?: "Session expired", isError = true)
                return@launch
            }
            if (refreshed != currentUser) {
                _state.update { it.copy(authUser = refreshed) }
                persistAndSync(markDataChanged = false)
            }

            if (pullFirst) {
                val cloudRes = firebase.loadCloudVault(refreshed)
                cloudRes.onFailure { err ->
                    _state.update { it.copy(isSyncing = false, syncStatus = "Sync failed") }
                    showToast(err.message ?: "Cloud load failed", isError = true)
                    return@launch
                }
                cloudRes.onSuccess { cloud ->
                    if (cloud != null) {
                        val cloudTime = cloud.effectiveUpdatedAt
                        val localCount = _state.value.vault.size
                        val cloudHasData = cloud.movies.isNotEmpty() ||
                            cloud.collections.isNotEmpty() ||
                            cloud.goals.isNotEmpty()
                        val cloudIsNewer = cloudTime > 0L && cloudTime >= vaultUpdatedAt
                        val shouldPull = cloudHasData && (cloudIsNewer || localCount == 0)

                        if (shouldPull) {
                            vaultUpdatedAt = cloudTime.takeIf { it > 0L } ?: System.currentTimeMillis()
                            _state.update {
                                it.copy(
                                    vault = cloud.movies,
                                    collections = cloud.collections,
                                    goals = cloud.goals,
                                    achievements = cloud.achievements,
                                    watchHistory = cloud.watchHistory,
                                    isSyncing = false,
                                    syncStatus = syncedTimeLabel()
                                )
                            }
                            persistAndSync(markDataChanged = false)
                            return@launch
                        }
                    }
                }
            }

            val s = _state.value
            val now = if (vaultUpdatedAt > 0L) vaultUpdatedAt else System.currentTimeMillis()
            val snap = CloudVaultSnapshot(
                movies = s.vault,
                collections = s.collections,
                goals = s.goals,
                achievements = s.achievements,
                watchHistory = s.watchHistory,
                clientUpdatedAt = now
            )
            firebase.saveCloudVault(refreshed, snap)
                .onSuccess {
                    vaultUpdatedAt = now
                    _state.update { it.copy(isSyncing = false, syncStatus = syncedTimeLabel()) }
                }
                .onFailure { err ->
                    _state.update { it.copy(isSyncing = false, syncStatus = "Sync failed") }
                    showToast(err.message ?: "Cloud save failed", isError = true)
                }
        }
    }

    // ---- Stats & Yearly Wrap-Up ----
    fun currentYearWrapUp(): YearlyWrapUp {
        val year = Calendar.getInstance().get(Calendar.YEAR)
        val watchedThisYear = _state.value.vault.filter { m ->
            if (m.status != "watched") return@filter false
            val ts = m.watchedAt ?: m.addedAt
            val cal = Calendar.getInstance().apply { timeInMillis = ts }
            cal.get(Calendar.YEAR) == year
        }
        val hours = watchedThisYear.sumOf { it.runtime } / 60
        val genreCounts = mutableMapOf<String, Int>()
        watchedThisYear.forEach { m ->
            m.genreList.forEach { g -> genreCounts[g] = (genreCounts[g] ?: 0) + 1 }
        }
        val topGenres = genreCounts.entries.sortedByDescending { it.value }.take(5).map { it.key to it.value }
        val topMovie = watchedThisYear.filter { it.userRating > 0 }.maxByOrNull { it.userRating }
        val monthCounts = mutableMapOf<String, Int>()
        watchedThisYear.forEach { m ->
            val ts = m.watchedAt ?: return@forEach
            val month = java.text.SimpleDateFormat("MMMM", Locale.US).format(java.util.Date(ts))
            monthCounts[month] = (monthCounts[month] ?: 0) + 1
        }
        val topMonth = monthCounts.maxByOrNull { it.value }
        return YearlyWrapUp(
            year = year,
            watchedCount = watchedThisYear.size,
            totalHours = hours,
            favoritesCount = _state.value.vault.count { it.favorite },
            topGenres = topGenres,
            topMovie = topMovie,
            topMonth = topMonth?.key ?: "—",
            topMonthCount = topMonth?.value ?: 0
        )
    }

    override fun onCleared() {
        super.onCleared()
        runCatching { tone?.release() }
    }
}

data class YearlyWrapUp(
    val year: Int,
    val watchedCount: Int,
    val totalHours: Int,
    val favoritesCount: Int,
    val topGenres: List<Pair<String, Int>>,
    val topMovie: MovieItem?,
    val topMonth: String,
    val topMonthCount: Int
)
