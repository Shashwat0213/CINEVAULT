# 🎬 CineVault

**CineVault** is a modern, cinematic Progressive Web App (PWA) designed for movie buffs and TV series enthusiasts. Track your watchlist, rate movies, write detailed reviews, and never lose track of your favorite episodes — all in one beautifully crafted, app-like experience.

![CineVault Banner](https://via.placeholder.com/1200x400/08060f/ffb800?text=CineVault+%E2%80%94+Your+Cinematic+Journey)

## ✨ Features

### 🎞️ Episode & Movie Tracking
- **TMDB Integration:** Search and fetch accurate data for both Movies and TV Series.
- **Smart Detection:** Automatically detects if the searched item is a movie or a series.
- **Status Tracking:** Mark items as *Want to Watch*, *Watching*, *Watched*, or *Dropped*.
- **Episode Tracker:** Keep track of individual episodes, rate them, and watch the series progress bar fill up.
- **Favorites & Notes:** Mark your top picks and save personal notes.
- **Confetti Celebrations:** Get a confetti blast when you finish a complete series!

### 💬 Reviews & Ratings
- **Multiple Reviews:** Write and manage multiple reviews for a single title.
- **Spoiler Toggle:** Hide or reveal spoilers with a single click.
- **5-Star Rating System:** Rate movies and individual episodes.
- **Beautiful Review Cards:** Elegantly designed cards to showcase your thoughts.

### 🎨 Visuals & Discovery
- **Cinematic UI:** Dark mode by default with smooth animations and genre-based gradient borders.
- **Backdrops & Trailers:** Auto-embedded YouTube trailers and high-res backdrop images in the modal.
- **Genre Explorer:** Discover new content by browsing specific genres.
- **Poster Wall View:** Switch to an alternative grid view for browsing.
- **Trending & Top Rated:** Stay updated with what's hot right now.

### ⚙️ Advanced & Pro Features
- **Data Portability:** Export and import full JSON backups (vault, collections, goals, achievements, watch history).
- **Watch Goals:** Set movie count and hour targets.
- **PWA Ready:** Install CineVault on your Android, iOS, or Desktop directly from the browser.
- **Offline Mode:** Thanks to the Service Worker, view your cached app shell and local watchlist even without internet.
- **Release Calendar:** Browse upcoming TMDB movie releases via the backend proxy.
- **Multi-Language:** Hindi and English translation support (via `CV_PRO.setLanguage`).

## 🛠️ Tech Stack

- **Frontend:** HTML5, CSS3 (Modular CSS), Vanilla JavaScript (ES6+)
- **Backend Proxy:** Node.js + Express (`backend/server.js`) proxying TMDB API requests
- **Auth & Cloud Sync:** Firebase Auth & Firestore
- **API:** [The Movie Database (TMDB) API](https://www.themoviedb.org/documentation/api) (with iTunes Search fallback)
- **PWA:** `manifest.json`, `service-worker.js` (Caching strategies, Offline support)
- **Design:** Custom CSS with Google Fonts (`Bebas Neue`, `Poppins`)

## 📁 Project Structure

```text
cinevault/
├── index.html              # Main entry point
├── manifest.json           # PWA configuration
├── service-worker.js       # Offline caching and fetch strategies
├── IMG-20261102-WA8582.jpg # App icon image
├── backend/
│   ├── package.json        # Backend dependencies
│   └── server.js           # Hardened TMDB API proxy server
├── styles/                 # Modular CSS files
│   ├── main.css
│   ├── themes.css
│   ├── animations.css
│   ├── watch.css
│   ├── episodes.css
│   ├── reviews.css
│   ├── visuals.css
│   ├── discovery.css
│   ├── advanced.css
│   ├── pro.css
│   ├── custom.css
│   ├── ads.css
│   └── silent-button.css
└── scripts/                # Modular JavaScript files
    ├── config.js           # Config, storage keys, achievements, global state
    ├── api.js              # TMDB proxy & iTunes API calls
    ├── auth.js             # Firebase authentication & Firestore sync
    ├── watch.js            # Watch providers & streaming links
    ├── app.js              # Main app initialization & UI wiring
    ├── episodes.js         # Episode tracking logic
    ├── reviews.js          # Review system
    ├── visuals.js          # Top rated, backdrops, trailers, wall view
    ├── sounds.js           # UI sound effects
    ├── discovery.js        # Genre explorer, trending, recommendations
    ├── advanced.js         # Continue watching, goals, release calendar, backup
    ├── pro.js              # i18n, yearly wrap-up, PWA install, offline banner
    ├── custom.js           # Extra themes, cursor, particles, smart collections
    ├── ads.js              # Optional partner slot & legal notice
    ├── features.js         # Ratings, collections, stats, achievements, calendar, share, filters
    └── silent-button.js    # Animated signup gateway button & auth modal UI
```

## 📱 Native Android App (`android/`)

CineVault now includes a full native **Android (Kotlin + Jetpack Compose)** app inside `android/`, sharing the exact same backend proxy, Firebase account, and JSON backup schema as the web app (no `google-services.json` required).

### Highlights
- **Custom Branding:** Generated CineVault logo + adaptive launcher icons (`mdpi` → `xxxhdpi`).
- **5-Tab Cinema UI:** Discover, Search, Vault (`GRID` / `LIST` / `WALL`), Lists (Custom + Smart Playlists), and Profile.
- **Full Feature Parity:** TMDB live search via Render proxy (with `/health` pre-warm, 10-min cache, and iTunes fallback), multi-season episode tracker with episode ratings, India watch providers + official platform search links, spoiler-safe reviews CRUD, auto-saving notes, 5-second Undo delete, 6 accent themes + Dark/Light mode, `EN`/`हिंदी` toggle, sound feedback, Watch Goals, 15 Achievements, Watch Calendar heatmap, Yearly Wrap-Up with native Share, and JSON Export/Import (Merge/Replace).
- **Cloud Sync:** Firebase Auth & Firestore REST API (`users/{uid}/data/vault`) with Forgot Password and account isolation.

### Build Debug APK
```bash
cd android
gradle :app:assembleDebug
```
Output APK: `android/app/build/outputs/apk/debug/app-debug.apk` (minSdk 26 / Android 8.0+, targetSdk 35).

