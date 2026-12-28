package com.glassos.launcher.system

import android.app.AppOpsManager
import android.app.WallpaperManager
import android.app.admin.DevicePolicyManager
import android.app.usage.StorageStatsManager
import android.app.usage.UsageStatsManager
import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Build
import android.os.Process
import android.os.storage.StorageManager
import android.provider.Settings
import android.provider.Telephony
import android.view.accessibility.AccessibilityManager
import android.view.inputmethod.InputMethodManager
import androidx.compose.runtime.Immutable
import androidx.core.app.NotificationManagerCompat
import com.glassos.launcher.data.AppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** [days] since it was last used; null when the phone has no record of it ever being opened. */
@Immutable
data class UnusedApp(val app: AppInfo, val days: Int?, val bytes: Long)

@Immutable
data class UnusedReport(val granted: Boolean = false, val read: Boolean = false, val apps: List<UnusedApp> = emptyList()) {
    val bytes: Long get() = apps.sumOf { it.bytes }
}

/**
 * Finds the apps nobody opens. Needs the "usage access" the user grants in the phone's settings; what it
 * reads is looked at once, on the phone, and not stored.
 */
class UnusedApps(private val context: Context) {

    @Suppress("DEPRECATION")
    fun isGranted(): Boolean = runCatching {
        context.getSystemService(AppOpsManager::class.java)
            .checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) ==
            AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    suspend fun read(apps: List<AppInfo>, widgetIds: List<Int>, alsoNeeded: Set<String>): UnusedReport =
        withContext(Dispatchers.IO) {
            if (!isGranted()) return@withContext UnusedReport(granted = false, read = true)
            val now = System.currentTimeMillis()
            val stats = runCatching {
                context.getSystemService(UsageStatsManager::class.java)
                    .queryAndAggregateUsageStats(now - 365 * DAY, now)
            }.getOrNull()
            // Without any record at all every app would look abandoned
            if (stats.isNullOrEmpty()) return@withContext UnusedReport(granted = true, read = true)
            val needed = workingInSilence(widgetIds) + alsoNeeded + context.packageName
            val found = apps.asSequence()
                .filter { !it.isSystemApp && it.packageName !in needed }
                .distinctBy { it.packageName }
                .mapNotNull { app ->
                    val used = stats[app.packageName]?.let { s ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            maxOf(s.lastTimeUsed, s.lastTimeVisible, s.lastTimeForegroundServiceUsed)
                        } else s.lastTimeUsed
                    } ?: 0L
                    val opened = used > EPOCH_NOISE
                    if (now - maxOf(used, app.installedAt) < UNUSED_AFTER_DAYS * DAY) return@mapNotNull null
                    UnusedApp(app, if (opened) ((now - used) / DAY).toInt() else null, sizeOf(app.packageName))
                }
                .sortedByDescending { it.bytes }
                .toList()
            UnusedReport(granted = true, read = true, apps = found)
        }

    private fun sizeOf(packageName: String): Long = runCatching {
        context.getSystemService(StorageStatsManager::class.java)
            .queryStatsForPackage(StorageManager.UUID_DEFAULT, packageName, Process.myUserHandle())
            .run { appBytes + dataBytes }
    }.getOrDefault(0L)

    /** Keyboards, widgets, password managers...: useful without ever being opened. */
    private fun workingInSilence(widgetIds: List<Int>): Set<String> {
        val out = HashSet<String>()
        fun add(block: () -> Collection<String?>?) {
            runCatching { block() }.getOrNull()?.filterNotNullTo(out)
        }
        add { context.getSystemService(InputMethodManager::class.java).enabledInputMethodList.map { it.packageName } }
        add {
            context.getSystemService(AccessibilityManager::class.java)
                .getEnabledAccessibilityServiceList(-1).map { it.resolveInfo?.serviceInfo?.packageName }
        }
        add { context.getSystemService(DevicePolicyManager::class.java).activeAdmins?.map { it.packageName } }
        add { NotificationManagerCompat.getEnabledListenerPackages(context) }
        add { AppWidgetManager.getInstance(context).let { m -> widgetIds.map { m.getAppWidgetInfo(it)?.provider?.packageName } } }
        add { listOf(Telephony.Sms.getDefaultSmsPackage(context)) }
        add { listOf(WallpaperManager.getInstance(context).wallpaperInfo?.packageName) }
        add {
            listOf("autofill_service", "credential_service").flatMap { name ->
                Settings.Secure.getString(context.contentResolver, name).orEmpty().split(':').map { it.substringBefore('/') }
            }
        }
        return out
    }

    companion object {
        private const val DAY = 86_400_000L
        private const val EPOCH_NOISE = 1_000L * DAY
        const val UNUSED_AFTER_DAYS = -1L
    }
}
