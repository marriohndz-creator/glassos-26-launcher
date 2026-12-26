package com.glassos.launcher.system

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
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

sealed interface InstallLaunchResult {
    data class InstallerOpened(val versionName: String, val versionCode: Long) : InstallLaunchResult
    data object NeedUnknownSourcesPermission : InstallLaunchResult
}

/**
 * On-demand 1-tap GitHub Releases updater.
 * - Zero background polling / 0% idle battery.
 * - Names APKs by exact release tag and cleans stale cached APKs so an older version can NEVER be reinstalled.
 * - Follows cross-host GitHub CDN redirects explicitly and verifies downloaded APK versionCode before installing.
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

    fun clearStaleUpdateCache(context: Context, keepTag: String? = null) {
        val dir = File(context.cacheDir, "updates")
        if (!dir.exists()) return
        val keepName = keepTag?.let { apkFileNameForTag(it) }
        dir.listFiles()?.forEach { file ->
            if (file.name != keepName) {
                runCatching { file.delete() }
            }
        }
    }

    suspend fun checkLatestRelease(context: Context): UpdateCheckResult = withContext(Dispatchers.IO) {
        runCatching {
            val conn = openWithRedirects(LATEST_API, acceptHeader = "application/vnd.github+json")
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
                    clearStaleUpdateCache(context, keepTag = release.tagName)
                    UpdateCheckResult.UpdateAvailable(
                        tagName = release.tagName,
                        notes = release.body.trim(),
                        apkUrl = apkAsset.downloadUrl
                    )
                } else {
                    clearStaleUpdateCache(context, keepTag = null)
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
        tagName: String,
        apkUrl: String,
        onProgress: (Float) -> Unit
    ): Result<InstallLaunchResult> = withContext(Dispatchers.IO) {
        runCatching {
            clearStaleUpdateCache(context, keepTag = null)
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val outFile = File(updatesDir, apkFileNameForTag(tagName))
            if (outFile.exists()) outFile.delete()

            val conn = openWithRedirects(apkUrl, acceptHeader = "application/octet-stream")
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    error("Descarga falló con HTTP $code")
                }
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
                        output.fd.sync()
                    }
                }
            } finally {
                conn.disconnect()
            }

            // Validate downloaded APK integrity & verify it is strictly newer than installed build
            val archiveInfo = validateDownloadedApk(context, outFile)
            val newVersionName = archiveInfo.versionName ?: tagName.removePrefix("v")
            val newVersionCode = PackageInfoCompat.getLongVersionCode(archiveInfo)

            withContext(Dispatchers.Main) {
                if (!canRequestPackageInstalls(context)) {
                    openInstallPermissionSettings(context)
                    InstallLaunchResult.NeedUnknownSourcesPermission
                } else {
                    launchApkInstaller(context, outFile)
                    InstallLaunchResult.InstallerOpened(newVersionName, newVersionCode)
                }
            }
        }
    }

    /**
     * Installs a cached APK ONLY if it matches the exact requested [tagName],
     * passes archive validation, and has a strictly higher versionCode than currently installed.
     */
    fun installCachedApkForTagIfValid(context: Context, tagName: String): InstallLaunchResult.InstallerOpened? {
        if (!canRequestPackageInstalls(context)) return null
        val file = File(File(context.cacheDir, "updates"), apkFileNameForTag(tagName))
        if (!file.exists()) return null
        val info = runCatching { validateDownloadedApk(context, file) }.getOrNull() ?: run {
            runCatching { file.delete() }
            return null
        }
        launchApkInstaller(context, file)
        return InstallLaunchResult.InstallerOpened(
            versionName = info.versionName ?: tagName.removePrefix("v"),
            versionCode = PackageInfoCompat.getLongVersionCode(info)
        )
    }

    private fun validateDownloadedApk(context: Context, apkFile: File): android.content.pm.PackageInfo {
        if (!apkFile.exists() || apkFile.length() < 500_000L) {
            error("APK incompleto (${apkFile.length()} bytes)")
        }
        val info = context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, 0)
            ?: error("El archivo descargado no es un APK válido")
        if (info.packageName != context.packageName) {
            error("Paquete incompatible: ${info.packageName}")
        }
        val archiveCode = PackageInfoCompat.getLongVersionCode(info)
        if (archiveCode <= BuildConfig.VERSION_CODE.toLong()) {
            error("El APK descargado (build $archiveCode) no es más nuevo que el instalado (${BuildConfig.VERSION_CODE})")
        }
        return info
    }

    private fun openWithRedirects(initialUrl: String, acceptHeader: String): HttpURLConnection {
        var currentUrl = initialUrl
        repeat(6) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("Accept", acceptHeader)
                setRequestProperty("User-Agent", "GlassOS26-Launcher/${BuildConfig.VERSION_NAME}")
                setRequestProperty("Cache-Control", "no-cache")
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val next = conn.getHeaderField("Location")
                conn.disconnect()
                if (next.isNullOrBlank()) error("Redirección vacía (HTTP $code)")
                currentUrl = URL(URL(currentUrl), next).toString()
            } else {
                return conn
            }
        }
        error("Demasiadas redirecciones al descargar desde GitHub")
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
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        context.startActivity(installIntent)
    }

    private fun apkFileNameForTag(tagName: String): String {
        val safe = tagName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return "glassos26-$safe.apk"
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
