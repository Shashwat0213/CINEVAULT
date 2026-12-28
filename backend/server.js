const express = require('express');
const cors = require('cors');
const axios = require('axios');
require('dotenv').config();

const app = express();

// Restrict CORS via ALLOWED_ORIGINS (comma-separated) when deployed.
// Normalize entries to scheme + host + optional port so pasted URLs with paths
// (e.g. https://user.github.io/CINEVAULT/) still match browser Origin headers.
function normalizeOrigin(value) {
    const trimmed = String(value || '').trim();
    if (!trimmed) return '';
    try {
        return new URL(trimmed).origin;
    } catch (e) {
        return trimmed.replace(/\/+$/, '');
    }
}

const allowedOrigins = process.env.ALLOWED_ORIGINS
    ? process.env.ALLOWED_ORIGINS.split(',').map(normalizeOrigin).filter(Boolean)
    : null;

app.use(cors({
    origin: function (origin, callback) {
        if (!origin || !allowedOrigins) return callback(null, true);
        if (allowedOrigins.includes(normalizeOrigin(origin))) {
            return callback(null, true);
        }
        return callback(null, false);
    }
}));

// Simple in-memory rate limiter (60 requests / minute per IP)
const RATE_LIMIT_WINDOW_MS = 60 * 1000;
const RATE_LIMIT_MAX = 60;
const ipHits = new Map();

app.use('/api/tmdb', (req, res, next) => {
    const ip = req.ip || req.socket.remoteAddress || 'unknown';
    const now = Date.now();
    const record = ipHits.get(ip);

    if (!record || now > record.resetAt) {
        ipHits.set(ip, { count: 1, resetAt: now + RATE_LIMIT_WINDOW_MS });
        return next();
    }

    if (record.count >= RATE_LIMIT_MAX) {
        return res.status(429).json({ error: 'Too many requests' });
    }

    record.count += 1;
    return next();
});

// Bounded in-memory response cache (10 min TTL, max 500 entries)
const CACHE_TTL_MS = 10 * 60 * 1000;
const CACHE_MAX_ENTRIES = 500;
const responseCache = new Map();

function buildCacheKey(endpoint, query) {
    const clean = { ...query };
    delete clean.api_key;
    const sorted = Object.keys(clean).sort().map(k => `${k}=${clean[k]}`).join('&');
    return `${endpoint}?${sorted}`;
}

function setCachedResponse(key, data) {
    if (responseCache.size >= CACHE_MAX_ENTRIES) {
        const oldestKey = responseCache.keys().next().value;
        if (oldestKey !== undefined) responseCache.delete(oldestKey);
    }
    responseCache.set(key, { data, expiresAt: Date.now() + CACHE_TTL_MS });
}

// Periodically prune expired rate-limit and cache entries
setInterval(() => {
    const now = Date.now();
    for (const [ip, record] of ipHits.entries()) {
        if (now > record.resetAt) ipHits.delete(ip);
    }
    for (const [key, entry] of responseCache.entries()) {
        if (now > entry.expiresAt) responseCache.delete(key);
    }
}, RATE_LIMIT_WINDOW_MS).unref();

// Strict allowlist of TMDB endpoints used by CineVault
const ALLOWED_ENDPOINTS = [
    /^search\/multi$/,
    /^(movie|tv)\/\d+$/,
    /^(movie|tv)\/\d+\/(credits|videos|similar|watch\/providers)$/,
    /^discover\/movie$/
];

app.get('/', (req, res) => {
    res.json({
        status: 'ok',
        service: 'CineVault TMDB Proxy',
        health: '/health',
        tmdbConfigured: Boolean(process.env.TMDB_API_KEY)
    });
});

app.get('/health', (req, res) => {
    res.json({
        status: 'ok',
        tmdbConfigured: Boolean(process.env.TMDB_API_KEY)
    });
});

// TMDB Proxy
app.get('/api/tmdb/*', async (req, res) => {
    if (!process.env.TMDB_API_KEY) {
        return res.status(503).json({ error: 'TMDB API key is not configured on server' });
    }

    const endpoint = String(req.params[0] || '').replace(/^\/+|\/+$/g, '');
    if (!endpoint || endpoint.includes('..') || !ALLOWED_ENDPOINTS.some(re => re.test(endpoint))) {
        return res.status(400).json({ error: 'Unsupported TMDB endpoint' });
    }

    const cacheKey = buildCacheKey(endpoint, req.query);
    const cached = responseCache.get(cacheKey);
    if (cached && cached.expiresAt > Date.now()) {
        res.set('X-Cache', 'HIT');
        return res.json(cached.data);
    }

    // Never let clients override the server API key
    const queryParams = { ...req.query };
    delete queryParams.api_key;
    queryParams.api_key = process.env.TMDB_API_KEY;

    try {
        const response = await axios.get(`https://api.themoviedb.org/3/${endpoint}`, {
            params: queryParams,
            timeout: 10000
        });
        setCachedResponse(cacheKey, response.data);
        res.set('X-Cache', 'MISS');
        return res.json(response.data);
    } catch (error) {
        if (error.response) {
            const status = error.response.status;
            if ([400, 401, 403, 404, 429].includes(status)) {
                return res.status(status).json({ error: 'TMDB request failed' });
            }
        }
        return res.status(502).json({ error: 'TMDB fetch failed' });
    }
});

const PORT = process.env.PORT || 3000;
if (!process.env.TMDB_API_KEY) {
    console.warn('⚠️ TMDB_API_KEY is not set. /api/tmdb/* requests will return 503.');
}
app.listen(PORT, () => console.log(`Backend running on port ${PORT}`));