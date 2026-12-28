package com.glassos.launcher.data

import android.view.WindowManager
import android.util.DisplayMetrics
import kotlinx.coroutines.delay
import androidx.datastore.preferences.core.Preferences
import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

private val Context.layoutDataStore by preferencesDataStore(name = "glassos_layout_v1")

class LayoutStore(private val context: Context) {

    private val layoutKey = stringPreferencesKey("persisted_layout_json")
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    private val backupKey = stringPreferencesKey("persisted_layout_backup_json")

    private suspend fun read(key: Preferences.Key<String>): PersistedLayout? {
        var raw: String? = null
        for (attempt in 0..2) {
            val result = runCatching { context.layoutDataStore.data.first()[key] }
            if (result.isSuccess) {
                raw = result.getOrNull()
                break
            }
            delay(200)
        }
        if (raw.isNullOrBlank()) return null
        return runCatching { json.decodeFromString<PersistedLayout>(raw) }.getOrNull()
    }

    /** [installedApps] must not be empty: the caller waits until the system can list them. */
    suspend fun loadOrCreateDefault(
        installedApps: List<AppInfo>,
        dockPackages: List<String?>,
        stillLaunchable: suspend (Set<String>) -> Set<String>
    ): PersistedLayout {
        val decoded = read(layoutKey)
        if (decoded != null && (decoded.pages.isNotEmpty() || decoded.dockAppKeys.isNotEmpty())) {
            if (decoded.layoutVersion < LAYOUT_VERSION) {
                // One-time move to the tidy Home. The previous screen is kept and can be restored in Settings.
                saveBackup(decoded)
                val s = decoded.settings
                val tidy = tidyHome(
                    decoded.copy(settings = s.copy(useBuiltInIosWallpaper = !s.useCustomWallpaper)),
                    installedApps,
                    dockPackages
                )
                save(tidy)
                return tidy
            }
            val keep = stillLaunchable(missingPackages(decoded, installedApps))
            return reconcileWithInstalledApps(decoded, installedApps, dockPackages, keep)
        }
        val created = tidyHome(PersistedLayout(), installedApps, dockPackages)
        save(created)
        return created
    }

    suspend fun saveBackup(layout: PersistedLayout) {
        runCatching {
            val encoded = json.encodeToString(layout)
            context.layoutDataStore.edit { prefs -> prefs[backupKey] = encoded }
        }
    }

    suspend fun loadBackup(): PersistedLayout? = read(backupKey)

    fun missingPackages(layout: PersistedLayout, installedApps: List<AppInfo>): Set<String> {
        val valid = installedApps.mapTo(HashSet()) { it.key }
        return (placedKeys(layout) + layout.library.hidden + layout.library.placed.keys).filter { it !in valid }.mapTo(HashSet()) { it.substringBefore('/') }
    }

    private fun placedKeys(layout: PersistedLayout): List<String> =
        layout.dockAppKeys + layout.pages.flatten().flatMap { item ->
            when (item) {
                is HomeItem.AppSlot -> listOf(item.appKey)
                is HomeItem.FolderSlot -> item.appKeys
            }
        }

    suspend fun save(layout: PersistedLayout) {
        runCatching {
            val encoded = json.encodeToString(layout)
            context.layoutDataStore.edit { prefs ->
                prefs[layoutKey] = encoded
            }
        }
    }

    /**
     * Computes how many widget visual rows a page uses (each MEDIUM_4X2 = 1 row; every 2 SMALL_2X2 = 1 row).
     */
    fun countWidgetRows(widgets: List<HomeWidgetItem>, pageIndex: Int): Int {
        val pageWidgets = widgets.filter { it.pageIndex == pageIndex }
        var rows = 0
        var i = 0
        while (i < pageWidgets.size) {
            val w = pageWidgets[i]
            if (w.size == WidgetSize.MEDIUM_4X2) {
                rows++
                i++
            } else {
                val next = pageWidgets.getOrNull(i + 1)
                if (next != null && next.size == WidgetSize.SMALL_2X2) {
                    rows++
                    i += 2
                } else {
                    rows++
                    i++
                }
            }
        }
        return rows
    }

