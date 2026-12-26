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

    fun reconcileWithInstalledApps(layout: PersistedLayout, installedApps: List<AppInfo>): PersistedLayout {
        val validKeys = installedApps.map { it.key }.toSet()

        val cleanedDock = layout.dockAppKeys.filter { it in validKeys }.take(4)
        val usedKeys = LinkedHashSet<String>(cleanedDock)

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
                            validChildren.size == 1 -> HomeItem.AppSlot(id = item.id, appKey = validChildren.first())
                            else -> item.copy(appKeys = validChildren)
                        }
                    }
                }
            }
        }.filter { it.isNotEmpty() }.toMutableList()

        // Append newly installed apps cleanly to the last page (or a new page if full)
        val newApps = installedApps.filter { it.key !in usedKeys }
        if (newApps.isNotEmpty()) {
            val maxPerPage = layout.settings.columns * 5
            if (cleanedPages.isEmpty()) cleanedPages.add(emptyList())
            var currentPage = cleanedPages.removeAt(cleanedPages.lastIndex).toMutableList()
            for (app in newApps) {
                if (currentPage.size >= maxPerPage) {
                    cleanedPages.add(currentPage)
                    currentPage = mutableListOf()
                }
                currentPage.add(HomeItem.AppSlot(id = UUID.randomUUID().toString(), appKey = app.key))
            }
            cleanedPages.add(currentPage)
        }

        if (cleanedPages.isEmpty()) cleanedPages.add(emptyList())

        return layout.copy(
            pages = cleanedPages,
            dockAppKeys = cleanedDock,
            recentLaunchedKeys = layout.recentLaunchedKeys.filter { it in validKeys }
        )
    }

    fun buildInitialPixelIosLayout(installedApps: List<AppInfo>): PersistedLayout {
        // Pick iconic iOS dock apps from installed Pixel apps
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
        // Fill remaining dock slots if fewer than 4 matched
        if (dockKeys.size < 4) {
            for (app in installedApps) {
                if (dockKeys.size >= 4) break
                if (app.key !in dockKeys) dockKeys.add(app.key)
            }
        }

        val dockSet = dockKeys.toSet()
        val remaining = installedApps.filter { it.key !in dockSet }

        // Prioritize familiar Pixel/iOS essential apps on Page 0 below the Smart Stack widget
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
            if (page0Candidates.size >= 12) break
        }
        val rest = remaining.filter { it !in page0Candidates }

        val page0Apps = (page0Candidates + rest.take((12 - page0Candidates.size).coerceAtLeast(0)))
        val afterPage0 = rest.drop((12 - page0Candidates.size).coerceAtLeast(0))

        val pages = mutableListOf<List<HomeItem>>()
        pages.add(page0Apps.map { HomeItem.AppSlot(id = UUID.randomUUID().toString(), appKey = it.key) })

        // Paginate remaining apps into clean 16-app pages (4x4 comfortable spacing)
        afterPage0.chunked(16).forEach { chunk ->
            pages.add(chunk.map { HomeItem.AppSlot(id = UUID.randomUUID().toString(), appKey = it.key) })
        }

        // Default iOS 26 Liquid Glass Smart Stack widget at top of Page 0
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
            recentLaunchedKeys = page0Apps.take(4).map { it.key },
            settings = LauncherSettings()
        )
    }
}
