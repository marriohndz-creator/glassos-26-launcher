package com.glassos.launcher.data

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

    suspend fun loadOrCreateDefault(installedApps: List<AppInfo>): PersistedLayout {
        val raw = runCatching {
            context.layoutDataStore.data.first()[layoutKey]
        }.getOrNull()

        if (!raw.isNullOrBlank()) {
            val decoded = runCatching { json.decodeFromString<PersistedLayout>(raw) }.getOrNull()
            if (decoded != null && (decoded.pages.isNotEmpty() || decoded.dockAppKeys.isNotEmpty())) {
                return reconcileWithInstalledApps(decoded, installedApps)
            }
        }
        val created = buildInitialPixelIosLayout(installedApps)
        save(created)
        return created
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
     * Exact safe icon capacity per page for Pixel displays so bottom rows NEVER clip behind the Dock:
     * - 0 widget rows -> 6 rows (24 items in 4x6, 30 items in 5x6)
     * - 1 widget row  -> 4 rows (16 items in 4x6, 20 items in 5x6)
     * - 2 widget rows -> 2 rows (8 items in 4x6, 10 items in 5x6)
     */
    fun maxItemsForPage(layout: PersistedLayout, pageIndex: Int): Int {
        val cols = layout.settings.columns.coerceIn(4, 5)
        val widgetRows = countWidgetRows(layout.widgets, pageIndex)
        val iconRows = (6 - widgetRows * 2).coerceIn(1, 6)
        return cols * iconRows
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
        val compacted: List<List<HomeItem>> = mutablePages.filterIndexed { pageIdx, items ->
            pageIdx == 0 || items.isNotEmpty() || pageIdx in widgetPages
        }.map { it.toList() }
        return layout.copy(pages = compacted.ifEmpty { listOf(emptyList()) })
    }

    fun reconcileWithInstalledApps(layout: PersistedLayout, installedApps: List<AppInfo>): PersistedLayout {
        val validKeys = installedApps.map { it.key }.toSet()

        val cleanedDock = layout.dockAppKeys.filter { it in validKeys }.take(4)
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

        // Append newly installed apps cleanly to the last page (respecting widget-aware capacity)
        val newApps = installedApps.filter { it.key !in usedKeys }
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

    fun buildInitialPixelIosLayout(installedApps: List<AppInfo>): PersistedLayout {
        val dockPriorities = listOf(
            listOf("dialer", "phone", "contacts"),
            listOf("messaging", "whatsapp", "messages"),
            listOf("chrome", "firefox", "browser"),
            listOf("camera", "googlecamera", "photos")
        )
        val dockKeys = mutableListOf<String>()
        for (patterns in dockPriorities) {
            val found = installedApps.firstOrNull { app ->
                app.key !in dockKeys && patterns.any { p -> app.packageName.lowercase().contains(p) }
            }
            if (found != null) dockKeys.add(found.key)
        }
        if (dockKeys.size < 4) {
            for (app in installedApps) {
                if (dockKeys.size >= 4) break
                if (app.key !in dockKeys) dockKeys.add(app.key)
            }
        }

        val dockSet = dockKeys.toSet()
        val remaining = installedApps.filter { it.key !in dockSet }

        val essentialPatterns = listOf(
            "photos", "calendar", "maps", "clock", "deskclock",
            "youtube", "spotify", "gm", "whatsapp", "instagram",
            "vending", "settings", "keep", "calculator", "files", "weather"
        )
        val page0Candidates = mutableListOf<AppInfo>()
        for (pattern in essentialPatterns) {
            val match = remaining.firstOrNull { app ->
                app !in page0Candidates && app.packageName.lowercase().contains(pattern)
            }
            if (match != null) page0Candidates.add(match)
            if (page0Candidates.size >= 16) break
        }
        val rest = remaining.filter { it !in page0Candidates }

        // Page 0 has 1 Smart Stack widget -> 16 apps fit cleanly in 4 rows below it
        val page0Apps = (page0Candidates + rest.take((16 - page0Candidates.size).coerceAtLeast(0)))
        val afterPage0 = rest.drop((16 - page0Candidates.size).coerceAtLeast(0))

        val pages = mutableListOf<List<HomeItem>>()
        pages.add(page0Apps.map { HomeItem.AppSlot(id = UUID.randomUUID().toString(), appKey = it.key) })

        // Subsequent pages have 0 widgets -> 24 apps fit comfortably in 4x6 iOS grid
        afterPage0.chunked(24).forEach { chunk ->
            pages.add(chunk.map { HomeItem.AppSlot(id = UUID.randomUUID().toString(), appKey = it.key) })
        }

        val defaultWidgets = listOf(
            HomeWidgetItem(
                id = "widget_smart_stack_default",
                type = BuiltInWidgetType.SMART_STACK,
                size = WidgetSize.MEDIUM_4X2,
                pageIndex = 0
            )
        )

        return PersistedLayout(
            pages = pages,
            dockAppKeys = dockKeys,
            widgets = defaultWidgets,
            hiddenFromHomeKeys = emptyList(),
            recentLaunchedKeys = page0Apps.take(4).map { it.key },
            settings = LauncherSettings()
        )
    }
}
