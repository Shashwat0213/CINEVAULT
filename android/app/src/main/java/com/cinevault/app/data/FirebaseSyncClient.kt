package com.cinevault.app.data

import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.time.Instant
import java.util.concurrent.TimeUnit

data class CloudVaultSnapshot(
    val movies: List<MovieItem>,
    val collections: List<MovieCollection>,
    val goals: List<WatchGoal>,
    val achievements: Map<String, Long>,
    val watchHistory: Map<String, Int>,
    val clientUpdatedAt: Long,
    val serverUpdatedAt: Long = 0L
) {
    val effectiveUpdatedAt: Long
        get() = if (clientUpdatedAt > 0L) clientUpdatedAt else serverUpdatedAt
}

/**
 * Uses Firebase Auth REST API + Cloud Firestore REST API so the native Android app
 * syncs directly with `cinevault-bd449` and shares the exact same `users/{uid}/data/vault`
 * schema (including merge semantics & server `updatedAt` timestamp) as the CineVault web app.
 */
class FirebaseSyncClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val gson = Gson()
    private val apiKey = CineVaultConfig.FIREBASE_API_KEY
    private val projectId = CineVaultConfig.FIREBASE_PROJECT_ID

    private fun vaultDocName(uid: String) =
        "projects/$projectId/databases/(default)/documents/users/$uid/data/vault"

    private fun userDocName(uid: String) =
        "projects/$projectId/databases/(default)/documents/users/$uid"

    suspend fun signIn(email: String, password: String): Result<AuthUser> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JsonObject().apply {
                addProperty("email", email)
                addProperty("password", password)
                addProperty("returnSecureToken", true)
            }
            val url = "https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=$apiKey"
            val req = Request.Builder().url(url).post(payload.toString().toRequestBody(jsonType)).build()
            client.newCall(req).execute().use { res ->
                val text = res.body?.string().orEmpty()
                val obj = JsonParser.parseString(text).asJsonObject
                if (!res.isSuccessful) error(friendlyAuthError(extractError(obj)))
                AuthUser(
                    uid = obj.get("localId").asString,
                    email = obj.get("email")?.asString ?: email,
                    displayName = obj.get("displayName")?.asString?.ifBlank { email.substringBefore("@") }
                        ?: email.substringBefore("@"),
                    photoUrl = obj.get("photoUrl")?.asString.orEmpty(),
                    idToken = obj.get("idToken").asString,
                    refreshToken = obj.get("refreshToken").asString,
                    expiresAt = System.currentTimeMillis() + (obj.get("expiresIn")?.asLong ?: 3600L) * 1000L
                )
            }
        }
    }

    suspend fun signUp(name: String, email: String, password: String): Result<AuthUser> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JsonObject().apply {
                addProperty("email", email)
                addProperty("password", password)
                addProperty("returnSecureToken", true)
            }
            val url = "https://identitytoolkit.googleapis.com/v1/accounts:signUp?key=$apiKey"
            val req = Request.Builder().url(url).post(payload.toString().toRequestBody(jsonType)).build()
            val user = client.newCall(req).execute().use { res ->
                val text = res.body?.string().orEmpty()
                val obj = JsonParser.parseString(text).asJsonObject
                if (!res.isSuccessful) error(friendlyAuthError(extractError(obj)))
                AuthUser(
                    uid = obj.get("localId").asString,
                    email = obj.get("email")?.asString ?: email,
                    displayName = name.ifBlank { email.substringBefore("@") },
                    idToken = obj.get("idToken").asString,
                    refreshToken = obj.get("refreshToken").asString,
                    expiresAt = System.currentTimeMillis() + (obj.get("expiresIn")?.asLong ?: 3600L) * 1000L
                )
            }

            if (name.isNotBlank()) {
                runCatching {
                    val upd = JsonObject().apply {
                        addProperty("idToken", user.idToken)
                        addProperty("displayName", name)
                        addProperty("returnSecureToken", false)
                    }
                    val uReq = Request.Builder()
                        .url("https://identitytoolkit.googleapis.com/v1/accounts:update?key=$apiKey")
                        .post(upd.toString().toRequestBody(jsonType))
                        .build()
                    client.newCall(uReq).execute().close()
                }
            }
            upsertUserProfile(user)
            user
        }
    }

    suspend fun signInWithGoogle(idToken: String?, accessToken: String?): Result<AuthUser> = withContext(Dispatchers.IO) {
        runCatching {
            val postParts = mutableListOf<String>()
            if (!idToken.isNullOrBlank()) {
                postParts.add("id_token=${URLEncoder.encode(idToken, "UTF-8")}")
            }
            if (!accessToken.isNullOrBlank()) {
                postParts.add("access_token=${URLEncoder.encode(accessToken, "UTF-8")}")
            }
            if (postParts.isEmpty()) error("Missing Google credential token.")
            postParts.add("providerId=google.com")

            val payload = JsonObject().apply {
                addProperty("postBody", postParts.joinToString("&"))
                addProperty("requestUri", CineVaultConfig.GOOGLE_AUTH_BRIDGE_URL)
                addProperty("returnIdpCredential", true)
                addProperty("returnSecureToken", true)
            }
            val url = "https://identitytoolkit.googleapis.com/v1/accounts:signInWithIdp?key=$apiKey"
            val req = Request.Builder().url(url).post(payload.toString().toRequestBody(jsonType)).build()
            val user = client.newCall(req).execute().use { res ->
                val text = res.body?.string().orEmpty()
                val obj = JsonParser.parseString(text).asJsonObject
                if (!res.isSuccessful) error(friendlyAuthError(extractError(obj)))
                val email = obj.get("email")?.asString.orEmpty()
                AuthUser(
                    uid = obj.get("localId").asString,
                    email = email,
                    displayName = obj.get("displayName")?.asString?.ifBlank {
                        obj.get("fullName")?.asString ?: email.substringBefore("@")
                    } ?: email.substringBefore("@"),
                    photoUrl = obj.get("photoUrl")?.asString.orEmpty(),
                    idToken = obj.get("idToken").asString,
                    refreshToken = obj.get("refreshToken").asString,
                    expiresAt = System.currentTimeMillis() + (obj.get("expiresIn")?.asLong ?: 3600L) * 1000L
                )
            }
            upsertUserProfile(user)
            user
        }
    }

    /**
     * Uses Firestore :commit with updateMask + REQUEST_TIME serverTimestamp so
     * Android writes match the web app's `setDoc(..., { merge: true, updatedAt: serverTimestamp() })`.
     */
    private fun commitMerge(
        idToken: String,
        docName: String,
        fieldsPlain: JsonObject,
        fieldPaths: List<String>,
        serverTimestampField: String = "updatedAt"
    ) {
        val updateObj = JsonObject().apply {
            addProperty("name", docName)
            add("fields", jsonObjectToFields(fieldsPlain))
        }
        val maskPaths = JsonArray().apply { fieldPaths.forEach { add(it) } }
        val transform = JsonObject().apply {
            addProperty("fieldPath", serverTimestampField)
            addProperty("setToServerValue", "REQUEST_TIME")
        }
        val writeObj = JsonObject().apply {
            add("update", updateObj)
            add("updateMask", JsonObject().apply { add("fieldPaths", maskPaths) })
            add("updateTransforms", JsonArray().apply { add(transform) })
        }
        val commitBody = JsonObject().apply {
            add("writes", JsonArray().apply { add(writeObj) })
        }
        val url = "https://firestore.googleapis.com/v1/projects/$projectId/databases/(default)/documents:commit"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $idToken")
            .post(commitBody.toString().toRequestBody(jsonType))
            .build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) {
                val errBody = res.body?.string().orEmpty()
                if (res.code == 403) {
                    error("Firestore permission denied (403). Deploy firestore.rules for your account.")
                }
                error("Cloud save failed (${res.code}): ${errBody.take(160)}")
            }
        }
    }

    private fun upsertUserProfile(user: AuthUser) {
        runCatching {
            val plain = JsonObject().apply {
                addProperty("uid", user.uid)
                addProperty("email", user.email)
                addProperty("displayName", user.displayName)
                addProperty("photoURL", user.photoUrl)
                addProperty("role", "user")
            }
            commitMerge(
                idToken = user.idToken,
                docName = userDocName(user.uid),
                fieldsPlain = plain,
                fieldPaths = listOf("uid", "email", "displayName", "photoURL", "role"),
                serverTimestampField = "updatedAt"
            )
        }
    }

    suspend fun sendPasswordReset(email: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JsonObject().apply {
                addProperty("requestType", "PASSWORD_RESET")
                addProperty("email", email)
            }
            val url = "https://identitytoolkit.googleapis.com/v1/accounts:sendOobCode?key=$apiKey"
            val req = Request.Builder().url(url).post(payload.toString().toRequestBody(jsonType)).build()
            client.newCall(req).execute().use { res ->
                val text = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    val obj = runCatching { JsonParser.parseString(text).asJsonObject }.getOrNull()
                    error(friendlyAuthError(if (obj != null) extractError(obj) else "Could not send reset email"))
                }
            }
        }
    }

    suspend fun refreshTokenIfNeeded(user: AuthUser): Result<AuthUser> = withContext(Dispatchers.IO) {
        if (System.currentTimeMillis() < user.expiresAt - 60_000L) return@withContext Result.success(user)
        runCatching {
            val encoded = URLEncoder.encode(user.refreshToken, "UTF-8")
            val body = "grant_type=refresh_token&refresh_token=$encoded"
            val req = Request.Builder()
                .url("https://securetoken.googleapis.com/v1/token?key=$apiKey")
                .post(body.toRequestBody("application/x-www-form-urlencoded".toMediaType()))
                .build()
            client.newCall(req).execute().use { res ->
                val text = res.body?.string().orEmpty()
                val obj = JsonParser.parseString(text).asJsonObject
                if (!res.isSuccessful) error("Session expired. Please login again.")
                user.copy(
                    idToken = obj.get("id_token").asString,
                    refreshToken = obj.get("refresh_token").asString,
                    expiresAt = System.currentTimeMillis() + (obj.get("expires_in")?.asLong ?: 3600L) * 1000L
                )
            }
        }
    }

    suspend fun loadCloudVault(user: AuthUser): Result<CloudVaultSnapshot?> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://firestore.googleapis.com/v1/projects/$projectId/databases/(default)/documents/users/${user.uid}/data/vault"
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer ${user.idToken}")
                .get()
                .build()
            client.newCall(req).execute().use { res ->
                if (res.code == 404) return@withContext Result.success(null)
                val text = res.body?.string().orEmpty()
                if (res.code == 403) error("Firestore permission denied (403). Deploy firestore.rules.")
                if (!res.isSuccessful) error("Cloud load failed (${res.code})")
                val root = JsonParser.parseString(text).asJsonObject
                val fields = root.getAsJsonObject("fields") ?: return@withContext Result.success(null)
                val plain = fieldsToJsonObject(fields)

                @Suppress("USELESS_ELVIS")
                val movies = plain.get("movies")?.takeIf { it.isJsonArray }?.let {
                    gson.fromJson(it, Array<MovieItem>::class.java)?.toList()
                }.orEmpty().map { m ->
                    // Ensure non-null lists even if older web doc omitted optional fields
                    m.copy(
                        cast = m.cast ?: emptyList(),
                        seasons = m.seasons ?: emptyList(),
                        episodes = m.episodes ?: emptyList(),
                        reviews = m.reviews ?: emptyList()
                    )
                }
                val collections = plain.get("collections")?.takeIf { it.isJsonArray }?.let {
                    gson.fromJson(it, Array<MovieCollection>::class.java)?.toList()
                }.orEmpty()
                val goals = plain.get("goals")?.takeIf { it.isJsonArray }?.let {
                    gson.fromJson(it, Array<WatchGoal>::class.java)?.toList()
                }.orEmpty()
                val achievements = mutableMapOf<String, Long>()
                plain.getAsJsonObject("achievements")?.entrySet()?.forEach { (k, v) ->
                    runCatching { achievements[k] = v.asLong }
                }
                val history = mutableMapOf<String, Int>()
                plain.getAsJsonObject("watchHistory")?.entrySet()?.forEach { (k, v) ->
                    runCatching { history[k] = v.asInt }
                }
                val clientUpdatedAt = plain.get("clientUpdatedAt")?.takeIf { it.isJsonPrimitive }
                    ?.let { runCatching { it.asLong }.getOrDefault(0L) } ?: 0L
                val serverUpdatedAt = plain.get("updatedAt")?.takeIf { it.isJsonPrimitive }
                    ?.let { runCatching { it.asLong }.getOrDefault(0L) } ?: 0L

                CloudVaultSnapshot(
                    movies = movies,
                    collections = collections,
                    goals = goals,
                    achievements = achievements,
                    watchHistory = history,
                    clientUpdatedAt = clientUpdatedAt,
                    serverUpdatedAt = serverUpdatedAt
                )
            }
        }
    }

    suspend fun saveCloudVault(user: AuthUser, snapshot: CloudVaultSnapshot): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val plain = JsonObject().apply {
                add("movies", gson.toJsonTree(snapshot.movies))
                add("collections", gson.toJsonTree(snapshot.collections))
                add("goals", gson.toJsonTree(snapshot.goals))
                add("achievements", gson.toJsonTree(snapshot.achievements))
                add("watchHistory", gson.toJsonTree(snapshot.watchHistory))
                addProperty("clientUpdatedAt", snapshot.clientUpdatedAt)
            }
            commitMerge(
                idToken = user.idToken,
                docName = vaultDocName(user.uid),
                fieldsPlain = plain,
                fieldPaths = listOf("movies", "collections", "goals", "achievements", "watchHistory", "clientUpdatedAt"),
                serverTimestampField = "updatedAt"
            )
        }
    }

    private fun extractError(obj: JsonObject): String =
        obj.getAsJsonObject("error")?.get("message")?.asString ?: "Authentication failed"

    private fun friendlyAuthError(code: String): String = when {
        code.contains("INVALID_LOGIN_CREDENTIALS") || code.contains("INVALID_PASSWORD") || code.contains("EMAIL_NOT_FOUND") ->
            "Email or password is incorrect."
        code.contains("EMAIL_EXISTS") -> "Email is already registered. Try Login."
        code.contains("WEAK_PASSWORD") -> "Password must be at least 6 characters."
        code.contains("INVALID_EMAIL") -> "Please enter a valid email address."
        code.contains("TOO_MANY_ATTEMPTS") -> "Too many attempts. Please try again later."
        else -> code
    }

    // Firestore REST Value <-> plain JSON conversion helpers
    private fun toFirestoreValue(el: JsonElement?): JsonObject {
        val out = JsonObject()
        when {
            el == null || el.isJsonNull -> out.add("nullValue", JsonNull.INSTANCE)
            el.isJsonPrimitive -> {
                val p = el.asJsonPrimitive
                when {
                    p.isBoolean -> out.addProperty("booleanValue", p.asBoolean)
                    p.isNumber -> {
                        val raw = p.asString
                        if (raw.contains(".") || raw.contains("e", ignoreCase = true)) {
                            out.addProperty("doubleValue", p.asDouble)
                        } else {
                            out.addProperty("integerValue", p.asLong.toString())
                        }
                    }
                    else -> out.addProperty("stringValue", p.asString)
                }
            }
            el.isJsonArray -> {
                val vals = JsonArray()
                el.asJsonArray.forEach { vals.add(toFirestoreValue(it)) }
                out.add("arrayValue", JsonObject().apply { add("values", vals) })
            }
            el.isJsonObject -> {
                out.add("mapValue", JsonObject().apply { add("fields", jsonObjectToFields(el.asJsonObject)) })
            }
        }
        return out
    }

    private fun jsonObjectToFields(obj: JsonObject): JsonObject {
        val fields = JsonObject()
        obj.entrySet().forEach { (k, v) -> fields.add(k, toFirestoreValue(v)) }
        return fields
    }

    private fun fromFirestoreValue(v: JsonObject): JsonElement = when {
        v.has("stringValue") -> JsonPrimitive(v.get("stringValue").asString)
        v.has("booleanValue") -> JsonPrimitive(v.get("booleanValue").asBoolean)
        v.has("integerValue") -> JsonPrimitive(v.get("integerValue").asString.toLongOrNull() ?: 0L)
        v.has("doubleValue") -> JsonPrimitive(v.get("doubleValue").asDouble)
        v.has("timestampValue") -> {
            val iso = v.get("timestampValue").asString
            val ms = runCatching { Instant.parse(iso).toEpochMilli() }.getOrDefault(0L)
            JsonPrimitive(ms)
        }
        v.has("nullValue") -> JsonNull.INSTANCE
        v.has("arrayValue") -> {
            val arr = JsonArray()
            v.getAsJsonObject("arrayValue")?.getAsJsonArray("values")?.forEach {
                arr.add(fromFirestoreValue(it.asJsonObject))
            }
            arr
        }
        v.has("mapValue") -> {
            val fields = v.getAsJsonObject("mapValue")?.getAsJsonObject("fields")
            if (fields != null) fieldsToJsonObject(fields) else JsonObject()
        }
        else -> JsonNull.INSTANCE
    }

    private fun fieldsToJsonObject(fields: JsonObject): JsonObject {
        val obj = JsonObject()
        fields.entrySet().forEach { (k, v) ->
            if (v.isJsonObject) obj.add(k, fromFirestoreValue(v.asJsonObject))
        }
        return obj
    }
}
