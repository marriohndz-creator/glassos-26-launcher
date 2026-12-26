package com.glassos.launcher.system

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.glassos.launcher.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

@Serializable
private data class GithubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    val assets: List<GithubAssetDto> = emptyList()
)

@Serializable
private data class GithubAssetDto(
    val name: String = "",
    @SerialName("browser_download_url") val downloadUrl: String = ""
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(
        val tagName: String,
        val notes: String,
        val apkUrl: String
    ) : UpdateCheckResult

    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

enum class InstallLaunchStatus {
    INSTALLER_OPENED,
    NEED_UNKNOWN_SOURCES_PERMISSION
}

/**
 * On-demand 1-tap GitHub Releases updater.
 * Never polls in the background — only runs when the user taps "Buscar actualización".
 */
object AppUpdater {
    private const val REPO = "marriohndz-creator/glassos-26-launcher"
    private const val LATEST_API = "https://api.github.com/repos/$REPO/releases/latest"
    private val json = Json { ignoreUnknownKeys = true }

    fun canRequestPackageInstalls(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else true
    }

    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(permIntent)
        }
    }

    suspend fun checkLatestRelease(): UpdateCheckResult = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(LATEST_API).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "GlassOS26-Launcher/${BuildConfig.VERSION_NAME}")
            }
            try {
                val code = conn.responseCode
                if (code == 404) {
                    return@withContext UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME)
                }
                if (code !in 200..299) {
                    return@withContext UpdateCheckResult.Error("GitHub respondió HTTP $code")
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val release = json.decodeFromString<GithubReleaseDto>(body)
                val apkAsset = release.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                    ?: return@withContext UpdateCheckResult.Error("La release no contiene APK")

                val remoteTag = release.tagName.removePrefix("v").trim()
                val current = BuildConfig.VERSION_NAME.removePrefix("v").trim()
                if (isNewerVersion(remoteTag, current)) {
                    UpdateCheckResult.UpdateAvailable(
                        tagName = release.tagName,
                        notes = release.body.trim(),
                        apkUrl = apkAsset.downloadUrl
                    )
                } else {
                    UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME)
                }
            } finally {
                conn.disconnect()
            }
        }.getOrElse { err ->
            UpdateCheckResult.Error(err.localizedMessage ?: "Sin conexión a internet")
        }
    }

    suspend fun downloadAndTriggerInstall(
        context: Context,
        apkUrl: String,
        onProgress: (Float) -> Unit
    ): Result<InstallLaunchStatus> = withContext(Dispatchers.IO) {
        runCatching {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val outFile = File(updatesDir, "glassos26-update.apk")
            if (outFile.exists()) outFile.delete()

            val conn = (URL(apkUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "GlassOS26-Launcher/${BuildConfig.VERSION_NAME}")
            }
            try {
                val total = conn.contentLengthLong.coerceAtLeast(1L)
                conn.inputStream.use { input ->
                    FileOutputStream(outFile).use { output ->
                        val buf = ByteArray(16 * 1024)
                        var copied = 0L
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            output.write(buf, 0, read)
                            copied += read
                            onProgress((copied.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                }
            } finally {
                conn.disconnect()
            }

            withContext(Dispatchers.Main) {
                if (!canRequestPackageInstalls(context)) {
                    openInstallPermissionSettings(context)
                    InstallLaunchStatus.NEED_UNKNOWN_SOURCES_PERMISSION
                } else {
                    launchApkInstaller(context, outFile)
                    InstallLaunchStatus.INSTALLER_OPENED
                }
            }
        }
    }

    fun installCachedApkIfPresent(context: Context): Boolean {
        val file = File(File(context.cacheDir, "updates"), "glassos26-update.apk")
        if (!file.exists() || !canRequestPackageInstalls(context)) return false
        launchApkInstaller(context, file)
        return true
    }

    private fun launchApkInstaller(context: Context, apkFile: File) {
        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
    }

    private fun isNewerVersion(remote: String, local: String): Boolean {
        if (remote == local) return false
        val rParts = remote.split(".", "-").mapNotNull { it.toIntOrNull() }
        val lParts = local.split(".", "-").mapNotNull { it.toIntOrNull() }
        val maxLen = maxOf(rParts.size, lParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val l = lParts.getOrElse(i) { 0 }
            if (r != l) return r > l
        }
        return remote != local
    }
}