    /**
     * How many icons fit above the Dock on this phone, measured from its real height, system bars and text
     * size, so the last row never ends up behind the Dock on a short screen.
     */
    fun maxItemsForPage(layout: PersistedLayout, pageIndex: Int): Int {
        val cols = layout.settings.columns.coerceIn(4, 5)
        val metrics = context.resources.displayMetrics
        val density = metrics.density.coerceAtLeast(0.5f)
        val real = DisplayMetrics()
        @Suppress("DEPRECATION")
        (context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.defaultDisplay?.getRealMetrics(real)
        val screenDp = maxOf(real.heightPixels, metrics.heightPixels) / density
        fun barDp(name: String, fallback: Float): Float {
            val id = context.resources.getIdentifier(name, "dimen", "android")
            return if (id > 0) context.resources.getDimensionPixelSize(id) / density else fallback
        }
        val bars = barDp("status_bar_height", 24f) + barDp("navigation_bar_height", 48f)
        val available = screenDp - bars - DOCK_AREA_DP
        val labelDp = if (layout.settings.showLabels && !layout.settings.largeIcons) {
            19f * context.resources.configuration.fontScale.coerceIn(0.85f, 1.6f)
        } else 6f
        val rowDp = 60f + labelDp + 14f
        val forIcons = available - countWidgetRows(layout.widgets, pageIndex) * WIDGET_ROW_DP
        return cols * ((forIcons + 14f) / rowDp).toInt().coerceIn(1, 6)
    }

    /**
     * Gently spills overflowing items from any overcrowded page onto the next page (creating one if needed)
     * so adding widgets, switching 4x6 <-> 5x6, or restoring apps NEVER clips icons behind the Dock.
     */
    fun reflowPages(layout: PersistedLayout): PersistedLayout {
        val mutablePages = layout.pages.map { it.toMutableList() }.toMutableList()
        if (mutablePages.isEmpty()) mutablePages.add(mutableListOf())

        var idx = 0
        while (idx < mutablePages.size) {
            val cap = maxItemsForPage(layout, idx)
            val page = mutablePages[idx]
            if (page.size > cap) {
                val overflow = page.subList(cap, page.size).toList()
                page.subList(cap, page.size).clear()
                if (idx + 1 >= mutablePages.size) {
                    mutablePages.add(mutableListOf())
                }
                // Prepend overflow to next page so visual order stays natural
                mutablePages[idx + 1].addAll(0, overflow)
            }
            idx++
        }

        // Remove empty trailing pages (keep page 0 always and keep pages that host widgets)
        val widgetPages = layout.widgets.map { it.pageIndex }.toSet()
        val keptIndices = mutablePages.indices.filter { pageIdx ->
            pageIdx == 0 || mutablePages[pageIdx].isNotEmpty() || pageIdx in widgetPages
        }
        // Widgets move with their page when an empty page before them disappears
        return layout.copy(
            pages = keptIndices.map { mutablePages[it].toList() },
            widgets = layout.widgets.map { w ->
                val newIndex = keptIndices.indexOf(w.pageIndex)
                if (newIndex < 0 || newIndex == w.pageIndex) w else w.copy(pageIndex = newIndex)
            }
        )
    }

    /**
     * Removes uninstalled apps and nothing else. Apps in [keepPackages] stay even if the system list misses
     * them, and an app whose launcher activity was renamed (e.g. an alternate icon) keeps its place.
     */
    fun reconcileWithInstalledApps(
        saved: PersistedLayout,
        installedApps: List<AppInfo>,
        dockPackages: List<String?>,
        keepPackages: Set<String> = emptySet(),
        newlyInstalled: Set<String> = emptySet()
    ): PersistedLayout {
        if (installedApps.isEmpty()) return saved
        val listed = installedApps.mapTo(HashSet()) { it.key }
        val byPackage = installedApps.groupBy { it.packageName }
        fun current(key: String): String =
            if (key in listed) key else byPackage[key.substringBefore('/')]?.firstOrNull()?.key ?: key
        val layout = saved.copy(
            dockAppKeys = saved.dockAppKeys.map(::current).distinct(),
            pages = saved.pages.map { page ->
                page.map { item ->
                    when (item) {
                        is HomeItem.AppSlot -> item.copy(appKey = current(item.appKey))
                        is HomeItem.FolderSlot -> item.copy(appKeys = item.appKeys.map(::current).distinct())
                    }
                }
            },
            // An update that renames an app's entry must not bring it out of hiding
            library = saved.library.run {
                fun stays(key: String) = key in listed || key.substringBefore('/') in keepPackages
                copy(
                    hidden = hidden.map(::current).filter(::stays).distinct(),
                    placed = placed.mapKeys { current(it.key) }.filterKeys(::stays)
                )
            }
        )
        val hidden = layout.library.hidden.toSet()
        val validKeys = listed + placedKeys(layout).filter { it.substringBefore('/') in keepPackages } - hidden

        // Home is never left without a Dock
        val cleanedDock = layout.dockAppKeys.filter { it in validKeys }.take(4)
            .ifEmpty { fillDock(emptyList(), installedApps.filter { it.key !in hidden }, dockPackages) }
        val cleanedHidden = layout.hiddenFromHomeKeys.filter { it in validKeys && it !in cleanedDock }.distinct()
        val usedKeys = LinkedHashSet<String>(cleanedDock).apply { addAll(cleanedHidden) }

        val cleanedPages = layout.pages.map { page ->
            page.mapNotNull { item ->
                when (item) {
                    is HomeItem.AppSlot -> {
                        if (item.appKey in validKeys && usedKeys.add(item.appKey)) item else null
                    }
                    is HomeItem.FolderSlot -> {
                        val validChildren = item.appKeys.filter { it in validKeys && usedKeys.add(it) }
                        when {
                            validChildren.isEmpty() -> null
                            // Only collapse if apps were uninstalled; a folder the user made with one app stays
                            validChildren.size == 1 && item.appKeys.size > 1 ->
                                HomeItem.AppSlot(id = item.id, appKey = validChildren.first())
                            else -> item.copy(appKeys = validChildren)
                        }
                    }
                }
            }
        }.toMutableList()

        // Everything is always in the App Library; Home only grows if the user asked for it
        val newApps = if (layout.settings.newAppsToHome) {
            installedApps.filter { it.key in newlyInstalled && it.key !in usedKeys && it.key !in hidden }
        } else emptyList()
        if (newApps.isNotEmpty()) {
            if (cleanedPages.isEmpty()) cleanedPages.add(emptyList())
            val lastIdx = cleanedPages.lastIndex
            val updatedLast = cleanedPages[lastIdx].toMutableList()
            for (app in newApps) {
                updatedLast.add(HomeItem.AppSlot(id = UUID.randomUUID().toString(), appKey = app.key))
            }
            cleanedPages[lastIdx] = updatedLast
        }

        val base = layout.copy(
            pages = cleanedPages.ifEmpty { listOf(emptyList()) },
            dockAppKeys = cleanedDock,
            hiddenFromHomeKeys = cleanedHidden,
            recentLaunchedKeys = layout.recentLaunchedKeys.filter { it in validKeys }
        )
        return reflowPages(base)
    }

    private fun fillDock(
        current: List<String>,
        apps: List<AppInfo>,
        dockPackages: List<String?>
    ): List<String> {
        val fallbacks = listOf(
            listOf("dialer", "phone"),
            listOf("messaging", "whatsapp", "messages"),
            listOf("chrome", "firefox", "browser"),
            listOf("camera")
        )
        val dock = current.toMutableList()
        fallbacks.forEachIndexed { i, patterns ->
            if (dock.size >= 4) return@forEachIndexed
            val match = apps.firstOrNull { it.packageName == dockPackages.getOrNull(i) }
                ?: patterns.firstNotNullOfOrNull { p ->
                    apps.firstOrNull { it.packageName.lowercase().contains(p) }
                }
            if (match != null && match.key !in dock) dock.add(match.key)
        }
        for (app in apps) {
            if (dock.size >= 4) break
            if (app.key !in dock) dock.add(app.key)
        }
        return dock
    }

    /**
     * One calm Home page: widgets, the apps actually used and a couple of folders. The rest lives in the
     * App Library. Keeps the user's Dock, folders, widgets and settings.
     */
    fun tidyHome(
        current: PersistedLayout,
        apps: List<AppInfo>,
        dockPackages: List<String?>
    ): PersistedLayout {
        val byKey = apps.associateBy { it.key }
        // Older versions filled the phone slot with Contacts; make room for the dialer
        val hasDialer = current.dockAppKeys.any { byKey[it]?.packageName == dockPackages.firstOrNull() }
        val savedDock = current.dockAppKeys.filter { it in byKey }.take(4)
        val dialer = apps.firstOrNull { it.packageName == dockPackages.firstOrNull() }?.key
        val dock = fillDock(
            if (hasDialer || dialer == null) savedDock
            else savedDock.map { key -> if (key.contains("contacts")) dialer else key }.distinct(),
            apps,
            dockPackages
        )
        val used = dock.toMutableSet()

        val ownFolders = current.pages.flatten().filterIsInstance<HomeItem.FolderSlot>().mapNotNull { folder ->
            val children = folder.appKeys.filter { it in byKey && it !in used }
            used.addAll(children)
            if (children.isEmpty()) null else folder.copy(appKeys = children)
        }

        val essentials = listOf(
            "photos", "gallery", "calendar", "maps", "whatsapp", "gm", "deskclock", "clock",
            "youtube", "spotify", "instagram", "keep", "settings", "calculator", "vending"
        ).mapNotNull { p -> apps.firstOrNull { it.packageName.lowercase().contains(p) }?.key }
        val appCount = (8 - ownFolders.size.coerceAtLeast(2)).coerceAtLeast(4)
        val homeApps = (current.recentLaunchedKeys.filter { it in byKey } + essentials)
            .distinct()
            .filter { it !in used }
            .take(appCount)
        used.addAll(homeApps)

        val folders: List<HomeItem> = ownFolders.ifEmpty {
            val names = listOf(
                AppCategory.SOCIAL to "Social",
                AppCategory.PRODUCTIVITY to "Trabajo",
                AppCategory.ENTERTAINMENT to "Ocio",
                AppCategory.SHOPPING to "Compras",
                AppCategory.UTILITIES to "Utilidades",
                AppCategory.CREATIVITY to "Fotos"
            )
            names.mapNotNull { (category, name) ->
                val children = apps.filter { it.category == category && it.key !in used }.take(9).map { it.key }
                if (children.size < 2) null
                else HomeItem.FolderSlot(id = UUID.randomUUID().toString(), name = name, appKeys = children)
            }.take(2)
        }

        val slots: List<HomeItem> = homeApps.map {
            HomeItem.AppSlot(id = UUID.randomUUID().toString(), appKey = it)
        }
        val firstRow = current.settings.columns.coerceIn(4, 5)
        val home = slots.take(firstRow) + folders + slots.drop(firstRow)

        // The stock single weather card becomes weather + calendar; anything the user added stays
        val onlyStock = current.widgets.isEmpty() ||
            current.widgets.singleOrNull()?.id == "widget_smart_stack_default"
        val widgets = if (onlyStock) {
            listOf(
                HomeWidgetItem("widget_weather_home", BuiltInWidgetType.SMART_STACK, WidgetSize.SMALL_2X2, 0),
                HomeWidgetItem("widget_calendar_home", BuiltInWidgetType.CALENDAR, WidgetSize.SMALL_2X2, 0)
            )
        } else {
            val order = (listOf(0) + current.widgets.map { it.pageIndex }.sorted()).distinct()
            current.widgets.map { it.copy(pageIndex = order.indexOf(it.pageIndex)) }
        }
        val pageCount = (widgets.maxOfOrNull { it.pageIndex } ?: 0) + 1

        return reflowPages(
            current.copy(
                pages = List(pageCount) { if (it == 0) home else emptyList() },
                dockAppKeys = dock,
                widgets = widgets,
                hiddenFromHomeKeys = emptyList(),
                recentLaunchedKeys = current.recentLaunchedKeys.filter { it in byKey }.ifEmpty { homeApps.take(4) },
                layoutVersion = LAYOUT_VERSION
            )
        )
    }

    companion object {
        const val LAYOUT_VERSION = 1
        private const val DOCK_AREA_DP = 150f // Dock, search pill and margins, as laid out in HomePageGrid
        private const val WIDGET_ROW_DP = 168f
    }
}
