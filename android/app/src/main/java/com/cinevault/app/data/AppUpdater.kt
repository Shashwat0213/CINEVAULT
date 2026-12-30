package com.cinevault.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.cinevault.app.BuildConfig
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

data class AppUpdateInfo(
    val latestVersion: String,
    val currentVersion: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val downloadUrl: String,
    val htmlUrl: String,
    val apkSizeBytes: Long,
    val isUpdateAvailable: Boolean
)

class AppUpdater(private val context: Context) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val releasesApiUrl = "https://api.github.com/repos/Shashwat0213/CINEVAULT/releases/latest"

    suspend fun checkForUpdates(): Result<AppUpdateInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(releasesApiUrl)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "CineVault-Android/${BuildConfig.VERSION_NAME}")
                .build()

            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) error("Could not check updates (HTTP ${res.code})")
                val root = JsonParser.parseString(body).asJsonObject
                val tag = root.get("tag_name")?.asString.orEmpty().trim()
                val title = root.get("name")?.asString?.ifBlank { "CineVault $tag" } ?: "CineVault $tag"
                val notes = root.get("body")?.asString.orEmpty().trim()
                val htmlUrl = root.get("html_url")?.asString
                    ?: "https://github.com/Shashwat0213/CINEVAULT/releases/latest"

                var apkUrl = ""
                var apkSize = 0L
                val assets = root.getAsJsonArray("assets")
                if (assets != null) {
                    for (el in assets) {
                        val asset = el.asJsonObject
                        val name = asset.get("name")?.asString.orEmpty()
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.get("browser_download_url")?.asString.orEmpty()
                            apkSize = asset.get("size")?.asLong ?: 0L
                            break
                        }
                    }
                }

                val current = BuildConfig.VERSION_NAME
                val newer = compareVersions(tag, current) > 0
                AppUpdateInfo(
                    latestVersion = tag.removePrefix("v").removePrefix("V").ifBlank { current },
                    currentVersion = current,
                    releaseTitle = title,
                    releaseNotes = notes,
                    downloadUrl = apkUrl,
                    htmlUrl = htmlUrl,
                    apkSizeBytes = apkSize,
                    isUpdateAvailable = newer
                )
            }
        }
    }

    suspend fun downloadApk(
        downloadUrl: String,
        versionLabel: String,
        expectedBytes: Long = 0L,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            updatesDir.listFiles()?.forEach { runCatching { it.delete() } }
            val safeVer = versionLabel.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val outFile = File(updatesDir, "CineVault-$safeVer.apk")

            val req = Request.Builder()
                .url(downloadUrl)
                .header("User-Agent", "CineVault-Android/${BuildConfig.VERSION_NAME}")
                .build()

            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) error("Download failed (HTTP ${res.code})")
                val body = res.body ?: error("Empty download response")
                val total = if (body.contentLength() > 0L) body.contentLength() else expectedBytes
                var downloaded = 0L
                body.byteStream().use { input ->
                    outFile.outputStream().use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (total > 0L) {
                                onProgress((downloaded.toFloat() / total).coerceIn(0f, 0.99f))
                            }
                        }
                        output.flush()
                    }
                }
            }
            if (outFile.length() < 500_000L) {
                runCatching { outFile.delete() }
                error("Downloaded APK looks incomplete. Please try again.")
            }
            onProgress(1f)
            outFile
        }
    }

    fun getExistingDownloadedApk(versionLabel: String): File? {
        val safeVer = versionLabel.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val f = File(File(context.cacheDir, "updates"), "CineVault-$safeVer.apk")
        return f.takeIf { it.exists() && it.length() >= 500_000L }
    }

    fun canRequestPackageInstalls(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else true
    }

    fun openUnknownSourcesSettings(launcherContext: Context = context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                )
                if (launcherContext !is android.app.Activity) {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                launcherContext.startActivity(intent)
            }
        }
    }

    /**
     * Must be called on the main thread with an Activity context when available
     * so OEM Android ROMs (MIUI, ColorOS, One UI) reliably show the package installer.
     */
    fun launchInstaller(apkFile: File, launcherContext: Context = context): Result<Unit> = runCatching {
        if (!apkFile.exists() || apkFile.length() < 500_000L) {
            error("Update file missing. Please re-download.")
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (launcherContext !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        launcherContext.startActivity(intent)
    }

    companion object {
        fun compareVersions(remote: String, local: String): Int {
            val r = remote.trim().removePrefix("v").removePrefix("V")
                .substringBefore("-").split(".").map { it.toIntOrNull() ?: 0 }
            val l = local.trim().removePrefix("v").removePrefix("V")
                .substringBefore("-").split(".").map { it.toIntOrNull() ?: 0 }
            val maxLen = maxOf(r.size, l.size)
            for (i in 0 until maxLen) {
                val rv = r.getOrElse(i) { 0 }
                val lv = l.getOrElse(i) { 0 }
                if (rv != lv) return rv.compareTo(lv)
            }
            return 0
        }
    }
}
