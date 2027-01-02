/* =========================================================
   CINEVAULT — API MODULE (Render Proxy Version)
========================================================= */

(function () {
  "use strict";

  const CFG = window.CV_CONFIG;
  if (!CFG) return;

  function sanitize(q) { return String(q || "").trim(); }
  
  function posterUrl(path, size) {
    if (!path) return "";
    return "https://image.tmdb.org/t/p/" + (size || "w500") + path;
  }

  let activeSearchController = null;
  let tmdbStatus = CFG.TMDB_READY ? "unknown" : "disabled"; // unknown | online | offline | disabled

  function getBackendOrigin() {
    try {
      return new URL(CFG.TMDB_API_URL).origin;
    } catch (e) {
      return "";
    }
  }

  async function fetchWithTimeout(url, options, timeoutMs) {
    options = options || {};
    const ms = timeoutMs || 12000;
    if (typeof AbortController === "undefined") {
      return fetch(url, options);
    }

    const controller = new AbortController();
    const externalSignal = options.signal;
    if (externalSignal) {
      if (externalSignal.aborted) {
        controller.abort();
      } else {
        externalSignal.addEventListener("abort", function () { controller.abort(); }, { once: true });
      }
    }

    const timer = setTimeout(function () { controller.abort(); }, ms);
    try {
      return await fetch(url, Object.assign({}, options, { signal: controller.signal }));
    } finally {
      clearTimeout(timer);
    }
  }

  async function prewarmTMDB() {
    if (!CFG.TMDB_READY) {
      tmdbStatus = "disabled";
      return { ok: false, status: tmdbStatus };
    }
    const origin = getBackendOrigin();
    if (!origin) {
      tmdbStatus = "offline";
      return { ok: false, status: tmdbStatus };
    }

    try {
      // Allow up to 60s for Render free-tier cold start
      const res = await fetchWithTimeout(origin + "/health", {}, 60000);
      if (res.ok) {
        const data = await res.json().catch(function () { return {}; });
        if (data && data.tmdbConfigured === false) {
          tmdbStatus = "offline";
          return { ok: false, status: tmdbStatus };
        }
        tmdbStatus = "online";
        return { ok: true, status: tmdbStatus };
      }
      tmdbStatus = "offline";
      return { ok: false, status: tmdbStatus };
    } catch (err) {
      tmdbStatus = "offline";
      return { ok: false, status: tmdbStatus };
    }
  }

  function getTMDBStatus() {
    return tmdbStatus;
  }

  // Ab saari calls Render ke through jayengi (with AbortController timeout & cancellation)
  async function searchTMDB(query) {
    if (!CFG.TMDB_READY) return null;
    const q = sanitize(query);
    if (!q || q.length < 2) return null;

    if (activeSearchController) {
      try { activeSearchController.abort(); } catch (e) {}
    }
    activeSearchController = typeof AbortController !== "undefined" ? new AbortController() : null;
    const signal = activeSearchController ? activeSearchController.signal : undefined;

    const url = CFG.TMDB_API_URL + "/search/multi?query=" + encodeURIComponent(q) + "&include_adult=false&language=en-US&page=1";

    try {
      const res = await fetchWithTimeout(url, { signal: signal }, 25000);
      if (!res.ok) {
        tmdbStatus = "offline";
        return null;
      }
      tmdbStatus = "online";
      const data = await res.json();
      if (!data.results) return [];

      const filtered = data.results.filter(function (m) {
        return m.media_type === "movie" || m.media_type === "tv";
      });

      return filtered.slice(0, CFG.APP_CONFIG.maxResults).map(function (m) {
        const isTV = m.media_type === "tv";
        const title = isTV ? (m.name || m.original_name || "Untitled") : (m.title || m.original_title || "Untitled");
        const dateStr = isTV ? m.first_air_date : m.release_date;

        return {
          source: "tmdb",
          sourceId: "tmdb-" + m.id,
          tmdbId: m.id,
          type: isTV ? "series" : "movie",
          title: title,
          year: (dateStr || "").slice(0, 4) || "—",
          releaseDate: dateStr || "",
          poster: posterUrl(m.poster_path, "w500"),
          backdrop: posterUrl(m.backdrop_path, "w780"),
          overview: m.overview || "",
          rating: m.vote_average || 0,
          genre: "",
          runtime: 0,
          trailerUrl: ""
        };
      });
    } catch (err) {
      if (err && err.name === "AbortError" && signal && signal.aborted) {
        return { aborted: true };
      }
      tmdbStatus = "offline";
      return null;
    }
  }

  async function searchiTunes(query) {
    const q = sanitize(query);
    if (!q || q.length < 2) return [];
    const url = "https://itunes.apple.com/search?term=" + encodeURIComponent(q) + "&media=movie&entity=movie&limit=" + CFG.APP_CONFIG.maxResults;
    try {
      const res = await fetchWithTimeout(url, {}, 12000);
      if (!res.ok) throw new Error("iTunes HTTP " + res.status);
      const data = await res.json();
      return (data.results || []).map(function (m) {
        const poster = m.artworkUrl100 ? m.artworkUrl100.replace("100x100bb", "600x900bb") : "";
        return {
          source: "itunes", sourceId: "itunes-" + m.trackId, tmdbId: null, type: "movie",
          title: m.trackName || "Untitled", year: m.releaseDate ? m.releaseDate.slice(0, 4) : "—",
          releaseDate: m.releaseDate ? m.releaseDate.slice(0, 10) : "",
          poster: poster, backdrop: "", overview: m.longDescription || m.shortDescription || "",
          rating: 0, genre: m.primaryGenreName || "", runtime: m.trackTimeMillis ? Math.round(m.trackTimeMillis / 60000) : 0,
          trailerUrl: m.previewUrl || ""
        };
      });
    } catch (err) { return []; }
  }

  async function searchMovies(query) {
    const tmdb = await searchTMDB(query);
    if (tmdb && tmdb.aborted) return tmdb;
    if (tmdb !== null && tmdb.length > 0) return tmdb;
    return searchiTunes(query);
  }

  async function fetchTMDBDetails(tmdbId, isTV) {
    if (!CFG.TMDB_READY || !tmdbId) return null;
    const mediaType = isTV ? "tv" : "movie";
    const base = CFG.TMDB_API_URL + "/" + mediaType + "/" + encodeURIComponent(tmdbId);

    try {
      const [dR, cR, vR] = await Promise.all([
        fetchWithTimeout(base + "", {}, 15000),
        fetchWithTimeout(base + "/credits", {}, 15000),
        fetchWithTimeout(base + "/videos", {}, 15000)
      ]);

      const details = dR.ok ? await dR.json() : null;
      const credits = cR.ok ? await cR.json() : null;
      const videos = vR.ok ? await vR.json() : null;

      let trailerUrl = "";
      if (videos && videos.results) {
        const yt = videos.results.find(v => v.site === "YouTube" && v.type === "Trailer") || videos.results.find(v => v.site === "YouTube");
        if (yt) trailerUrl = "https://www.youtube.com/watch?v=" + yt.key;
      }

      let cast = [];
      if (credits && credits.cast) cast = credits.cast.slice(0, 8).map(c => c.name);

      let director = "";
      if (credits && credits.crew) {
        const d = credits.crew.find(c => c.job === "Director");
        if (d) director = d.name;
      }
      if (!director && details && details.created_by) director = details.created_by.map(c => c.name).join(", ");

      const genre = details && details.genres ? details.genres.map(g => g.name).join(", ") : "";
      let runtime = 0;
      if (details && details.runtime) runtime = details.runtime;
      else if (details && details.episode_run_time && details.episode_run_time[0]) runtime = details.episode_run_time[0];

      const seasons = (isTV && details && Array.isArray(details.seasons))
        ? details.seasons
            .filter(function (s) { return s.season_number > 0 && s.episode_count > 0; })
            .map(function (s) {
              return {
                number: s.season_number,
                name: s.name || ("Season " + s.season_number),
                episodeCount: s.episode_count
              };
            })
        : [];

      return {
        runtime: runtime,
        genre: genre,
        overview: (details && details.overview) || "",
        tmdbRating: (details && details.vote_average) || 0,
        trailerUrl: trailerUrl,
        cast: cast,
        director: director,
        releaseDate: (details && (details.release_date || details.first_air_date)) || "",
        totalEpisodes: details ? details.number_of_episodes : 0,
        totalSeasons: details ? details.number_of_seasons : 0,
        seasons: seasons
      };
    } catch (err) { return null; }
  }

  async function fetchSimilarMovies(tmdbId, isTV) {
    if (!CFG.TMDB_READY || !tmdbId) return [];
    const mediaType = isTV ? "tv" : "movie";
    try {
      const res = await fetchWithTimeout(CFG.TMDB_API_URL + "/" + mediaType + "/" + encodeURIComponent(tmdbId) + "/similar?language=en-US&page=1", {}, 12000);
      if (!res.ok) return [];
      const data = await res.json();
      return (data.results || []).slice(0, 6).map(function (m) {
        const title = isTV ? (m.name || m.original_name || "Untitled") : (m.title || m.original_title || "Untitled");
        const dateStr = isTV ? m.first_air_date : m.release_date;
        return {
          tmdbId: m.id,
          sourceId: "tmdb-" + m.id,
          type: isTV ? "series" : "movie",
          title: title,
          year: (dateStr || "").slice(0, 4) || "—",
          releaseDate: dateStr || "",
          poster: posterUrl(m.poster_path, "w342"),
          overview: m.overview || "",
          rating: m.vote_average || 0
        };
      });
    } catch (err) { return []; }
  }

  function buildMovieObject(result, extra, status) {
    extra = extra || {};
    const isSeries = result.type === "series" || result.type === "tv";
    const movie = {
      id: "cv-" + Date.now() + "-" + Math.random().toString(36).slice(2, 7),
      sourceId: result.sourceId || ("manual-" + Date.now()),
      tmdbId: result.tmdbId || null, type: isSeries ? "series" : "movie",
      title: result.title || "Untitled", year: result.year || "—", releaseDate: extra.releaseDate || result.releaseDate || "",
      poster: result.poster || "", backdrop: result.backdrop || "", overview: extra.overview || result.overview || "",
      tmdbRating: extra.tmdbRating || Number(result.rating) || 0, genre: extra.genre || result.genre || "",
      runtime: extra.runtime || result.runtime || 0, cast: extra.cast || [], director: extra.director || "",
      trailerUrl: extra.trailerUrl || result.trailerUrl || "", watchUrl: "", downloadUrl: "",
      userRating: 0, notes: "", status: status || "want", favorite: false, addedAt: Date.now(), watchedAt: null
    };

    if (isSeries) {
      movie.episodes = [];
      if (Array.isArray(extra.seasons) && extra.seasons.length > 0) {
        movie.totalSeasons = extra.seasons.length;
        movie.seasons = extra.seasons;
        extra.seasons.forEach(function (s) {
          for (let ep = 1; ep <= s.episodeCount; ep++) {
            movie.episodes.push({
              season: s.number,
              number: ep,
              title: "",
              watched: false,
              watchedAt: null,
              rating: 0
            });
          }
        });
        movie.totalEpisodes = movie.episodes.length;
      } else {
        const total = extra.totalEpisodes || 6;
        movie.totalEpisodes = total;
        movie.totalSeasons = extra.totalSeasons || 0;
        for (let i = 1; i <= total; i++) {
          movie.episodes.push({ number: i, title: "", watched: false, watchedAt: null, rating: 0 });
        }
      }
    }
    return movie;
  }

  // 5-minute TTL in-memory cache (matches Android TmdbClient)
  const responseCache = new Map();
  const CACHE_TTL_MS = 5 * 60 * 1000;

  function clearCache() {
    responseCache.clear();
  }

  function formatDateYMD(ts) {
    const d = new Date(ts);
    const y = d.getFullYear();
    const m = String(d.getMonth() + 1).padStart(2, "0");
    const day = String(d.getDate()).padStart(2, "0");
    return y + "-" + m + "-" + day;
  }

  async function fetchJsonCached(url, timeoutMs) {
    const now = Date.now();
    const hit = responseCache.get(url);
    if (hit && hit.expiresAt > now) {
      return hit.data;
    }
    const res = await fetchWithTimeout(url, {}, timeoutMs || 15000);
    if (!res.ok) return null;
    const data = await res.json();
    if (responseCache.size > 120) responseCache.clear();
    responseCache.set(url, { data: data, expiresAt: now + CACHE_TTL_MS });
    return data;
  }

  function mapDiscoverItem(m, forceType) {
    if (!m || !m.id) return null;
    const mediaType = forceType || (m.media_type === "tv" ? "series" : "movie");
    if (m.media_type === "person") return null;
    const isTV = mediaType === "series" || mediaType === "tv";
    const poster = posterUrl(m.poster_path, "w500");
    if (!poster) return null;
    const title = isTV ? (m.name || m.original_name || "Untitled") : (m.title || m.original_title || "Untitled");
    const dateStr = isTV ? m.first_air_date : m.release_date;
    return {
      source: "tmdb",
      sourceId: "tmdb-" + m.id,
      tmdbId: m.id,
      type: isTV ? "series" : "movie",
      title: title,
      year: (dateStr || "").slice(0, 4) || "—",
      releaseDate: dateStr || "",
      poster: poster,
      backdrop: posterUrl(m.backdrop_path, "w1280"),
      overview: m.overview || "",
      rating: m.vote_average || 0,
      genre: "",
      runtime: 0,
      trailerUrl: ""
    };
  }

  async function fetchTrendingIndia() {
    if (!CFG.TMDB_READY) return [];
    const now = Date.now();
    const today = formatDateYMD(now);
    const yearAgo = formatDateYMD(now - 365 * 24 * 60 * 60 * 1000);
    const panIndiaUrl = CFG.TMDB_API_URL + "/discover/movie?with_original_language=hi%7Cte%7Cta%7Cml%7Ckn&region=IN&sort_by=popularity.desc&primary_release_date.gte=" + yearAgo + "&primary_release_date.lte=" + today + "&vote_count.gte=10&page=1";
    const globalIndiaUrl = CFG.TMDB_API_URL + "/trending/all/week?region=IN&language=en-US&page=1";
    try {
      const [panData, globData] = await Promise.all([
        fetchJsonCached(panIndiaUrl).catch(function () { return null; }),
        fetchJsonCached(globalIndiaUrl).catch(function () { return null; })
      ]);
      const panItems = ((panData && panData.results) || []).map(function (m) { return mapDiscoverItem(m, "movie"); }).filter(Boolean);
      const globItems = ((globData && globData.results) || []).map(function (m) { return mapDiscoverItem(m, null); }).filter(Boolean);
      const seen = new Set();
      const merged = [];
      panItems.slice(0, 14).concat(globItems.slice(0, 8)).forEach(function (it) {
        const key = it.type + "-" + it.tmdbId;
        if (!seen.has(key)) { seen.add(key); merged.push(it); }
      });
      return merged.slice(0, 20);
    } catch (err) { return []; }
  }

  async function fetchLatestHindiMovies() {
    if (!CFG.TMDB_READY) return [];
    const now = Date.now();
    const today = formatDateYMD(now);
    const tenMonthsAgo = formatDateYMD(now - 300 * 24 * 60 * 60 * 1000);
    const primaryUrl = CFG.TMDB_API_URL + "/discover/movie?with_original_language=hi&region=IN&sort_by=popularity.desc&primary_release_date.gte=" + tenMonthsAgo + "&primary_release_date.lte=" + today + "&vote_count.gte=5&page=1";
    const fallbackUrl = CFG.TMDB_API_URL + "/discover/movie?with_original_language=hi&region=IN&sort_by=popularity.desc&page=1";
    try {
      let data = await fetchJsonCached(primaryUrl).catch(function () { return null; });
      if (!data || !Array.isArray(data.results) || data.results.length < 4) {
        data = await fetchJsonCached(fallbackUrl).catch(function () { return null; });
      }
      return ((data && data.results) || []).map(function (m) { return mapDiscoverItem(m, "movie"); }).filter(Boolean).slice(0, 16);
    } catch (err) { return []; }
  }

  async function fetchIndianWebSeries() {
    if (!CFG.TMDB_READY) return [];
    const url = CFG.TMDB_API_URL + "/discover/tv?with_original_language=hi&sort_by=popularity.desc&vote_count.gte=5&page=1";
    try {
      const data = await fetchJsonCached(url);
      return ((data && data.results) || []).map(function (m) { return mapDiscoverItem(m, "series"); }).filter(Boolean).slice(0, 14);
    } catch (err) { return []; }
  }

  async function fetchSpecialShows() {
    if (!CFG.TMDB_READY) return [];
    const url = CFG.TMDB_API_URL + "/discover/tv?region=IN&sort_by=popularity.desc&vote_average.gte=7.4&vote_count.gte=80&page=1";
    try {
      const data = await fetchJsonCached(url);
      return ((data && data.results) || []).map(function (m) { return mapDiscoverItem(m, "series"); }).filter(Boolean).slice(0, 14);
    } catch (err) { return []; }
  }

  async function fetchUpcomingIndia() {
    if (!CFG.TMDB_READY) return [];
    const now = Date.now();
    const today = formatDateYMD(now);
    const later = formatDateYMD(now + 120 * 24 * 60 * 60 * 1000);
    const indiaUrl = CFG.TMDB_API_URL + "/discover/movie?with_original_language=hi%7Cte%7Cta%7Cml%7Ckn&region=IN&sort_by=popularity.desc&primary_release_date.gte=" + today + "&primary_release_date.lte=" + later + "&page=1";
    const globalUrl = CFG.TMDB_API_URL + "/discover/movie?language=en-US&region=IN&sort_by=popularity.desc&primary_release_date.gte=" + today + "&primary_release_date.lte=" + later + "&page=1";
    try {
      let data = await fetchJsonCached(indiaUrl).catch(function () { return null; });
      if (!data || !Array.isArray(data.results) || data.results.length < 4) {
        data = await fetchJsonCached(globalUrl).catch(function () { return null; });
      }
      return ((data && data.results) || []).map(function (m) { return mapDiscoverItem(m, "movie"); }).filter(Boolean).slice(0, 16);
    } catch (err) { return []; }
  }

  async function fetchSeasonEpisodes(tmdbId, seasonNumber) {
    if (!CFG.TMDB_READY || !tmdbId) return [];
    const url = CFG.TMDB_API_URL + "/tv/" + encodeURIComponent(tmdbId) + "/season/" + encodeURIComponent(seasonNumber) + "?language=en-US";
    try {
      const data = await fetchJsonCached(url);
      return ((data && data.episodes) || []).map(function (ep) {
        return {
          season: seasonNumber,
          number: ep.episode_number,
          title: ep.name || ("Episode " + ep.episode_number),
          watched: false
        };
      });
    } catch (err) { return []; }
  }

  window.CV_API = {
    searchMovies,
    searchTMDB,
    searchiTunes,
    fetchTMDBDetails,
    fetchSimilarMovies,
    fetchTrendingIndia,
    fetchLatestHindiMovies,
    fetchIndianWebSeries,
    fetchSpecialShows,
    fetchUpcomingIndia,
    fetchSeasonEpisodes,
    clearCache,
    buildMovieObject,
    posterUrl,
    fetchWithTimeout,
    prewarmTMDB,
    getTMDBStatus
  };
})();