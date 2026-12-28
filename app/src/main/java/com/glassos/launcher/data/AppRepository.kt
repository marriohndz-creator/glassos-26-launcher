package com.glassos.launcher.data

import android.provider.MediaStore
import android.provider.Telephony
import android.content.pm.PackageManager
import android.app.ActivityOptions
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.graphics.Rect
import android.net.Uri
import android.os.Process
import android.os.UserHandle
import android.provider.Settings
import android.view.View
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AppRepository(private val context: Context) {

    private val launcherApps: LauncherApps? = context.getSystemService(LauncherApps::class.java)
    private val ownPackage = context.packageName

    suspend fun loadInstalledApps(): List<AppInfo> = withContext(Dispatchers.IO) {
        val service = launcherApps ?: return@withContext emptyList()
        val activities = runCatching {
            service.getActivityList(null, Process.myUserHandle())
        }.getOrDefault(emptyList())

        activities
            .asSequence()
            .filter { it.componentName.packageName != ownPackage }
            .map { info ->
                val pkg = info.componentName.packageName
                val cls = info.componentName.className
                val label = info.label?.toString()?.trim().orEmpty().ifEmpty { pkg }
                val appFlags = info.applicationInfo.flags
                val isSystem = (appFlags and ApplicationInfo.FLAG_SYSTEM) != 0
                AppInfo(
                    key = "$pkg/$cls",
                    packageName = pkg,
                    activityName = cls,
                    label = label,
                    category = categorize(info, pkg, label),
                    isSystemApp = isSystem,
                    installedAt = info.firstInstallTime
                )
            }
            .sortedBy { it.label.lowercase() }
            .toList()
    }

    /** Default phone, SMS, browser and camera packages, in Dock order (null where there is none). */
    suspend fun preferredDockPackages(): List<String?> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        fun handler(intent: Intent): String? = runCatching {
            pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        }.getOrNull()
        listOf(
            handler(Intent(Intent.ACTION_DIAL)),
            runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull(),
            handler(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).addCategory(Intent.CATEGORY_BROWSABLE)),
            handler(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
        )
    }

    /**
     * Packages missing from the launcher list that are in fact still installed and launchable: the list can
     * be briefly incomplete while an app updates, and that must never cost the user their layout.
     */
    suspend fun stillLaunchable(packages: Set<String>): Set<String> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        packages.filterTo(HashSet()) { pkg ->
            runCatching {
                pm.getApplicationInfo(pkg, 0).enabled && pm.getLaunchIntentForPackage(pkg) != null
            }.getOrDefault(false)
        }
    }

    /**
     * Launches an app directly using foreground Activity.startActivity + Android's native
     * ActivityOptions.makeClipRevealAnimation anchored to the tapped icon's exact root bounds.
     * Zero artificial delay, zero fake overlay curtains, zero flicker.
     */
    fun launchApp(
        app: AppInfo,
        launcherContext: Context = context,
        sourceView: View? = null,
        rootBounds: Rect? = null,
        growFromIcon: Boolean = true
    ): Boolean {
        val component = ComponentName(app.packageName, app.activityName)
        val launchIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            this.component = component
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            if (rootBounds != null) {
                sourceBounds = rootBounds
            }
        }

        val optionsBundle = when {
            growFromIcon && sourceView != null && rootBounds != null &&
                rootBounds.width() > 0 && rootBounds.height() > 0 -> {
                // The system grows the real app window out of the icon. The start has the proportions of the
                // screen: starting from the icon's own square squeezed the app while it grew.
                val screen = sourceView.rootView
                val startWidth = rootBounds.width()
                val startHeight = (startWidth * screen.height / screen.width.coerceAtLeast(1)).coerceAtLeast(1)
                // The icon is the square at the top of these bounds; its name is below
                val iconCentre = rootBounds.top + minOf(rootBounds.width(), rootBounds.height()) / 2
                ActivityOptions.makeScaleUpAnimation(
                    sourceView,
                    rootBounds.left.coerceAtLeast(0),
                    (iconCentre - startHeight / 2).coerceAtLeast(0),
                    startWidth,
                    startHeight
                ).toBundle()
            }
            sourceView != null && rootBounds != null && rootBounds.width() > 0 && rootBounds.height() > 0 -> {
                ActivityOptions.makeClipRevealAnimation(
                    sourceView,
                    rootBounds.left.coerceAtLeast(0),
                    rootBounds.top.coerceAtLeast(0),
                    rootBounds.width(),
                    rootBounds.height()
                ).toBundle()
            }
            sourceView != null -> {
                ActivityOptions.makeClipRevealAnimation(
                    sourceView,
                    sourceView.width / 2,
                    sourceView.height / 2,
                    1,
                    1
                ).toBundle()
            }
            else -> null
        }

        // Primary path: foreground Activity.startActivity preserves WindowToken for ANIM_SCALE_UP!
        val primaryOk = runCatching {
            launcherContext.startActivity(launchIntent, optionsBundle)
            true
        }.getOrDefault(false)
        if (primaryOk) return true

        // Fallback 1: PackageManager launch intent
        val fallbackOk = runCatching {
            val pmIntent = launcherContext.packageManager.getLaunchIntentForPackage(app.packageName)
                ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (pmIntent != null) {
                launcherContext.startActivity(pmIntent, optionsBundle)
                true
            } else false
        }.getOrDefault(false)
        if (fallbackOk) return true

        // Fallback 2: LauncherApps service
        val service = launcherApps ?: return false
        return runCatching {
            service.startMainActivity(component, Process.myUserHandle(), rootBounds, optionsBundle)
            true
        }.getOrDefault(false)
    }

    fun getAppShortcuts(packageName: String): List<AppShortcutItem> {
        val service = launcherApps ?: return emptyList()
        if (!service.hasShortcutHostPermission()) return emptyList()
        val query = LauncherApps.ShortcutQuery().apply {
            setPackage(packageName)
            setQueryFlags(
                LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST
            )
        }
        return runCatching {
            service.getShortcuts(query, Process.myUserHandle())
                .orEmpty()
                .take(4)
                .mapNotNull { sc ->
                    val label = (sc.shortLabel ?: sc.longLabel)?.toString()?.trim() ?: return@mapNotNull null
                    AppShortcutItem(
                        id = sc.id,
                        packageName = sc.`package`,
                        label = label
                    )
                }
        }.getOrDefault(emptyList())
    }

    fun launchShortcut(shortcut: AppShortcutItem) {
        val service = launcherApps ?: return
        runCatching {
            service.startShortcut(
                shortcut.packageName,
                shortcut.id,
                null,
                null,
                Process.myUserHandle()
            )
        }
    }

    fun openAppInfo(packageName: String) {
        runCatching {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun uninstallApp(packageName: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_DELETE).apply {
                data = Uri.fromParts("package", packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun registerPackageCallback(onChanged: (String?) -> Unit): LauncherApps.Callback? {
        val service = launcherApps ?: return null
        val cb = object : LauncherApps.Callback() {
            override fun onPackageRemoved(packageName: String, user: UserHandle) = onChanged(packageName)
            override fun onPackageAdded(packageName: String, user: UserHandle) = onChanged(packageName)
            override fun onPackageChanged(packageName: String, user: UserHandle) = onChanged(packageName)
            override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = onChanged(null)
            override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = onChanged(null)
        }
        runCatching { service.registerCallback(cb) }
        return cb
    }

    fun unregisterPackageCallback(callback: LauncherApps.Callback?) {
        if (callback != null) {
            runCatching { launcherApps?.unregisterCallback(callback) }
        }
    }

    private fun categorize(info: LauncherActivityInfo, pkg: String, label: String): AppCategory {
        val p = pkg.lowercase()
        val l = label.lowercase()

        // Package-based smart heuristics first for Pixel & popular apps
        return when {
            p.contains("whatsapp") || p.contains("instagram") || p.contains("telegram") ||
                p.contains("messaging") || p.contains("dialer") || p.contains("contacts") ||
                p.contains("facebook") || p.contains("twitter") || p.contains("discord") ||
                p.contains("snapchat") || p.contains("tiktok") || p.contains("threads") ||
                p.contains("signal") || p.contains("linkedin") || p.contains("messenger") ->
                AppCategory.SOCIAL

            p.contains("camera") || p.contains("photos") || p.contains("gallery") ||
                p.contains("snapseed") || p.contains("lightroom") || p.contains("capcut") ||
                p.contains("canva") || p.contains("vsco") ->
                AppCategory.CREATIVITY

            p.contains("youtube") || p.contains("spotify") || p.contains("netflix") ||
                p.contains("music") || p.contains("disney") || p.contains("twitch") ||
                p.contains("primevideo") || p.contains("hbo") || p.contains("podcast") ->
                AppCategory.ENTERTAINMENT

            p.contains("maps") || p.contains("waze") || p.contains("uber") ||
                p.contains("didi") || p.contains("airbnb") || p.contains("booking") ||
                p.contains("flights") || p.contains("transit") ->
                AppCategory.TRAVEL

            p.contains("gm") && p.contains("google") || p.contains("calendar") ||
                p.contains("docs") || p.contains("sheets") || p.contains("slides") ||
                p.contains("drive") || p.contains("keep") || p.contains("notion") ||
                p.contains("slack") || p.contains("teams") || p.contains("zoom") ||
                p.contains("meet") || p.contains("outlook") || p.contains("office") ->
                AppCategory.PRODUCTIVITY

            p.contains("amazon") || p.contains("mercadolibre") || p.contains("mercadopago") ||
                p.contains("paypal") || p.contains("wallet") || p.contains("bank") ||
                p.contains("bbva") || p.contains("nubank") || p.contains("santander") ||
                p.contains("banamex") || p.contains("rappi") || p.contains("ubereats") ->
                AppCategory.SHOPPING

            p.contains("chrome") || p.contains("firefox") || p.contains("browser") ||
                p.contains("reddit") || p.contains("news") || p.contains("weather") ||
                p.contains("kindle") || p.contains("wikipedia") || p.contains("medium") ->
                AppCategory.INFORMATION

            p.contains("settings") || p.contains("vending") || p.contains("calculator") ||
                p.contains("deskclock") || p.contains("clock") || p.contains("files") ||
                p.contains("documentsui") || p.contains("recorder") || p.contains("translate") ||
                p.contains("authenticator") || p.contains("pixel") || l.contains("ajustes") ->
                AppCategory.UTILITIES

            else -> when (info.applicationInfo.category) {
                ApplicationInfo.CATEGORY_GAME -> AppCategory.GAMES
                ApplicationInfo.CATEGORY_SOCIAL -> AppCategory.SOCIAL
                ApplicationInfo.CATEGORY_PRODUCTIVITY -> AppCategory.PRODUCTIVITY
                ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO -> AppCategory.ENTERTAINMENT
                ApplicationInfo.CATEGORY_IMAGE -> AppCategory.CREATIVITY
                ApplicationInfo.CATEGORY_MAPS -> AppCategory.TRAVEL
                ApplicationInfo.CATEGORY_NEWS -> AppCategory.INFORMATION
                else -> AppCategory.OTHER
            }
        }
    }
}
