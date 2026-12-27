/* =========================================================
   CINEVAULT — ADS & RECOMMENDATIONS MODULE
   FilmyFly — Highly Recommended + Disclaimer
   (2nd website slot ready — just add to PARTNERS array)
========================================================= */

(function () {
  "use strict";

  const CFG = window.CV_CONFIG;
  const state = window.CV;

  if (!CFG || !state) {
    console.error("❌ config.js not loaded before ads.js");
    return;
  }

  const $ = function (id) { return document.getElementById(id); };

  function esc(s) {
    return String(s == null ? "" : s).replace(/[&<>"']/g, function (c) {
      return { "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c];
    });
  }

  function safeHttpUrl(url) {
    if (!url) return "";
    try {
      const parsed = new URL(String(url).trim());
      return (parsed.protocol === "https:" || parsed.protocol === "http:") ? parsed.href : "";
    } catch (e) {
      return "";
    }
  }

  /* =========================================================
     📌 PARTNERS ARRAY
     Add official/legitimate partner sites via this array or
     window.CV_ADS.addPartner({ name, url, description, emoji })
  ========================================================== */
  const PARTNERS = [];

  /* =========================================================
     BUILD GOOGLE SEARCH LINK
     Creates: google.com/search?q=MOVIE TITLE YEAR site:hint
  ========================================================== */
  function buildSearchUrl(partner, movie) {
    const title = (movie && movie.title) ? movie.title : "";
    const year = (movie && movie.year && movie.year !== "—") ? movie.year : "";

    let query = title;
    if (year) query += " " + year;
    if (partner.siteHint) query += " site:" + partner.siteHint;

    return "https://www.google.com/search?q=" + encodeURIComponent(query);
  }

  function getPartnerUrl(partner, movie) {
    if (partner.useSearch && movie) {
      return buildSearchUrl(partner, movie);
    }
    return safeHttpUrl(partner.url);
  }

  /* =========================================================
     1. MODAL SECTION — INJECT INTO MOVIE MODAL
  ========================================================== */
  function injectModalSection(movie) {
    if (!movie) return;

    const old = $("recSection");
    if (old) old.remove();

    if (PARTNERS.length === 0) return;

    const modal = $("movieModal");
    if (!modal) return;

    // Find where to inject — before #watchSection
    const watchSection = $("watchSection");
    if (!watchSection || !watchSection.parentNode) return;

    // Build new section
    const section = document.createElement("div");
    section.className = "rec-section";
    section.id = "recSection";

    let html = '';
    html += '<div class="rec-header">';
    html +=   '<span class="rec-header-icon">⭐</span>';
    html +=   '<h3>Recommended Links</h3>';
    html += '</div>';

    html += '<div class="rec-cards">';

    PARTNERS.forEach(function (p) {
      const url = getPartnerUrl(p, movie);
      if (!url) return;
      html += '<a class="rec-card" href="' + esc(url) + '" target="_blank" rel="noopener noreferrer nofollow">';
      html +=   '<div class="rec-card-icon">' + esc(p.emoji) + '</div>';
      html +=   '<div class="rec-card-info">';
      html +=     '<strong>' + esc(p.name) + '</strong>';
      html +=     '<small>' + esc(p.description) + '</small>';
      html +=   '</div>';
      html +=   '<div class="rec-card-arrow">→</div>';
      html += '</a>';
    });

    html += '</div>';

    // Disclaimer
    html += '<div class="rec-disclaimer">';
    html +=   '<div class="rec-disclaimer-title">⚠️ Disclaimer</div>';
    html +=   '<p>CineVault is a personal tracker only. We do NOT host, upload, or distribute any content. Please support official platforms like Netflix, Prime Video, and JioCinema.</p>';
    html += '</div>';

    section.innerHTML = html;

    // Insert before watch section
    watchSection.parentNode.insertBefore(section, watchSection);
  }

  /* =========================================================
     2. HOMEPAGE BANNER — INJECT ON PAGE LOAD
  ========================================================== */
  function injectHomepageBanner() {
    const old = $("partnersBanner");
    if (old) old.remove();

    if (PARTNERS.length === 0) return;

    const searchArea = $("searchArea");
    if (!searchArea || !searchArea.parentNode) return;

    // Build banner
    const banner = document.createElement("section");
    banner.className = "partners-banner";
    banner.id = "partnersBanner";

    let html = '';
    html += '<div class="partners-header">';
    html +=   '<span class="partners-header-icon">📢</span>';
    html +=   '<h3>Recommended Partners</h3>';
    html +=   '<small>Official links</small>';
    html += '</div>';

    html += '<div class="partners-list">';

    PARTNERS.forEach(function (p) {
      const url = safeHttpUrl(p.url);
      if (!url) return;
      html += '<a class="partner-item" href="' + esc(url) + '" target="_blank" rel="noopener noreferrer nofollow">';
      html +=   '<div class="partner-item-icon">' + esc(p.emoji) + '</div>';
      html +=   '<div class="partner-item-info">';
      html +=     '<strong>' + esc(p.name) + '</strong>';
      html +=     '<small>' + esc(p.description) + '</small>';
      html +=   '</div>';
      html +=   '<div class="partner-item-cta">Visit →</div>';
      html += '</a>';
    });

    html += '</div>';

    // Disclaimer below
    html += '<div class="partners-disclaimer">';
    html +=   '<p><strong>⚠️ Note:</strong> CineVault is a personal tracker only. We do not host any content. External links are for reference. Please support official platforms.</p>';
    html += '</div>';

    banner.innerHTML = html;

    // Insert after search area (before stats)
    const statsSection = $("stats");
    if (statsSection && statsSection.parentNode) {
      statsSection.parentNode.insertBefore(banner, statsSection);
    } else {
      searchArea.parentNode.insertBefore(banner, searchArea.nextSibling);
    }
  }

  /* =========================================================
     HOOK INTO MOVIE MODAL
     Watch for modal open, then inject section
  ========================================================== */
  function hookIntoModal() {
    const modal = $("movieModal");
    if (!modal) return;

    const observer = new MutationObserver(function (mutations) {
      mutations.forEach(function (m) {
        if (m.attributeName === "class" && modal.classList.contains("on")) {
          const movieId = state.modalId;
          if (movieId) {
            const movie = state.vault.find(function (v) { return v.id === movieId; });
            if (movie) {
              setTimeout(function () {
                injectModalSection(movie);
              }, 100);
            }
          }
        }
      });
    });

    observer.observe(modal, { attributes: true, attributeFilter: ["class"] });
  }

  /* =========================================================
     INJECT DEFAULT DISCLAIMER
     Safe fallback: place disclaimer in footer
  ========================================================== */
  function injectFooterDisclaimer() {
    const footer = document.querySelector(".footer");
    if (!footer) return;

    if ($("globalDisclaimer")) return;

    const div = document.createElement("div");
    div.className = "partners-disclaimer";
    div.id = "globalDisclaimer";
    div.style.marginTop = "20px";
    div.innerHTML =
      '<p><strong>⚠️ Legal Notice:</strong> CineVault is a personal movie tracker. ' +
      'We do not host, upload, or distribute any content. All external links are ' +
      'for reference only. Please support official platforms like Netflix, Prime Video, and JioCinema.</p>';

    footer.parentNode.insertBefore(div, footer);
  }

  /* =========================================================
     PUBLIC API — for adding legitimate partners dynamically
  ========================================================== */
  function addPartner(partner) {
    if (!partner || !partner.name || !partner.url) {
      console.error("❌ Invalid partner. Required: { name, url }");
      return;
    }

    const validatedUrl = safeHttpUrl(partner.url);
    if (!validatedUrl) {
      console.error("❌ Invalid partner URL (must be http:// or https://):", partner.url);
      return;
    }

    let hostname = "";
    try {
      hostname = new URL(validatedUrl).hostname.replace(/^www\./, "");
    } catch (e) {
      console.error("❌ Could not parse partner URL:", partner.url);
      return;
    }

    PARTNERS.push({
      id: partner.id || "partner-" + Date.now(),
      name: String(partner.name),
      emoji: String(partner.emoji || "🎬"),
      description: String(partner.description || "Recommended site"),
      url: validatedUrl,
      useSearch: partner.useSearch !== false,
      siteHint: String(partner.siteHint || hostname)
    });

    injectHomepageBanner();

    if (state.modalId) {
      const movie = state.vault.find(function (v) { return v.id === state.modalId; });
      if (movie) injectModalSection(movie);
    }

    console.log("✅ Partner added:", partner.name);
  }

  /* =========================================================
     INIT
  ========================================================== */
  function init() {
    injectHomepageBanner();
    hookIntoModal();
    setTimeout(injectFooterDisclaimer, 500);

    console.log("🎬 CineVault Ads module loaded");
    console.log("   ⭐ Partners:", PARTNERS.length);
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", init);
  } else {
    init();
  }

  /* =========================================================
     EXPORTS
  ========================================================== */
  window.CV_ADS = {
    addPartner: addPartner,
    getPartners: function () { return PARTNERS.slice(); },
    injectModalSection: injectModalSection,
    injectHomepageBanner: injectHomepageBanner
  };

})();