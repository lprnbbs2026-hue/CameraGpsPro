package com.lprnbbs.cameragpspro

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executor
import java.util.concurrent.Executors

data class AppRelease(
    val versionName: String,
    val downloadUrl: String,
    val releaseUrl: String,
    val notes: String
)

enum class UpdateInstallResult {
    INSTALLER_OPENED,
    PERMISSION_REQUIRED,
    FAILED
}

object AppUpdater {
    private const val OWNER = "lprnbbs2026-hue"
    private const val REPOSITORY = "CameraGpsPro"
    private val executor: Executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun checkForUpdate(context: Context, callback: (AppRelease?) -> Unit) {
        executor.execute {
            val release = try {
                val connection = (URL(
                    "https://api.github.com/repos/$OWNER/$REPOSITORY/releases/latest"
                ).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", context.packageName)
                    connectTimeout = 15_000
                    readTimeout = 15_000
                }
                if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                    null
                } else {
                    val json = connection.inputStream.bufferedReader().use { it.readText() }
                    parseRelease(context, JSONObject(json))
                }
            } catch (_: Exception) {
                null
            }
            mainHandler.post { callback(release) }
        }
    }

    fun downloadAndInstall(
        context: Context,
        release: AppRelease,
        callback: (UpdateInstallResult) -> Unit
    ) {
        executor.execute {
            try {
                val updateDir = File(context.cacheDir, "updates").apply { mkdirs() }
                val apk = File(updateDir, "CameraGpsPro-${release.versionName}.apk")
                apk.delete()

                val connection = (URL(release.downloadUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/octet-stream")
                    setRequestProperty("User-Agent", context.packageName)
                    connectTimeout = 30_000
                    readTimeout = 30_000
                    instanceFollowRedirects = true
                }
                if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                    throw IllegalStateException("APK download failed: ${connection.responseCode}")
                }
                connection.inputStream.use { input ->
                    apk.outputStream().use { output -> input.copyTo(output) }
                }

                val uri: Uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    apk
                )
                mainHandler.post {
                    try {
                        if (
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                            !context.packageManager.canRequestPackageInstalls()
                        ) {
                            val settingsIntent = Intent(
                                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:${context.packageName}")
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            context.startActivity(settingsIntent)
                            callback(UpdateInstallResult.PERMISSION_REQUIRED)
                        } else {
                            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(uri, "application/vnd.android.package-archive")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(installIntent)
                            callback(UpdateInstallResult.INSTALLER_OPENED)
                        }
                    } catch (_: Exception) {
                        callback(UpdateInstallResult.FAILED)
                    }
                }
                return@execute
            } catch (_: Exception) {
            }
            mainHandler.post { callback(UpdateInstallResult.FAILED) }
        }
    }

    private fun parseRelease(context: Context, json: JSONObject): AppRelease? {
        val tag = json.optString("tag_name").trim().removePrefix("v")
        if (tag.isEmpty()) return null

        val currentVersion = context.packageManager
            .getPackageInfo(context.packageName, 0)
            .versionName ?: "0"
        if (!isNewerVersion(tag, currentVersion)) return null

        val assets = json.optJSONArray("assets") ?: return null
        for (index in 0 until assets.length()) {
            val asset = assets.optJSONObject(index) ?: continue
            val name = asset.optString("name")
            val downloadUrl = asset.optString("browser_download_url")
            if (name.endsWith(".apk", ignoreCase = true) && downloadUrl.isNotEmpty()) {
                return AppRelease(
                    versionName = tag,
                    downloadUrl = downloadUrl,
                    releaseUrl = json.optString("html_url"),
                    notes = json.optString("body").trim()
                )
            }
        }
        return null
    }

    private fun isNewerVersion(latest: String, current: String): Boolean {
        val latestParts = latest.split(".", "-", "_").mapNotNull { it.toIntOrNull() }
        val currentParts = current.split(".", "-", "_").mapNotNull { it.toIntOrNull() }
        val size = maxOf(latestParts.size, currentParts.size)
        for (index in 0 until size) {
            val latestPart = latestParts.getOrElse(index) { 0 }
            val currentPart = currentParts.getOrElse(index) { 0 }
            if (latestPart != currentPart) return latestPart > currentPart
        }
        return false
    }
}
