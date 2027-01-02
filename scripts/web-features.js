/* =========================================================
   CINEVAULT — ANDROID PARITY WEB MODULE
   Auto-Sliding India Carousel, Discovery Shelves,
   Movie Preview Modal (no accidental auto-add),
   Canvas PNG Share Cards, First-Launch Guide,
   Auth Modal Polish & Episode Title Auto-Fetch
========================================================= */

(function () {
  "use strict";

  const CFG = window.CV_CONFIG;
  const state = window.CV;
  const API = window.CV_API;
  if (!CFG || !state || !API) return;

  const $ = function (id) { return document.getElementById(id); };
  const esc = function (s) {
    return String(s == null ? "" : s).replace(/[&<>"']/g, function (c) {
      return { "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c];
    });
  };
  const toast = function (msg, isErr) {
    if (window.CV_APP && window.CV_APP.toast) window.CV_APP.toast(msg, isErr);
  };

  const GUIDE_SEEN_KEY = "cv_seen_guide_v1";
  const SITE_URL = "https://shashwat0213.github.io/CINEVAULT/";

  /* ---------- Discovery State ---------- */
  const disc = {
    hindi: [],
    trending: [],
    series: [],
    special: [],
    upcoming: [],
    banner: [],
    slideIdx: 0,
    feedTab: "trending",
    loading: false,
    lastLoadedAt: 0,
    timer: null,
    paused: false
  };

  let activePreview = null;
  let previewDetails = null;
  let activeVaultCardMovie = null;

  /* ---------- Helpers ---------- */
  function vaultHasItem(item) {
    if (!item) return null;
    return state.vault.find(function (v) {
      return (item.tmdbId && v.tmdbId && String(v.tmdbId) === String(item.tmdbId) &&
              ((v.type === "series" || v.type === "tv") === (item.type === "series" || item.type === "tv"))) ||
             (item.sourceId && v.sourceId === item.sourceId) ||
             (v.title && item.title && v.title.toLowerCase() === item.title.toLowerCase() && String(v.year) === String(item.year));
    }) || null;
  }

  function safeHttp(url) {
    if (window.CV_APP && window.CV_APP.safeUrl) return window.CV_APP.safeUrl(url);
    try {
      const u = new URL(url);
      return (u.protocol === "https:" || u.protocol === "http:") ? u.href : "";
    } catch (e) { return ""; }
  }

  /* =========================================================
     1. AUTO-SLIDING INDIA HERO BANNER CAROUSEL
  ========================================================= */
  function buildBannerItems() {
    const pick = function (arr, n) {
      return arr.filter(function (x) { return x.backdrop || x.poster; }).slice(0, n);
    };
    const combined = []
      .concat(pick(disc.hindi, 2))
      .concat(pick(disc.trending, 2))
      .concat(pick(disc.series, 1))
      .concat(pick(disc.special, 2));
    const seen = new Set();
    const out = [];
    combined.forEach(function (it) {
      const k = it.type + "-" + it.tmdbId;
      if (!seen.has(k)) { seen.add(k); out.push(it); }
    });
    return out.slice(0, 7);
  }

  function bannerBadge(item) {
    if (item.type === "series" && disc.special.some(function (s) { return s.tmdbId === item.tmdbId; })) return "SPECIAL SHOW";
    if (item.type === "series" && disc.series.some(function (s) { return s.tmdbId === item.tmdbId; })) return "INDIAN SERIES";
    if (item.type === "movie" && disc.hindi.some(function (s) { return s.tmdbId === item.tmdbId; })) return "LATEST HINDI";
    return "TRENDING IN INDIA";
  }

  function renderCarousel() {
    const root = $("cvCarouselWrap");
    if (!root) return;
    disc.banner = buildBannerItems();
    if (!disc.banner.length) {
      root.innerHTML = "";
      return;
    }
    if (disc.slideIdx >= disc.banner.length) disc.slideIdx = 0;

    const slidesHtml = disc.banner.map(function (item, idx) {
      const inVault = !!vaultHasItem(item);
      const isTV = item.type === "series" || item.type === "tv";
      const bg = item.backdrop || item.poster;
      return '<div class="cv-slide' + (idx === disc.slideIdx ? " active" : "") + '" data-bidx="' + idx + '">' +
        '<img class="cv-slide-img" src="' + esc(bg) + '" alt="' + esc(item.title) + '" loading="' + (idx === 0 ? "eager" : "lazy") + '">' +
        '<div class="cv-slide-grad"></div>' +
        '<div class="cv-slide-badge">' +
          '<span>' + esc(bannerBadge(item)) + '</span>' +
          (item.rating > 0 ? '<span class="cv-slide-rating">★ ' + Number(item.rating).toFixed(1) + '</span>' : '') +
        '</div>' +
        '<div class="cv-slide-content">' +
          '<h2 class="cv-slide-title">' + esc(item.title) + '</h2>' +
          '<div class="cv-slide-meta">' + esc(item.year || "—") + ' • ' + (isTV ? "Web Series" : "Feature Film") + '</div>' +
          (item.overview ? '<p class="cv-slide-overview">' + esc(item.overview) + '</p>' : '') +
          '<div class="cv-slide-actions">' +
            '<button type="button" class="cv-btn-premium' + (inVault ? " in-vault" : "") + '" data-badd="' + idx + '">' +
              (inVault ? "✓ In Watchlist" : "＋ Add to Watchlist") +
            '</button>' +
            '<button type="button" class="cv-btn-glass" data-bprev="' + idx + '">ℹ Details &amp; Trailer</button>' +
          '</div>' +
        '</div>' +
      '</div>';
    }).join("");

    const dotsHtml = disc.banner.map(function (_, idx) {
      return '<button type="button" class="cv-carousel-dot' + (idx === disc.slideIdx ? " active" : "") + '" data-bdot="' + idx + '" aria-label="Slide ' + (idx + 1) + '"></button>';
    }).join("");

    root.innerHTML =
      '<div class="cv-carousel-viewport" id="cvCarouselViewport">' +
        '<div class="cv-carousel-track" id="cvCarouselTrack" style="transform:translateX(-' + (disc.slideIdx * 100) + '%)">' +
          slidesHtml +
        '</div>' +
        (disc.banner.length > 1
          ? '<button type="button" class="cv-carousel-arrow prev" id="cvCarPrev" aria-label="Previous slide">‹</button>' +
            '<button type="button" class="cv-carousel-arrow next" id="cvCarNext" aria-label="Next slide">›</button>'
          : '') +
      '</div>' +
      (disc.banner.length > 1 ? '<div class="cv-carousel-dots" id="cvCarDots">' + dotsHtml + '</div>' : '');

    const vp = $("cvCarouselViewport");
    if (vp) {
      vp.addEventListener("mouseenter", function () { disc.paused = true; });
      vp.addEventListener("mouseleave", function () { disc.paused = false; });
      let startX = null;
      vp.addEventListener("touchstart", function (e) { startX = e.touches[0].clientX; }, { passive: true });
      vp.addEventListener("touchend", function (e) {
        if (startX === null) return;
        const dx = e.changedTouches[0].clientX - startX;
        startX = null;
        if (Math.abs(dx) > 45) goToSlide(disc.slideIdx + (dx < 0 ? 1 : -1));
      }, { passive: true });
    }

    const prev = $("cvCarPrev");
    const next = $("cvCarNext");
    if (prev) prev.addEventListener("click", function (e) { e.stopPropagation(); goToSlide(disc.slideIdx - 1); });
    if (next) next.addEventListener("click", function (e) { e.stopPropagation(); goToSlide(disc.slideIdx + 1); });

    root.querySelectorAll("[data-bdot]").forEach(function (d) {
      d.addEventListener("click", function () { goToSlide(parseInt(d.dataset.bdot, 10)); });
    });
    root.querySelectorAll("[data-badd]").forEach(function (btn) {
      btn.addEventListener("click", function (e) {
        e.stopPropagation();
        const item = disc.banner[parseInt(btn.dataset.badd, 10)];
        if (!item) return;
        const existing = vaultHasItem(item);
        if (existing) {
          if (window.CV_APP && window.CV_APP.openModal) window.CV_APP.openModal(existing.id);
        } else {
          quickAddItem(item);
        }
      });
    });
    root.querySelectorAll("[data-bprev]").forEach(function (btn) {
      btn.addEventListener("click", function (e) {
        e.stopPropagation();
        const item = disc.banner[parseInt(btn.dataset.bprev, 10)];
        if (item) openPreview(item);
      });
    });
    root.querySelectorAll(".cv-slide").forEach(function (slide) {
      slide.addEventListener("click", function () {
        const item = disc.banner[parseInt(slide.dataset.bidx, 10)];
        if (item) openPreview(item);
      });
    });

    startCarouselTimer();
  }

  function goToSlide(idx) {
    if (!disc.banner.length) return;
    disc.slideIdx = ((idx % disc.banner.length) + disc.banner.length) % disc.banner.length;
    const track = $("cvCarouselTrack");
    if (track) track.style.transform = "translateX(-" + (disc.slideIdx * 100) + "%)";
    document.querySelectorAll("#cvCarouselWrap .cv-slide").forEach(function (el, i) {
      el.classList.toggle("active", i === disc.slideIdx);
    });
    document.querySelectorAll("#cvCarDots .cv-carousel-dot").forEach(function (el, i) {
      el.classList.toggle("active", i === disc.slideIdx);
    });
  }

  function startCarouselTimer() {
    if (disc.timer) clearInterval(disc.timer);
    if (disc.banner.length <= 1) return;
    disc.timer = setInterval(function () {
      if (!disc.paused && !document.hidden) goToSlide(disc.slideIdx + 1);
    }, 4200);
  }

  /* =========================================================
     2. INDIA EDITION DISCOVERY SHELVES
  ========================================================= */
  function cardHtml(item, badgeText, storeArrName, idx) {
    const inVault = !!vaultHasItem(item);
    const isTV = item.type === "series" || item.type === "tv";
    const sub = (item.year && item.year !== "—" ? item.year : "") +
                (item.year && item.year !== "—" ? " • " : "") +
                (item.releaseDate && storeArrName === "upcoming" ? item.releaseDate : (isTV ? "Series" : "Movie"));
    return '<div class="cv-poster-card" data-store="' + storeArrName + '" data-idx="' + idx + '">' +
      '<div class="cv-poster-frame">' +
        '<img src="' + esc(item.poster) + '" alt="' + esc(item.title) + '" loading="lazy" onerror="this.src=\'https://placehold.co/300x450/1a1030/6366f1?text=CineVault\'">' +
        (badgeText ? '<span class="cv-poster-badge">' + esc(badgeText) + '</span>' : '') +
        (item.rating > 0 ? '<span class="cv-poster-rating">★ ' + Number(item.rating).toFixed(1) + '</span>' : '') +
        '<button type="button" class="cv-poster-quick' + (inVault ? " added" : "") + '" data-qstore="' + storeArrName + '" data-qidx="' + idx + '" title="' + (inVault ? "In Watchlist" : "Add to Watchlist") + '">' +
          (inVault ? "✓" : "+") +
        '</button>' +
      '</div>' +
      '<div class="cv-poster-title">' + esc(item.title) + '</div>' +
      '<div class="cv-poster-sub">' + esc(sub) + '</div>' +
    '</div>';
  }

  function shelfHtml(title, tag, items, badge, storeName) {
    if (!items.length) return "";
    return '<section class="cv-shelf">' +
      '<div class="cv-shelf-head">' +
        '<div class="cv-shelf-title-wrap">' +
          '<h3 class="cv-shelf-title">' + esc(title) + '</h3>' +
          '<span class="cv-shelf-tag">' + esc(tag) + '</span>' +
        '</div>' +
      '</div>' +
      '<div class="cv-shelf-row">' +
        items.map(function (it, i) { return cardHtml(it, badge, storeName, i); }).join("") +
      '</div>' +
    '</section>';
  }

  function renderDiscoverShelves() {
    const root = $("cvDiscoverRoot");
    if (!root) return;

    if (disc.loading && !disc.trending.length && !disc.hindi.length) {
      root.innerHTML =
        '<div class="cv-discover-grid">' +
          '<div class="cv-discover-skeleton"></div>'.repeat(6) +
        '</div>';
      return;
    }

    const activeList = disc.feedTab === "upcoming" ? disc.upcoming : disc.trending;
    const activeStore = disc.feedTab === "upcoming" ? "upcoming" : "trending";

    let html = "";
    html += shelfHtml("Latest Hindi Movies", "BOLLYWOOD", disc.hindi, "HINDI", "hindi");
    html += shelfHtml("Popular Indian Series", "OTT", disc.series, "SERIES", "series");
    html += shelfHtml("Special Shows", "TOP RATED", disc.special, "SPECIAL", "special");

    if (disc.trending.length || disc.upcoming.length) {
      html += '<section class="cv-shelf">' +
        '<div class="cv-shelf-head">' +
          '<div class="cv-feed-tabs">' +
            '<button type="button" class="cv-feed-pill' + (disc.feedTab === "trending" ? " active" : "") + '" data-ftab="trending">Trending in India</button>' +
            '<button type="button" class="cv-feed-pill' + (disc.feedTab === "upcoming" ? " active" : "") + '" data-ftab="upcoming">Upcoming</button>' +
          '</div>' +
          '<button type="button" class="cv-feed-refresh" id="cvDiscoverRefreshBtn">' + (disc.loading ? "Refreshing..." : "↻ Refresh") + '</button>' +
        '</div>' +
        '<div class="cv-discover-grid">' +
          activeList.map(function (it, i) { return cardHtml(it, activeStore === "upcoming" ? "SOON" : "", activeStore, i); }).join("") +
        '</div>' +
      '</section>';
    }

    root.innerHTML = html;

    root.querySelectorAll("[data-ftab]").forEach(function (btn) {
      btn.addEventListener("click", function () {
        disc.feedTab = btn.dataset.ftab;
        renderDiscoverShelves();
      });
    });
    const refBtn = $("cvDiscoverRefreshBtn");
    if (refBtn) {
      refBtn.addEventListener("click", function () {
        loadDiscoverFeeds(true);
      });
    }
    root.querySelectorAll("[data-qstore]").forEach(function (btn) {
      btn.addEventListener("click", function (e) {
        e.stopPropagation();
        const arr = disc[btn.dataset.qstore] || [];
        const item = arr[parseInt(btn.dataset.qidx, 10)];
        if (!item) return;
        const existing = vaultHasItem(item);
        if (existing) {
          if (window.CV_APP && window.CV_APP.openModal) window.CV_APP.openModal(existing.id);
        } else {
          quickAddItem(item);
        }
      });
    });
    root.querySelectorAll(".cv-poster-card").forEach(function (card) {
      card.addEventListener("click", function () {
        const arr = disc[card.dataset.store] || [];
        const item = arr[parseInt(card.dataset.idx, 10)];
        if (item) openPreview(item);
      });
    });
  }

  async function loadDiscoverFeeds(force) {
    if (!CFG.TMDB_READY || !API.fetchTrendingIndia) return;
    if (!force && disc.lastLoadedAt && (Date.now() - disc.lastLoadedAt < 5 * 60 * 1000)) return;
    if (disc.loading) return;

    disc.loading = true;
    if (force && API.clearCache) API.clearCache();
    renderDiscoverShelves();

    try {
      const [hindi, trending, series, special, upcoming] = await Promise.all([
        API.fetchLatestHindiMovies(),
        API.fetchTrendingIndia(),
        API.fetchIndianWebSeries(),
        API.fetchSpecialShows(),
        API.fetchUpcomingIndia()
      ]);
      if (hindi.length) disc.hindi = hindi;
      if (trending.length) disc.trending = trending;
      if (series.length) disc.series = series;
      if (special.length) disc.special = special;
      if (upcoming.length) disc.upcoming = upcoming;
      disc.lastLoadedAt = Date.now();
    } catch (e) {
      console.warn("Discover feed load failed:", e);
    } finally {
      disc.loading = false;
      renderCarousel();
      renderDiscoverShelves();
    }
  }

  async function quickAddItem(item) {
    if (window.CV_APP && window.CV_APP.addMovieFromResult) {
      await window.CV_APP.addMovieFromResult(item);
      renderCarousel();
      renderDiscoverShelves();
      syncPreviewAddBtn();
    }
  }

  /* =========================================================
     3. MOVIE PREVIEW MODAL (Read Details / Trailer / Where to Watch)
  ========================================================= */
  function syncPreviewAddBtn() {
    const btn = $("cvPrevAddBtn");
    if (!btn || !activePreview) return;
    const existing = vaultHasItem(activePreview);
    btn.textContent = existing ? "✓ Open in Watchlist" : "＋ Add to Watchlist";
    btn.classList.toggle("in-vault", !!existing);
  }

  async function openPreview(item) {
    const modal = $("cvPreviewModal");
    if (!modal || !item) return;

    activePreview = item;
    previewDetails = null;
    const isTV = item.type === "series" || item.type === "tv";

    const bgEl = $("cvPrevBg");
    const posterEl = $("cvPrevPoster");
    const titleEl = $("cvPrevTitle");
    const tagsEl = $("cvPrevTags");
    const descEl = $("cvPrevOverview");
    const castEl = $("cvPrevCast");
    const trailerBtn = $("cvPrevTrailerBtn");
    const watchBox = $("cvPrevWatchBox");

    if (bgEl) bgEl.src = item.backdrop || item.poster || "";
    if (posterEl) {
      posterEl.src = item.poster || "";
      posterEl.onerror = function () {
        this.onerror = null;
        this.src = "https://placehold.co/300x450/1a1030/6366f1?text=" + encodeURIComponent(item.title || "Movie");
      };
    }
    if (titleEl) titleEl.textContent = item.title || "Untitled";
    if (descEl) descEl.textContent = item.overview || "Fetching details...";
    if (castEl) castEl.textContent = "";
    if (trailerBtn) trailerBtn.style.display = item.trailerUrl ? "" : "none";
    syncPreviewAddBtn();

    const buildTags = function (extra) {
      let t = '<span class="tag">📅 ' + esc(item.year || "—") + '</span>';
      t += '<span class="tag">' + (isTV ? "📺 Web Series" : "🎬 Movie") + '</span>';
      const rating = (extra && extra.tmdbRating) || item.rating || 0;
      if (rating > 0) t += '<span class="tag rating">⭐ TMDB ' + Number(rating).toFixed(1) + '</span>';
      if (extra && extra.runtime) t += '<span class="tag">⏱️ ' + extra.runtime + ' min</span>';
      if (extra && extra.genre) t += '<span class="tag">🎭 ' + esc(extra.genre) + '</span>';
      if (extra && extra.totalSeasons && isTV) t += '<span class="tag">📚 ' + extra.totalSeasons + ' Season' + (extra.totalSeasons > 1 ? "s" : "") + '</span>';
      if (tagsEl) tagsEl.innerHTML = t;
    };
    buildTags(null);

    if (watchBox) {
      if (window.CV_WATCH && window.CV_WATCH.buildWatchSection) {
        watchBox.innerHTML = '<div class="watch-loading"><span class="spinner"></span>Loading India streaming providers...</div>';
      } else {
        watchBox.innerHTML = "";
      }
    }

    modal.classList.add("on");
    modal.setAttribute("aria-hidden", "false");
    document.body.style.overflow = "hidden";

    if (item.tmdbId) {
      const [details, watchData] = await Promise.all([
        API.fetchTMDBDetails ? API.fetchTMDBDetails(item.tmdbId, isTV).catch(function () { return null; }) : null,
        (window.CV_WATCH && window.CV_WATCH.fetchWatchProviders) ? window.CV_WATCH.fetchWatchProviders(item.tmdbId, isTV).catch(function () { return null; }) : null
      ]);

      if (!activePreview || activePreview.tmdbId !== item.tmdbId) return;
      previewDetails = details;
      if (details) {
        buildTags(details);
        if (details.overview && descEl) descEl.textContent = details.overview;
        const metaParts = [];
        if (details.director) metaParts.push("Director: " + details.director);
        if (details.cast && details.cast.length) metaParts.push("Cast: " + details.cast.slice(0, 5).join(", "));
        if (castEl) castEl.textContent = metaParts.join(" • ");
        if (trailerBtn && (details.trailerUrl || item.trailerUrl)) {
          trailerBtn.style.display = "";
        }
      }
      if (watchBox && window.CV_WATCH && window.CV_WATCH.buildWatchSection) {
        watchBox.innerHTML = window.CV_WATCH.buildWatchSection(item, watchData);
      }
    }
  }

  function closePreview() {
    const modal = $("cvPreviewModal");
    if (!modal) return;
    modal.classList.remove("on");
    modal.setAttribute("aria-hidden", "true");
    document.body.style.overflow = "";
    activePreview = null;
    previewDetails = null;
  }

  /* =========================================================
     4. RICH CANVAS PNG SHARE CARDS (Movie & Vault)
  ========================================================= */
  function loadImg(url, allowCors) {
    return new Promise(function (resolve) {
      if (!url) return resolve(null);
      const img = new Image();
      if (allowCors) img.crossOrigin = "anonymous";
      const t = setTimeout(function () { resolve(null); }, 4500);
      img.onload = function () { clearTimeout(t); resolve(img); };
      img.onerror = function () { clearTimeout(t); resolve(null); };
      img.src = url;
    });
  }

  function roundRect(ctx, x, y, w, h, r) {
    ctx.beginPath();
    ctx.moveTo(x + r, y);
    ctx.arcTo(x + w, y, x + w, y + h, r);
    ctx.arcTo(x + w, y + h, x, y + h, r);
    ctx.arcTo(x, y + h, x, y, r);
    ctx.arcTo(x, y, x + w, y, r);
    ctx.closePath();
  }

  function wrapLines(ctx, text, maxW, maxLines) {
    const words = String(text || "").split(/\s+/);
    const lines = [];
    let cur = "";
    for (let i = 0; i < words.length; i++) {
      const test = cur ? cur + " " + words[i] : words[i];
      if (ctx.measureText(test).width > maxW && cur) {
        lines.push(cur);
        cur = words[i];
        if (lines.length === maxLines - 1) break;
      } else {
        cur = test;
      }
    }
    if (cur) lines.push(cur);
    return lines;
  }

  async function renderMovieCardCanvas(movie) {
    const W = 1080, H = 620;
    const canvas = document.createElement("canvas");
    canvas.width = W;
    canvas.height = H;
    const ctx = canvas.getContext("2d");

    // Rich obsidian + indigo cinema background
    const bg = ctx.createLinearGradient(0, 0, W, H);
    bg.addColorStop(0, "#0b0a17");
    bg.addColorStop(0.55, "#151231");
    bg.addColorStop(1, "#090812");
    ctx.fillStyle = bg;
    ctx.fillRect(0, 0, W, H);

    // Subtle glow orb
    const orb = ctx.createRadialGradient(W * 0.82, H * 0.2, 20, W * 0.82, H * 0.2, 420);
    orb.addColorStop(0, "rgba(99,102,241,0.34)");
    orb.addColorStop(1, "rgba(99,102,241,0)");
    ctx.fillStyle = orb;
    ctx.fillRect(0, 0, W, H);

    // Card frame border
    roundRect(ctx, 22, 22, W - 44, H - 44, 30);
    ctx.strokeStyle = "rgba(255,255,255,0.12)";
    ctx.lineWidth = 2;
    ctx.stroke();

    // Load poster & logo safely (same-origin logo always works; TMDB poster uses CORS)
    const [posterImg, logoImg] = await Promise.all([
      loadImg(movie.poster, true),
      loadImg("icons/cinevault-logo.png", false)
    ]);

    // Poster frame
    const px = 64, py = 72, pw = 295, ph = 442;
    ctx.save();
    roundRect(ctx, px, py, pw, ph, 22);
    ctx.clip();
    if (posterImg) {
      ctx.drawImage(posterImg, px, py, pw, ph);
    } else {
      const pg = ctx.createLinearGradient(px, py, px + pw, py + ph);
      pg.addColorStop(0, "#312e81");
      pg.addColorStop(1, "#1e1b4b");
      ctx.fillStyle = pg;
      ctx.fillRect(px, py, pw, ph);
      ctx.fillStyle = "#e0e7ff";
      ctx.font = "bold 64px sans-serif";
      ctx.textAlign = "center";
      ctx.fillText("🎬", px + pw / 2, py + ph / 2 + 16);
      ctx.textAlign = "left";
    }
    ctx.restore();

    roundRect(ctx, px, py, pw, ph, 22);
    ctx.strokeStyle = "rgba(255,255,255,0.18)";
    ctx.lineWidth = 2;
    ctx.stroke();

    // Right column text
    const tx = 404, maxW = W - tx - 72;
    ctx.fillStyle = "#a5b4fc";
    ctx.font = "700 18px system-ui, -apple-system, sans-serif";
    const isTV = movie.type === "series" || movie.type === "tv";
    ctx.fillText((isTV ? "WEB SERIES" : "MOVIE") + "  •  " + (movie.year || "—"), tx, 118);

    ctx.fillStyle = "#ffffff";
    ctx.font = "800 48px system-ui, -apple-system, sans-serif";
    const titleLines = wrapLines(ctx, movie.title || "Untitled", maxW, 2);
    let cy = 178;
    titleLines.forEach(function (ln) {
      ctx.fillText(ln, tx, cy);
      cy += 56;
    });

    // Rating pill
    const ratingVal = Number(movie.userRating || movie.tmdbRating || movie.rating || 0);
    if (ratingVal > 0) {
      const label = (movie.userRating ? "MY RATING  ★ " + ratingVal + "/5" : "TMDB  ★ " + ratingVal.toFixed(1));
      ctx.font = "700 20px system-ui, -apple-system, sans-serif";
      const tw = ctx.measureText(label).width + 34;
      roundRect(ctx, tx, cy + 4, tw, 40, 12);
      ctx.fillStyle = "rgba(245,158,11,0.18)";
      ctx.fill();
      ctx.strokeStyle = "rgba(245,158,11,0.5)";
      ctx.lineWidth = 1.5;
      ctx.stroke();
      ctx.fillStyle = "#fbbf24";
      ctx.fillText(label, tx + 17, cy + 31);
      cy += 64;
    }

    // Genre
    if (movie.genre) {
      ctx.fillStyle = "rgba(226,232,240,0.78)";
      ctx.font = "600 20px system-ui, -apple-system, sans-serif";
      ctx.fillText(movie.genre.slice(0, 48), tx, cy + 20);
      cy += 42;
    }

    // Overview
    if (movie.overview) {
      ctx.fillStyle = "rgba(203,213,225,0.78)";
      ctx.font = "400 20px system-ui, -apple-system, sans-serif";
      const ovLines = wrapLines(ctx, movie.overview, maxW, 4);
      let oy = cy + 26;
      ovLines.forEach(function (ln) {
        ctx.fillText(ln, tx, oy);
        oy += 30;
      });
    }

    // Footer branding
    ctx.strokeStyle = "rgba(255,255,255,0.12)";
    ctx.beginPath();
    ctx.moveTo(tx, 502);
    ctx.lineTo(W - 64, 502);
    ctx.stroke();

    if (logoImg) {
      ctx.save();
      roundRect(ctx, tx, 518, 44, 44, 10);
      ctx.clip();
      ctx.drawImage(logoImg, tx, 518, 44, 44);
      ctx.restore();
    }
    ctx.fillStyle = "#ffffff";
    ctx.font = "800 22px system-ui, -apple-system, sans-serif";
    ctx.fillText("CineVault", tx + (logoImg ? 56 : 0), 539);
    ctx.fillStyle = "#94a3b8";
    ctx.font = "500 15px system-ui, -apple-system, sans-serif";
    ctx.fillText("shashwat0213.github.io/CINEVAULT", tx + (logoImg ? 56 : 0), 560);

    return canvas;
  }

  async function renderVaultCardCanvas() {
    const W = 1080, H = 560;
    const canvas = document.createElement("canvas");
    canvas.width = W;
    canvas.height = H;
    const ctx = canvas.getContext("2d");

    const bg = ctx.createLinearGradient(0, 0, W, H);
    bg.addColorStop(0, "#0b0a17");
    bg.addColorStop(0.5, "#191538");
    bg.addColorStop(1, "#0a0914");
    ctx.fillStyle = bg;
    ctx.fillRect(0, 0, W, H);

    const orb = ctx.createRadialGradient(200, 140, 10, 200, 140, 380);
    orb.addColorStop(0, "rgba(139,92,246,0.34)");
    orb.addColorStop(1, "rgba(139,92,246,0)");
    ctx.fillStyle = orb;
    ctx.fillRect(0, 0, W, H);

    roundRect(ctx, 22, 22, W - 44, H - 44, 30);
    ctx.strokeStyle = "rgba(255,255,255,0.12)";
    ctx.lineWidth = 2;
    ctx.stroke();

    const logoImg = await loadImg("icons/cinevault-logo.png", false);
    if (logoImg) {
      ctx.save();
      roundRect(ctx, 72, 68, 56, 56, 14);
      ctx.clip();
      ctx.drawImage(logoImg, 72, 68, 56, 56);
      ctx.restore();
    }
    ctx.fillStyle = "#ffffff";
    ctx.font = "800 34px system-ui, -apple-system, sans-serif";
    ctx.fillText("My CineVault", 146, 106);
    ctx.fillStyle = "#a5b4fc";
    ctx.font = "600 18px system-ui, -apple-system, sans-serif";
    ctx.fillText("MOVIE & SERIES TRACKER  •  INDIA EDITION", 146, 134);

    const v = state.vault;
    const watched = v.filter(function (m) { return m.status === "watched"; }).length;
    const favs = v.filter(function (m) { return m.favorite; }).length;
    const watching = v.filter(function (m) { return m.status === "watching"; }).length;

    const stats = [
      { n: String(v.length), l: "TOTAL" },
      { n: String(watched), l: "WATCHED" },
      { n: String(watching), l: "WATCHING" },
      { n: String(favs), l: "FAVORITES" }
    ];
    stats.forEach(function (st, i) {
      const bx = 72 + i * 240, by = 186, bw = 216, bh = 132;
      roundRect(ctx, bx, by, bw, bh, 20);
      ctx.fillStyle = "rgba(255,255,255,0.06)";
      ctx.fill();
      ctx.strokeStyle = "rgba(255,255,255,0.1)";
      ctx.lineWidth = 1.5;
      ctx.stroke();
      ctx.fillStyle = "#ffffff";
      ctx.font = "800 46px system-ui, -apple-system, sans-serif";
      ctx.textAlign = "center";
      ctx.fillText(st.n, bx + bw / 2, by + 68);
      ctx.fillStyle = "#94a3b8";
      ctx.font = "700 16px system-ui, -apple-system, sans-serif";
      ctx.fillText(st.l, bx + bw / 2, by + 102);
    });
    ctx.textAlign = "left";

    const topFavs = v.filter(function (m) { return m.favorite; }).slice(0, 3);
    if (topFavs.length) {
      ctx.fillStyle = "#fbbf24";
      ctx.font = "700 18px system-ui, -apple-system, sans-serif";
      ctx.fillText("TOP FAVORITES", 72, 376);
      ctx.fillStyle = "#e2e8f0";
      ctx.font = "600 22px system-ui, -apple-system, sans-serif";
      ctx.fillText(topFavs.map(function (m) { return m.title; }).join("   •   ").slice(0, 68), 72, 412);
    }

    ctx.fillStyle = "#94a3b8";
    ctx.font = "500 18px system-ui, -apple-system, sans-serif";
    ctx.fillText("Track yours free at " + SITE_URL, 72, 496);
    return canvas;
  }

  async function shareCanvas(canvas, filename, title, text) {
    try {
      const blob = await new Promise(function (resolve) { canvas.toBlob(resolve, "image/png"); });
      if (!blob) throw new Error("Canvas tainted");
      const file = new File([blob], filename, { type: "image/png" });
      if (navigator.canShare && navigator.canShare({ files: [file] })) {
        await navigator.share({ title: title, text: text, files: [file] });
        return;
      }
      const url = URL.createObjectURL(blob);
      const a = document.createElement("a");
      a.href = url;
      a.download = filename;
      document.body.appendChild(a);
      a.click();
      a.remove();
      setTimeout(function () { URL.revokeObjectURL(url); }, 1500);
      if (navigator.clipboard) navigator.clipboard.writeText(text).catch(function () {});
      toast("🖼 Share Card PNG downloaded!");
    } catch (e) {
      if (navigator.share) {
        navigator.share({ title: title, text: text, url: SITE_URL }).catch(function () {});
      } else if (navigator.clipboard) {
        navigator.clipboard.writeText(text).then(function () { toast("✓ Share text copied!"); });
      }
    }
  }

  async function shareMovieCard(movie) {
    if (!movie) return;
    toast("🎨 Creating share card...");
    const canvas = await renderMovieCardCanvas(movie);
    const link = buildMovieDeepLink(movie);
    const text = "🎬 " + movie.title + " (" + (movie.year || "—") + ")" +
                 (movie.tmdbRating ? "\n⭐ TMDB " + Number(movie.tmdbRating).toFixed(1) : "") +
                 "\n\n🔗 View on CineVault: " + link +
                 "\n📱 Download Android App: " + ANDROID_APK_URL;
    const safeName = (movie.title || "movie").replace(/[^a-z0-9]+/gi, "_").toLowerCase();
    await shareCanvas(canvas, "cinevault_" + safeName + ".png", movie.title, text);
  }

  async function openVaultCardPreview() {
    const wrap = $("cvShareCardPreview");
    if (!wrap) return;
    wrap.innerHTML = "";
    const canvas = await renderVaultCardCanvas();
    wrap.appendChild(canvas);
    activeVaultCardMovie = canvas;
  }

  async function downloadVaultCard() {
    const canvas = activeVaultCardMovie || (await renderVaultCardCanvas());
    const text = "🎬 My CineVault — " + state.vault.length + " movies & series tracked!\n\n🌐 Website: " + SITE_URL + "\n📱 Download Android App: " + ANDROID_APK_URL;
    await shareCanvas(canvas, "my_cinevault_card.png", "My CineVault", text);
  }

  /* =========================================================
     5. FIRST-LAUNCH QUICK GUIDE MODAL
  ========================================================= */
  function openGuide() {
    const m = $("cvGuideModal");
    if (!m) return;
    m.classList.add("on");
    m.setAttribute("aria-hidden", "false");
    document.body.style.overflow = "hidden";
  }

  function closeGuide() {
    const m = $("cvGuideModal");
    if (!m) return;
    m.classList.remove("on");
    m.setAttribute("aria-hidden", "true");
    document.body.style.overflow = "";
    try { localStorage.setItem(GUIDE_SEEN_KEY, "1"); } catch (e) {}
  }

  /* =========================================================
     6. AUTH MODAL SEGMENTED TABS & PASSWORD EYE TOGGLE
  ========================================================= */
  function initAuthPolish() {
    const segIn = $("gwSegLogin");
    const segUp = $("gwSegSignup");
    const switchBtn = $("gatewaySwitchBtn");
    const nameField = $("gatewayNameField");
    const titleEl = $("gatewayTitle");
    const subEl = $("gatewaySub");
    const submitBtn = $("gatewaySubmitBtn");
    const forgotBtn = $("gatewayForgotBtn");
    const toggleText = $("gatewayToggleText");
    const pwToggle = $("gatewayPwToggle");
    const pwInput = $("gatewayPassword");
    const headerSignIn = $("headerSignInBtn");

    function setAuthMode(isLogin) {
      if (segIn) segIn.classList.toggle("active", isLogin);
      if (segUp) segUp.classList.toggle("active", !isLogin);
      if (window.CV_AUTH && window.CV_AUTH.setGatewayMessage) window.CV_AUTH.setGatewayMessage("");
      if (isLogin) {
        if (titleEl) titleEl.textContent = "Welcome Back";
        if (subEl) subEl.textContent = "Sign in to sync your watchlist across web & Android.";
        if (submitBtn) { submitBtn.textContent = "Sign In"; submitBtn.dataset.mode = "login"; }
        if (nameField) nameField.style.display = "none";
        if (forgotBtn) forgotBtn.style.display = "inline-block";
        if (switchBtn) switchBtn.textContent = "Sign Up";
        if (toggleText) toggleText.textContent = "Don't have an account? ";
      } else {
        if (titleEl) titleEl.textContent = "Join CineVault";
        if (subEl) subEl.textContent = "Create an account to start tracking your universe.";
        if (submitBtn) { submitBtn.textContent = "Create Account"; submitBtn.dataset.mode = "signup"; }
        if (nameField) nameField.style.display = "block";
        if (forgotBtn) forgotBtn.style.display = "none";
        if (switchBtn) switchBtn.textContent = "Sign In";
        if (toggleText) toggleText.textContent = "Already have an account? ";
      }
    }

    if (segIn) segIn.addEventListener("click", function () { setAuthMode(true); });
    if (segUp) segUp.addEventListener("click", function () { setAuthMode(false); });
    if (pwToggle && pwInput) {
      pwToggle.addEventListener("click", function () {
        const show = pwInput.type === "password";
        pwInput.type = show ? "text" : "password";
        pwToggle.textContent = show ? "🙈" : "👁";
      });
    }
    if (headerSignIn) {
      headerSignIn.addEventListener("click", function () {
        const modal = $("authGatewayModal");
        if (modal) {
          setAuthMode(true);
          modal.classList.add("open");
        }
      });
    }
    window.addEventListener("authStateChanged", function () {
      if (headerSignIn) headerSignIn.style.display = window.CV_USER ? "none" : "";
    });
  }

  /* =========================================================
     7. EPISODE TITLE AUTO-FETCH FROM TMDB
  ========================================================= */
  async function fetchEpisodeTitlesForCurrent() {
    if (!state.modalId || !API.fetchSeasonEpisodes) return;
    const movie = state.vault.find(function (v) { return v.id === state.modalId; });
    if (!movie || !movie.tmdbId || !Array.isArray(movie.episodes)) {
      toast("TMDB ID required to fetch episode titles", true);
      return;
    }
    const seasons = Array.from(new Set(movie.episodes.map(function (ep) { return ep.season || 1; })));
    toast("⏳ Fetching episode titles...");
    let updated = 0;
    for (let i = 0; i < seasons.length; i++) {
      const sNum = seasons[i];
      const fetched = await API.fetchSeasonEpisodes(movie.tmdbId, sNum);
      fetched.forEach(function (fe) {
        const target = movie.episodes.find(function (e) {
          return (e.season || 1) === sNum && Number(e.number) === Number(fe.number);
        });
        if (target && fe.title && !target.title) {
          target.title = fe.title;
          updated++;
        }
      });
    }
    if (updated > 0) {
      if (window.CV_APP && window.CV_APP.saveVault) window.CV_APP.saveVault();
      if (window.CV_EPISODES && window.CV_EPISODES.openEpisodesModal) window.CV_EPISODES.openEpisodesModal(movie.id);
      if (window.CV_AUTH && window.CV_AUTH.scheduleCloudSave) window.CV_AUTH.scheduleCloudSave();
      toast("✓ Loaded " + updated + " episode titles!");
    } else {
      toast("Episode titles already up to date");
    }
  }

  /* =========================================================
     8. BIND ALL EVENTS & INIT
  ========================================================= */
  function bindEvents() {
    const prevModal = $("cvPreviewModal");
    if (prevModal) {
      prevModal.addEventListener("click", function (e) {
        if (e.target === prevModal) closePreview();
      });
    }
    const prevClose = $("cvPrevClose");
    if (prevClose) prevClose.addEventListener("click", closePreview);

    const prevAdd = $("cvPrevAddBtn");
    if (prevAdd) {
      prevAdd.addEventListener("click", function () {
        if (!activePreview) return;
        const existing = vaultHasItem(activePreview);
        if (existing) {
          closePreview();
          if (window.CV_APP && window.CV_APP.openModal) window.CV_APP.openModal(existing.id);
        } else {
          quickAddItem(activePreview);
        }
      });
    }

    const prevTrailer = $("cvPrevTrailerBtn");
    if (prevTrailer) {
      prevTrailer.addEventListener("click", function () {
        const tUrl = (previewDetails && previewDetails.trailerUrl) || (activePreview && activePreview.trailerUrl) || "";
        if (!tUrl) return;
        if (window.CV_VISUALS && window.CV_VISUALS.openTrailerModal) {
          window.CV_VISUALS.openTrailerModal({ title: activePreview.title, trailerUrl: tUrl });
        } else {
          const safe = safeHttp(tUrl);
          if (safe) window.open(safe, "_blank", "noopener,noreferrer");
        }
      });
    }

    const prevShare = $("cvPrevShareBtn");
    if (prevShare) {
      prevShare.addEventListener("click", function () {
        if (!activePreview) return;
        shareMovieCard(Object.assign({}, activePreview, previewDetails || {}));
      });
    }

    const movieCardShareBtn = $("btnShareMovieCard");
    if (movieCardShareBtn) {
      movieCardShareBtn.addEventListener("click", function () {
        const m = state.vault.find(function (v) { return v.id === state.modalId; });
        if (m) shareMovieCard(m);
      });
    }

    const shareBtn = $("shareBtn");
    if (shareBtn) {
      shareBtn.addEventListener("click", function () {
        setTimeout(openVaultCardPreview, 120);
      });
    }
    const vaultCardBtn = $("shareVaultCardBtn");
    if (vaultCardBtn) vaultCardBtn.addEventListener("click", downloadVaultCard);

    const guideOpen = $("guideBtn");
    const guideClose = $("cvGuideClose");
    const guideOk = $("cvGuideGotIt");
    const guideModal = $("cvGuideModal");
    if (guideOpen) guideOpen.addEventListener("click", openGuide);
    if (guideClose) guideClose.addEventListener("click", closeGuide);
    if (guideOk) guideOk.addEventListener("click", closeGuide);
    if (guideModal) {
      guideModal.addEventListener("click", function (e) { if (e.target === guideModal) closeGuide(); });
    }

    const fetchEpBtn = $("fetchEpisodeTitlesBtn");
    if (fetchEpBtn) fetchEpBtn.addEventListener("click", fetchEpisodeTitlesForCurrent);

    document.addEventListener("keydown", function (e) {
      if (e.key === "Escape") {
        if (prevModal && prevModal.classList.contains("on")) closePreview();
        if (guideModal && guideModal.classList.contains("on")) closeGuide();
      }
    });

    // Auto-refresh discovery feeds when returning to tab (matches Android onResume 5-min TTL)
    document.addEventListener("visibilitychange", function () {
      if (!document.hidden && Date.now() - disc.lastLoadedAt >= 5 * 60 * 1000) {
        loadDiscoverFeeds(false);
      }
    });

    // Keep discovery "+ / ✓" badges synced after vault changes
    window.addEventListener("authStateChanged", function () {
      updatePendingBadge();
      renderCarousel();
      renderDiscoverShelves();
    });

    // Clean 2-tab Home | My Watchlist navigation
    document.querySelectorAll("#cvMainNav [data-view]").forEach(function (tab) {
      tab.addEventListener("click", function () {
        setView(tab.dataset.view);
      });
    });
  }

  /* =========================================================
     9. TWO-TAB VIEW SWITCHER (Home | My Watchlist) & PENDING BADGE
  ========================================================= */
  let currentView = "home";

  function updatePendingBadge() {
    const badge = $("cvPendingBadge");
    if (!badge) return;
    const pending = (state.vault || []).filter(function (m) {
      return m.status === "want" || m.status === "watching";
    }).length;
    badge.textContent = String(pending);
  }

  function setView(view) {
    const next = view === "watchlist" ? "watchlist" : "home";
    currentView = next;
    const homeEl = $("cvViewHome");
    const watchEl = $("cvViewWatchlist");
    if (homeEl) homeEl.style.display = next === "home" ? "" : "none";
    if (watchEl) watchEl.style.display = next === "watchlist" ? "" : "none";
    document.querySelectorAll("#cvMainNav [data-view]").forEach(function (tab) {
      tab.classList.toggle("active", tab.dataset.view === next);
    });
    updatePendingBadge();
    if (next === "watchlist" && window.CV_APP && window.CV_APP.renderMovies) {
      window.CV_APP.renderMovies();
    }
    window.scrollTo({ top: 0, behavior: "smooth" });
  }

  /* =========================================================
     10. DEEP-LINK HANDLER (?movie=<tmdbId>&type=<movie|tv> or ?q=<title>)
  ========================================================= */
  async function handleDeepLink() {
    const params = new URLSearchParams(window.location.search);
    const viewParam = params.get("view");
    if (viewParam === "watchlist") {
      setView("watchlist");
    }

    const movieId = params.get("movie") || params.get("id");
    const typeParam = (params.get("type") || "movie").toLowerCase();
    const isTV = typeParam === "tv" || typeParam === "series";
    const queryParam = params.get("q");

    if (!movieId && !queryParam) return;

    // 1. Direct match inside user's local vault
    if (movieId) {
      const existing = (state.vault || []).find(function (v) {
        return v.tmdbId && String(v.tmdbId) === String(movieId) &&
               ((v.type === "series" || v.type === "tv") === isTV);
      });
      if (existing && window.CV_APP && window.CV_APP.openModal) {
        setTimeout(function () { window.CV_APP.openModal(existing.id); }, 250);
        return;
      }

      // 2. Fetch live from TMDB proxy & open Preview Modal
      if (API.fetchTMDBDetails) {
        toast("🎬 Loading shared title...");
        try {
          const baseUrl = CFG.TMDB_API_URL + "/" + (isTV ? "tv" : "movie") + "/" + encodeURIComponent(movieId);
          const fetcher = API.fetchWithTimeout || fetch;
          const res = await fetcher(baseUrl, {}, 15000);
          if (res && res.ok) {
            const d = await res.json();
            const item = {
              source: "tmdb",
              sourceId: "tmdb-" + d.id,
              tmdbId: d.id,
              type: isTV ? "series" : "movie",
              title: isTV ? (d.name || d.original_name || "Untitled") : (d.title || d.original_title || "Untitled"),
              year: ((isTV ? d.first_air_date : d.release_date) || "").slice(0, 4) || "—",
              releaseDate: (isTV ? d.first_air_date : d.release_date) || "",
              poster: API.posterUrl ? API.posterUrl(d.poster_path, "w500") : "",
              backdrop: API.posterUrl ? API.posterUrl(d.backdrop_path, "w1280") : "",
              overview: d.overview || "",
              rating: d.vote_average || 0
            };
            openPreview(item);
            return;
          }
        } catch (err) {
          console.warn("Deep-link TMDB lookup failed:", err);
        }
      }
    }

    // 3. Fallback search by title (?q=...)
    if (queryParam && API.searchMovies) {
      toast("🔍 Finding \"" + queryParam + "\"...");
      try {
        const results = await API.searchMovies(queryParam);
        if (Array.isArray(results) && results.length > 0) {
          openPreview(results[0]);
        }
      } catch (err) {
        console.warn("Deep-link query lookup failed:", err);
      }
    }
  }

  function init() {
    initAuthPolish();
    bindEvents();
    updatePendingBadge();
    loadDiscoverFeeds(false);
    handleDeepLink();

    // Show onboarding guide once on first visit (skip if opened from a shared movie link)
    try {
      const hasDeepLink = window.location.search.indexOf("movie=") !== -1 || window.location.search.indexOf("q=") !== -1;
      if (!hasDeepLink && !localStorage.getItem(GUIDE_SEEN_KEY)) {
        setTimeout(openGuide, 950);
      }
    } catch (e) {}
  }

  window.CV_WEB = {
    openPreview: openPreview,
    closePreview: closePreview,
    shareMovieCard: shareMovieCard,
    loadDiscoverFeeds: loadDiscoverFeeds,
    renderDiscoverShelves: function () { updatePendingBadge(); renderDiscoverShelves(); },
    renderCarousel: renderCarousel,
    setView: setView,
    updatePendingBadge: updatePendingBadge,
    openGuide: openGuide
  };

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", init);
  } else {
    init();
  }
})();
