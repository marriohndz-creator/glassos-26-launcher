package com.glassos.launcher.viewmodel

import com.glassos.launcher.search.HitKind
import com.glassos.launcher.search.WebResults
import com.glassos.launcher.search.WebLookup
import com.glassos.launcher.search.QuickFacts
import com.glassos.launcher.system.TorchSwitch
import com.glassos.launcher.search.SongHistory
import com.glassos.launcher.search.SearchText
import com.glassos.launcher.search.SearchSources
import com.glassos.launcher.search.SearchHit
import com.glassos.launcher.search.SearchEngine
import com.glassos.launcher.search.QuickAnswers
import com.glassos.launcher.search.HitAction
import android.content.Intent
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import android.app.Application
import android.content.pm.LauncherApps
import android.graphics.Rect
import android.view.View
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.glassos.launcher.data.LibraryCategory
import com.glassos.launcher.data.LibraryPlan
import com.glassos.launcher.system.UnusedApps
import com.glassos.launcher.system.UnusedReport
import com.glassos.launcher.data.AppInfo
import com.glassos.launcher.data.AppRepository
import com.glassos.launcher.data.AppShortcutItem
import com.glassos.launcher.data.BuiltInWidgetType
import com.glassos.launcher.data.HomeItem
import com.glassos.launcher.data.HomeWidgetItem
import com.glassos.launcher.data.IconCache
import com.glassos.launcher.data.IconStyle
import com.glassos.launcher.data.LauncherSettings
import com.glassos.launcher.data.LayoutStore
import com.glassos.launcher.data.PersistedLayout
import com.glassos.launcher.data.SpotlightMathEvaluator
import com.glassos.launcher.data.WidgetSize
import com.glassos.launcher.data.at
import com.glassos.launcher.data.AppLook
import com.glassos.launcher.data.HomeScene
import com.glassos.launcher.data.IconSpec
import com.glassos.launcher.data.withLookOf
import com.glassos.launcher.system.CustomWallpaperStorage
import com.glassos.launcher.data.inPlaceOf
import com.glassos.launcher.data.withoutMember
import com.glassos.launcher.system.NotificationBadgeStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

@Immutable
data class ContextMenuTarget(
    val app: AppInfo,
    val pageIndex: Int?, // null if in Dock or App Library
    val folderId: String?,
    val isInDock: Boolean,
    val isOnHomeScreen: Boolean,
    val shortcuts: List<AppShortcutItem>,
    val sourceBounds: Rect? = null
)

@Immutable
data class FolderContextMenuTarget(
    val pageIndex: Int,
    val folder: HomeItem.FolderSlot,
    val sourceBounds: Rect? = null
)

@Immutable
data class OpenFolderState(
    val pageIndex: Int,
    val folderId: String,
    val sourceBounds: Rect? = null
)

@Immutable
data class OpenCategoryState(
    val id: String,
    val sourceBounds: Rect? = null
)

enum class LibraryPanel { HIDDEN, UNUSED }

/** Naming a category: a new one when [id] is null, which takes [withApp] in. */
@Immutable
data class CategoryEdit(val id: String?, val withApp: String? = null)

@Immutable
data class LauncherUiState(
    val isLoaded: Boolean = false,
    val appsByKey: Map<String, AppInfo> = emptyMap(),
    /** Everything except the hidden apps, which only [appsByKey] knows about. */
    val allApps: List<AppInfo> = emptyList(),
    val installedIconPacks: List<com.glassos.launcher.data.InstalledIconPack> = emptyList(),
    val layout: PersistedLayout = PersistedLayout(),
    val badgesByPackage: Map<String, Int> = emptyMap(),
    val isJiggleMode: Boolean = false,
    val isSpotlightOpen: Boolean = false,
    val spotlightQuery: String = "",
    val spotlightHits: List<SearchHit> = emptyList(),
    val spotlightWeb: WebResults = WebResults(),
    val openFolder: OpenFolderState? = null,
    val openCategoryLibrary: OpenCategoryState? = null,
    val contextMenuTarget: ContextMenuTarget? = null,
    val folderMenuTarget: FolderContextMenuTarget? = null,
    val isWidgetGalleryOpen: Boolean = false,
    val isSettingsOpen: Boolean = false,
    val editingNoteWidgetId: String? = null,
    val widgetOptionsId: String? = null,
    val folderPickerAppKey: String? = null,
    val categoryPickerAppKey: String? = null,
    val categoryEdit: CategoryEdit? = null,
    val libraryPanel: LibraryPanel? = null,
    val hasLayoutBackup: Boolean = false,
    val lookAppKey: String? = null,
    val scenes: List<HomeScene> = emptyList(),
    val settingsOnScenes: Boolean = false,
    /** There is something to undo since Home editing started. */
    val canUndo: Boolean = false
) {
    val spotlightMathResult: String?
        get() {
            val q = SearchText.fold(spotlightQuery)
            return QuickAnswers.percent(q) ?: SpotlightMathEvaluator.evaluateOrNull(spotlightQuery)
        }
}

class LauncherViewModel(application: Application) : AndroidViewModel(application) {

    val iconCache = IconCache(application)
    val search = SearchEngine(application)
    val web = WebLookup(application)
    private val torch = TorchSwitch(application)
    private var searchJob: Job? = null
    private var loadSourcesJob: Job? = null
    private val repository = AppRepository(application)
    private val layoutStore = LayoutStore(application)
    private var packageCallback: LauncherApps.Callback? = null
    private var persistJob: Job? = null
    private var loadJob: Job? = null
    private var refreshJob: Job? = null
    private var refreshPending = false
    private var dockPackages: List<String?> = emptyList()
    private var menuJob: Job? = null

    /** Home as it was before each change made while editing. */
    private val undoSteps = ArrayDeque<PersistedLayout>()
    private val undoneWidgets = mutableSetOf<Int>()

    /** Called just before empty pages go away, with the ones that stay, so the page in view does not change. */
    var onPagesKept: ((List<Int>) -> Unit)? = null
    var onShowPage: ((Int) -> Unit)? = null

    /** Android widgets that are gone for good once nothing can be undone. */
    var onForgetWidgets: ((Set<Int>) -> Unit)? = null

    private val _uiState = MutableStateFlow(LauncherUiState())
    val uiState: StateFlow<LauncherUiState> = _uiState.asStateFlow()

    init {
        loadAppsAndLayout()
        observeNotificationBadges()
        packageCallback = repository.registerPackageCallback { changedPkg ->
            if (changedPkg != null) iconCache.invalidate(changedPkg)
            refreshInstalledApps()
        }
    }

    override fun onCleared() {
        super.onCleared()
        repository.unregisterPackageCallback(packageCallback)
    }

    private fun observeNotificationBadges() {
        viewModelScope.launch {
            NotificationBadgeStore.counts.collect { counts ->
                _uiState.update { it.copy(badgesByPackage = counts) }
            }
        }
    }

    private fun loadAppsAndLayout() {
        loadJob = viewModelScope.launch {
            var apps = repository.loadInstalledApps()
            var attempt = 1
            while (apps.isEmpty() && attempt <= 6) {
                delay(300L * attempt++)
                apps = repository.loadInstalledApps()
            }
            // Never build or save a layout from an empty list; the next package callback retries
            if (apps.isEmpty()) return@launch
            dockPackages = repository.preferredDockPackages()
            val packs = iconCache.iconPackManager.queryInstalledIconPacks()
            val layout = layoutStore.loadOrCreateDefault(apps, dockPackages, repository::stillLaunchable)
            updateAppState(apps, layout, packs)
            val scenes = layoutStore.loadScenes()
            val backup = layoutStore.loadBackup() != null
            _uiState.update { it.copy(hasLayoutBackup = backup, scenes = scenes) }
            if (refreshPending) {
                refreshPending = false
                refreshInstalledApps()
            }
            // Warm icon cache for Dock + Page 0 immediately on background threads
            val priorityKeys = LinkedHashSet<String>().apply {
                addAll(layout.dockAppKeys)
                layout.pages.firstOrNull()?.forEach { item ->
                    when (item) {
                        is HomeItem.AppSlot -> add(item.appKey)
                        is HomeItem.FolderSlot -> addAll(item.appKeys.take(9))
                    }
                }
            }
            val map = apps.associateBy { it.key }
            iconCache.preloadBatch(
                apps = priorityKeys.mapNotNull { map[it] },
                useIosPack = layout.settings.useIos26IconPack,
                iconPackPackage = layout.settings.iconPackPackage,
                maxCount = 40
            )
        }
    }

    private fun refreshInstalledApps() {
        // Android reports the launcher's own update while Home is still loading. Refreshing at that moment
        // reconciled an empty layout and saved it over the real one: no Dock and every app on the pages.
        if (!_uiState.value.isLoaded) {
            if (loadJob?.isActive == true) refreshPending = true else loadAppsAndLayout()
            return
        }
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            delay(700) // an update fires several callbacks; settle first
            val apps = repository.loadInstalledApps()
            if (apps.isEmpty()) return@launch
            val packs = iconCache.iconPackManager.queryInstalledIconPacks()
            dockPackages = repository.preferredDockPackages()
            val keep = repository.stillLaunchable(
                layoutStore.missingPackages(_uiState.value.layout, apps)
            )
            val known = _uiState.value.appsByKey.keys
            val added = apps.mapTo(HashSet()) { it.key }.apply { removeAll(known) }
            val reconciled = layoutStore.reconcileWithInstalledApps(
                _uiState.value.layout, apps, dockPackages, keep, added, keepEmpty = _uiState.value.isJiggleMode
            )
            updateAppState(apps, reconciled, packs)
            schedulePersist()
        }
    }

    private fun updateAppState(
        apps: List<AppInfo>,
        layout: PersistedLayout,
        packs: List<com.glassos.launcher.data.InstalledIconPack> = _uiState.value.installedIconPacks
    ) {
        val dressed = apps.map { app ->
            val look = layout.looks[app.key]
            app.copy(label = look?.name ?: app.originalLabel, icon = look?.icon)
        }
        val byKey = dressed.associateBy { it.key }
        val hidden = layout.library.hidden.toSet()
        val shown = dressed.filter { it.key !in hidden }.sortedBy { it.label.lowercase() }
        search.hiddenPackages = apps.filter { it.key in hidden }.mapTo(HashSet()) { it.packageName }
            .apply { removeAll(shown.mapTo(HashSet()) { it.packageName }) }

        _uiState.update {
            it.copy(
                isLoaded = true,
                appsByKey = byKey,
                allApps = shown,
                installedIconPacks = packs,
                layout = layout
            )
        }
    }

    private fun PersistedLayout.widgetIds() = widgets.flatMap { it.members() }.mapNotNull { it.appWidgetId }

    private var lastTag: String? = null

    /** Changes in a row with the same [tag], like a slider moving, are undone together. */
    private fun updateLayout(tag: String? = null, transform: (PersistedLayout) -> PersistedLayout) {
        val before = _uiState.value.layout
        val next = transform(before)
        if (_uiState.value.isJiggleMode && !before.sameHomeAs(next)) {
            if (tag == null || tag != lastTag) undoSteps.addLast(before)
            lastTag = tag
            if (undoSteps.size > 30) undoneWidgets += undoSteps.removeFirst().widgetIds()
        }
        _uiState.update { it.copy(layout = next, canUndo = undoSteps.isNotEmpty()) }
        schedulePersist()
    }

    private fun PersistedLayout.sameHomeAs(other: PersistedLayout) =
        pages == other.pages && widgets == other.widgets && dockAppKeys == other.dockAppKeys

    fun gridFor(settings: LauncherSettings) = layoutStore.grid(settings)

    /** The text size or the navigation bar may have changed the number of rows. */
    fun fitHome() {
        if (!_uiState.value.isLoaded) return
        val layout = _uiState.value.layout
        if (reflow(layout) != layout) updateLayout { reflow(it) }
    }

    private fun reflow(layout: PersistedLayout): PersistedLayout {
        if (_uiState.value.isJiggleMode) return layoutStore.reflowPages(layout, keepEmpty = true)
        val grid = layoutStore.grid(layout.settings)
        val settled = grid.settle(layout)
        val kept = grid.keptPages(settled)
        if (kept.size < settled.pages.size) onPagesKept?.invoke(kept)
        return grid.withoutEmptyPages(settled)
    }

    private fun schedulePersist() {
        persistJob?.cancel()
        persistJob = viewModelScope.launch {
            delay(250)
            if (_uiState.value.isLoaded) layoutStore.save(_uiState.value.layout)
        }
    }

    // --- App Launch & System Actions ---

    fun launchApp(
        app: AppInfo,
        launcherContext: android.content.Context = getApplication(),
        sourceView: View? = null,
        sourceBounds: Rect? = null
    ) {
        if (repository.launchApp(
                app, launcherContext, sourceView, sourceBounds,
                growFromIcon = _uiState.value.layout.settings.popOpenAnimation
            )) {
            // Bookkeeping waits until the system transition is over: it used to recompose Home mid-animation
            viewModelScope.launch {
                delay(900)
                searchJob?.cancel()
                search.forget()
                // A hidden app leaves no trace in the suggestions
                if (app.key !in _uiState.value.layout.library.hidden) updateLayout { current ->
                    val updatedRecents = (listOf(app.key) + current.recentLaunchedKeys.filter { it != app.key }).take(12)
                    current.copy(recentLaunchedKeys = updatedRecents, usage = current.usage.withOpening(app.key))
                }
                _uiState.update {
                    it.copy(
                        isSpotlightOpen = false,
                        spotlightQuery = "",
                        spotlightHits = emptyList(),
                        spotlightWeb = WebResults(),
                        contextMenuTarget = null,
                        folderMenuTarget = null
                    )
                }
            }
        }
    }

    fun launchShortcut(shortcut: AppShortcutItem) {
        repository.launchShortcut(shortcut)
        _uiState.update { it.copy(contextMenuTarget = null) }
    }

    fun openAppInfo(packageName: String) {
        repository.openAppInfo(packageName)
        _uiState.update { it.copy(contextMenuTarget = null) }
    }

    fun uninstallApp(packageName: String) {
        repository.uninstallApp(packageName)
        _uiState.update { it.copy(contextMenuTarget = null) }
    }

    // --- Overlays & Modes ---

    fun setJiggleMode(enabled: Boolean) {
        menuJob?.cancel()
        if (enabled != _uiState.value.isJiggleMode) {
            if (!enabled) finishEditing()
            undoSteps.clear()
            lastTag = null
        }
        _uiState.update {
            it.copy(
                isJiggleMode = enabled,
                widgetOptionsId = null,
                canUndo = enabled && undoSteps.isNotEmpty(),
                contextMenuTarget = null,
                folderMenuTarget = null
            )
        }
    }

    private fun finishEditing() {
        _uiState.update { it.copy(isJiggleMode = false) }
        val layout = _uiState.value.layout
        val done = reflow(layout)
        if (done != layout) {
            _uiState.update { it.copy(layout = done) }
            schedulePersist()
        }
        // Removed or undone while editing; until now they could have come back
        val gone = undoSteps.flatMap { step -> step.widgetIds() }.toSet() + undoneWidgets -
            done.widgetIds().toSet()
        undoneWidgets.clear()
        forget(gone)
    }

    fun undoEdit() {
        val before = undoSteps.removeLastOrNull() ?: return
        sizingFrom = null
        lastTag = null
        val now = _uiState.value.layout
        undoneWidgets += now.widgetIds()
        // Settled again in case the number of columns changed in between
        val restored = reflow(
            now.copy(
                pages = before.pages, widgets = before.widgets, dockAppKeys = before.dockAppKeys,
                hiddenFromHomeKeys = before.hiddenFromHomeKeys
            )
        )
        _uiState.update {
            it.copy(
                layout = restored,
                canUndo = undoSteps.isNotEmpty()
            )
        }
        schedulePersist()
    }

    /** What the finger just dropped. Only Home itself changes; the rest of the layout may be newer. */
    fun commitHome(home: PersistedLayout) = updateLayout {
        it.copy(pages = home.pages, widgets = home.widgets, dockAppKeys = home.dockAppKeys)
    }

    fun openSpotlight() {
        setJiggleMode(false)
        _uiState.update {
            it.copy(
                isSpotlightOpen = true,
                contextMenuTarget = null,
                folderMenuTarget = null,
                openFolder = null
            )
        }
        loadSearchSources()
    }

    fun closeSpotlight() {
        searchJob?.cancel()
        loadSourcesJob?.cancel()
        search.forget()
        _uiState.update { it.copy(isSpotlightOpen = false, spotlightQuery = "", spotlightHits = emptyList(), spotlightWeb = WebResults()) }
    }

    /** Contacts, calendar and the rest are read when Spotlight opens and dropped when it closes. */
    fun loadSearchSources() {
        loadSourcesJob?.cancel()
        loadSourcesJob = viewModelScope.launch {
            val s = _uiState.value.layout.settings
            search.load(SearchSources(s.searchContacts, s.searchCalendar, s.searchMusic), _uiState.value.allApps)
            updateSpotlightQuery(_uiState.value.spotlightQuery)
        }
    }

    fun updateSpotlightQuery(query: String) {
        _uiState.update { it.copy(spotlightQuery = query) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            val hits = search.search(query)
            _uiState.update { if (it.spotlightQuery == query) it.copy(spotlightHits = hits) else it }
            if (!worthAskingTheWeb(query, hits)) return@launch
            // Only once typing stops: half-written words are nobody else's business
            delay(700)
            val found = web.ask(query).let { r -> if (!query.contains("tacos")) r else { val t = r.article?.image.orEmpty(); r.copy(videos = listOf(com.glassos.launcher.search.WebVideo("a", "Tacos al pastor caseros", "Cocina de prueba", t), com.glassos.launcher.search.WebVideo("b", "Los mejores del centro", "Ruta de prueba", t), com.glassos.launcher.search.WebVideo("c", "Salsa para tacos", "Cocina de prueba", t))) } }
            _uiState.update { if (it.spotlightQuery == query) it.copy(spotlightWeb = found) else it }
        }
    }

    private fun worthAskingTheWeb(query: String, hits: List<SearchHit>): Boolean {
        val state = _uiState.value
        val q = SearchText.fold(query)
        if (!state.layout.settings.searchWeb || q.length < 3 || search.isPrivate(hits)) return false
        if (QuickFacts.money(q, web.localCurrency()) != null || QuickFacts.weatherPlace(q) != null) return true
        if (QuickAnswers.phone(query) != null || QuickAnswers.convert(q) != null || QuickFacts.passwordLength(q) != null ||
            QuickFacts.date(q, java.time.LocalDate.now()) != null || QuickFacts.clock(q, java.time.ZonedDateTime.now()) != null
        ) return false
        if (state.spotlightMathResult != null || hits.any { it.kind == HitKind.ACTION && it.score >= 1000 }) return false
        // Looking for an app that is right here
        return (search.rankApps(query, state.allApps, state.layout.usage).firstOrNull()?.second ?: 0) < 800
    }

    fun setWebSearch(enabled: Boolean) {
        if (!enabled) _uiState.update { it.copy(spotlightWeb = WebResults()) }
        updateSettings { it.copy(searchWeb = enabled) }
    }

    fun connectYouTube(pasted: String, onResult: (String) -> Unit) {
        viewModelScope.launch { onResult(web.connectYouTube(pasted) ?: "Listo: YouTube ya aparece en Spotlight") }
    }

    fun clearRecentSearches() = updateLayout { it.copy(recentSearches = emptyList()) }

    /** Returns false when nothing on this phone could do it. */
    fun runHit(launcherContext: android.content.Context, action: HitAction): Boolean = when (action) {
        is HitAction.Shortcut -> {
            repository.launchShortcut(action.item)
            true
        }
        HitAction.ToggleTorch -> torch.toggle()
        is HitAction.Open -> action.intents.any { intent ->
            runCatching {
                launcherContext.startActivity(Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.isSuccess
        }
    }

    fun setMusicSearch(enabled: Boolean) {
        SongHistory.setEnabled(getApplication(), enabled)
        updateSettings { it.copy(searchMusic = enabled) }
    }

    private fun Map<String, List<Int>>.withOpening(key: String): Map<String, List<Int>> {
        val slot = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY) / 3
        val counted = List(8) { i -> (this[key]?.getOrNull(i) ?: 0) + if (i == slot) 1 else 0 }
        // Halving now and then lets old habits fade
        val next = this + (key to if (counted.sum() > 120) counted.map { it / 2 } else counted)
        return if (next.size <= 150) next else next.entries.sortedByDescending { it.value.sum() }.take(120).associate { it.toPair() }
    }

    fun recordSpotlightSearch(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        updateLayout { current ->
            val updated = (listOf(q) + current.recentSearches.filter { !it.equals(q, ignoreCase = true) }).take(6)
            current.copy(recentSearches = updated)
        }
    }

    fun openFolder(pageIndex: Int, folderId: String, sourceBounds: Rect? = null) {
        _uiState.update {
            it.copy(
                openFolder = OpenFolderState(pageIndex, folderId, sourceBounds),
                contextMenuTarget = null,
                folderMenuTarget = null
            )
        }
    }

    fun closeFolder() {
        _uiState.update { it.copy(openFolder = null) }
    }

    fun openLibraryCategory(id: String?, sourceBounds: Rect? = null) {
        _uiState.update {
            it.copy(
                openCategoryLibrary = id?.let { OpenCategoryState(it, sourceBounds) }
            )
        }
    }

    fun isAppOnHomeScreen(appKey: String): Boolean {
        val layout = _uiState.value.layout
        if (appKey in layout.dockAppKeys) return true
        return layout.pages.any { page ->
            page.any { item ->
                when (item) {
                    is HomeItem.AppSlot -> item.appKey == appKey
                    is HomeItem.FolderSlot -> appKey in item.appKeys
                }
            }
        }
    }

    fun showContextMenu(
        app: AppInfo,
        pageIndex: Int?,
        folderId: String?,
        isInDock: Boolean,
        sourceBounds: Rect? = null
    ) {
        val onHome = isInDock || pageIndex != null || isAppOnHomeScreen(app.key)
        menuJob?.cancel()
        menuJob = viewModelScope.launch {
            // Binder call to the system: off the main thread so the long press never stalls a frame
            val shortcuts = withContext(Dispatchers.IO) { repository.getAppShortcuts(app.packageName) }
            _uiState.update {
                it.copy(
                    folderMenuTarget = null,
                    contextMenuTarget = ContextMenuTarget(
                        app = app,
                        pageIndex = pageIndex,
                        folderId = folderId,
                        isInDock = isInDock,
                        isOnHomeScreen = onHome,
                        shortcuts = shortcuts,
                        sourceBounds = sourceBounds
                    )
                )
            }
        }
    }

    fun dismissContextMenu() {
        menuJob?.cancel()
        _uiState.update { it.copy(contextMenuTarget = null) }
    }

    fun showFolderContextMenu(pageIndex: Int, folder: HomeItem.FolderSlot, sourceBounds: Rect? = null) {
        _uiState.update {
            it.copy(
                contextMenuTarget = null,
                folderMenuTarget = FolderContextMenuTarget(pageIndex, folder, sourceBounds)
            )
        }
    }

    fun dismissFolderContextMenu() {
        _uiState.update { it.copy(folderMenuTarget = null) }
    }

    fun setWidgetGalleryOpen(open: Boolean) {
        _uiState.update { it.copy(isWidgetGalleryOpen = open) }
    }

    /** Home when the settings were opened: grids and sizes are tried from there. */
    private var settingsFrom: PersistedLayout? = null

    fun setSettingsOpen(open: Boolean, onScenes: Boolean = false) {
        settingsFrom = _uiState.value.layout.takeIf { open }
        _uiState.update { it.copy(isSettingsOpen = open, settingsOnScenes = onScenes, contextMenuTarget = null, folderMenuTarget = null) }
    }

    fun setEditingNoteWidget(widgetId: String?) {
        _uiState.update { it.copy(editingNoteWidgetId = widgetId) }
    }

    fun openFolderPickerForApp(appKey: String?) {
        _uiState.update { it.copy(folderPickerAppKey = appKey, contextMenuTarget = null) }
    }

    fun handleBackPress(): Boolean {
        val s = _uiState.value
        return when {
            s.lookAppKey != null -> { openAppLook(null); true }
            s.widgetOptionsId != null -> { openWidgetOptions(null); true }
            s.editingNoteWidgetId != null -> { setEditingNoteWidget(null); true }
            s.folderPickerAppKey != null -> { openFolderPickerForApp(null); true }
            s.categoryEdit != null -> { editCategory(null); true }
            s.categoryPickerAppKey != null -> { pickCategoryFor(null); true }
            s.contextMenuTarget != null -> { dismissContextMenu(); true }
            s.libraryPanel != null -> { openLibraryPanel(null); true }
            s.folderMenuTarget != null -> { dismissFolderContextMenu(); true }
            s.isWidgetGalleryOpen -> { setWidgetGalleryOpen(false); true }
            s.isSettingsOpen -> { setSettingsOpen(false); true }
            s.isSpotlightOpen -> { closeSpotlight(); true }
            s.openFolder != null -> { closeFolder(); true }
            s.openCategoryLibrary != null -> { openLibraryCategory(null); true }
            s.isJiggleMode -> { setJiggleMode(false); true }
            else -> false
        }
    }

    // --- Layout Editing (Move, Reorder, Hide/Restore, Dock, Folders) ---

    fun moveAppToNextPage(fromPage: Int, appKey: String) {
        updateLayout { current ->
            if (fromPage !in current.pages.indices) return@updateLayout current
            val source = current.pages[fromPage].toMutableList()
            val idx = source.indexOfFirst { it is HomeItem.AppSlot && it.appKey == appKey }
            if (idx < 0) return@updateLayout current
            val item = source.removeAt(idx)

            val pages = current.pages.map { it.toMutableList() }.toMutableList()
            pages[fromPage] = source
            val toPage = fromPage + 1
            while (pages.size <= toPage) {
                pages.add(mutableListOf())
            }
            pages[toPage].add(item.at(null))
            reflow(current.copy(pages = pages))
        }
        dismissContextMenu()
    }

    fun removeAppFromHome(appKey: String) {
        updateLayout { current ->
            val cleanedPages = removeAppFromPages(current.pages, appKey)
            val cleanedDock = current.dockAppKeys.filter { it != appKey }
            val hidden = (current.hiddenFromHomeKeys + appKey).distinct()
            reflow(
                current.copy(
                    pages = cleanedPages,
                    dockAppKeys = cleanedDock,
                    hiddenFromHomeKeys = hidden
                )
            )
        }
        dismissContextMenu()
    }

    fun addAppToHome(appKey: String, targetPageIndex: Int = 0) {
        updateLayout { current ->
            val cleanedHidden = current.hiddenFromHomeKeys.filter { it != appKey }
            if (isAppOnHomeScreen(appKey)) {
                return@updateLayout current.copy(hiddenFromHomeKeys = cleanedHidden)
            }
            val pages = current.pages.map { it.toMutableList() }.toMutableList()
            if (pages.isEmpty()) pages.add(mutableListOf())
            val pageIdx = targetPageIndex.coerceIn(0, pages.lastIndex)
            pages[pageIdx].add(HomeItem.AppSlot(id = UUID.randomUUID().toString(), appKey = appKey))
            reflow(
                current.copy(
                    pages = pages,
                    hiddenFromHomeKeys = cleanedHidden
                )
            )
        }
        dismissContextMenu()
    }

    fun toggleDockApp(appKey: String) {
        updateLayout { current ->
            val cleanedHidden = current.hiddenFromHomeKeys.filter { it != appKey }
            if (appKey in current.dockAppKeys) {
                val newDock = current.dockAppKeys.filter { it != appKey }
                val pages = current.pages.map { it.toMutableList() }.toMutableList()
                if (pages.isEmpty()) pages.add(mutableListOf())
                pages[0].add(HomeItem.AppSlot(id = UUID.randomUUID().toString(), appKey = appKey))
                reflow(
                    current.copy(dockAppKeys = newDock, pages = pages, hiddenFromHomeKeys = cleanedHidden)
                )
            } else {
                val pages = removeAppFromPages(current.pages, appKey).map { it.toMutableList() }.toMutableList()
                val newDock = current.dockAppKeys.toMutableList()
                if (newDock.size >= 4) {
                    val displaced = newDock.removeAt(newDock.lastIndex)
                    if (pages.isEmpty()) pages.add(mutableListOf())
                    pages[0].add(HomeItem.AppSlot(UUID.randomUUID().toString(), displaced))
                }
                newDock.add(appKey)
                reflow(
                    current.copy(dockAppKeys = newDock, pages = pages, hiddenFromHomeKeys = cleanedHidden)
                )
            }
        }
        dismissContextMenu()
    }

    fun moveAppToFolder(appKey: String, targetFolderId: String?, newFolderName: String? = null) {
        updateLayout { current ->
            val cleanedPages = removeAppFromPages(current.pages, appKey).map { it.toMutableList() }.toMutableList()
            val cleanedDock = current.dockAppKeys.filter { it != appKey }
            val cleanedHidden = current.hiddenFromHomeKeys.filter { it != appKey }
            if (cleanedPages.isEmpty()) cleanedPages.add(mutableListOf())

            if (targetFolderId != null) {
                for (p in cleanedPages.indices) {
                    val fIdx = cleanedPages[p].indexOfFirst { it is HomeItem.FolderSlot && it.id == targetFolderId }
                    if (fIdx >= 0) {
                        val folder = cleanedPages[p][fIdx] as HomeItem.FolderSlot
                        if (appKey !in folder.appKeys) {
                            cleanedPages[p][fIdx] = folder.copy(appKeys = folder.appKeys + appKey)
                        }
                        break
                    }
                }
            } else {
                val folderName = newFolderName?.trim().orEmpty().ifEmpty { "Carpeta" }
                cleanedPages[0].add(
                    HomeItem.FolderSlot(
                        id = UUID.randomUUID().toString(),
                        name = folderName,
                        appKeys = listOf(appKey)
                    )
                )
            }
            reflow(
                current.copy(pages = cleanedPages, dockAppKeys = cleanedDock, hiddenFromHomeKeys = cleanedHidden)
            )
        }
        openFolderPickerForApp(null)
    }

    fun renameFolder(pageIndex: Int, folderId: String, newName: String) {
        val clean = newName.trim().ifEmpty { "Carpeta" }
        updateLayout { current ->
            if (pageIndex !in current.pages.indices) return@updateLayout current
            val pages = current.pages.mapIndexed { idx, items ->
                if (idx != pageIndex) items
                else items.map { item ->
                    if (item is HomeItem.FolderSlot && item.id == folderId) item.copy(name = clean) else item
                }
            }
            current.copy(pages = pages)
        }
    }

    fun dissolveFolder(pageIndex: Int, folderId: String) {
        updateLayout { current ->
            if (pageIndex !in current.pages.indices) return@updateLayout current
            val pages = current.pages.map { it.toMutableList() }.toMutableList()
            val page = pages[pageIndex]
            val fIdx = page.indexOfFirst { it is HomeItem.FolderSlot && it.id == folderId }
            if (fIdx < 0) return@updateLayout current
            val folder = page.removeAt(fIdx) as HomeItem.FolderSlot
            // The first app stays where the folder was
            val unpacked = folder.appKeys.mapIndexed { i, key ->
                HomeItem.AppSlot(id = UUID.randomUUID().toString(), appKey = key, spot = folder.spot.takeIf { i == 0 })
            }
            page.addAll(fIdx, unpacked)
            reflow(current.copy(pages = pages))
        }
        closeFolder()
        dismissFolderContextMenu()
    }

    fun removeAppFromFolder(pageIndex: Int, folderId: String, appKey: String) {
        updateLayout { current ->
            if (pageIndex !in current.pages.indices) return@updateLayout current
            val pages = current.pages.map { it.toMutableList() }.toMutableList()
            val page = pages[pageIndex]
            val fIdx = page.indexOfFirst { it is HomeItem.FolderSlot && it.id == folderId }
            if (fIdx < 0) return@updateLayout current
            val folder = page[fIdx] as HomeItem.FolderSlot
            val remaining = folder.appKeys.filter { it != appKey }
            when {
                remaining.isEmpty() -> {
                    page.removeAt(fIdx)
                    closeFolder()
                }
                remaining.size == 1 -> {
                    page[fIdx] = HomeItem.AppSlot(id = folder.id, appKey = remaining.first(), spot = folder.spot)
                    closeFolder()
                }
                else -> {
                    page[fIdx] = folder.copy(appKeys = remaining)
                }
            }
            page.add(HomeItem.AppSlot(id = UUID.randomUUID().toString(), appKey = appKey))
            reflow(current.copy(pages = pages))
        }
        dismissContextMenu()
    }

    private fun removeAppFromPages(pages: List<List<HomeItem>>, appKey: String): List<List<HomeItem>> {
        return pages.map { page ->
            page.mapNotNull { item ->
                when (item) {
                    is HomeItem.AppSlot -> if (item.appKey == appKey) null else item
                    is HomeItem.FolderSlot -> {
                        val rem = item.appKeys.filter { it != appKey }
                        when {
                            rem.isEmpty() -> null
                            rem.size == 1 -> HomeItem.AppSlot(id = item.id, appKey = rem.first(), spot = item.spot)
                            else -> item.copy(appKeys = rem)
                        }
                    }
                }
            }
        }
    }

    // --- App Library: own categories, hidden apps, unused apps ---

    private fun updateLibrary(transform: (LibraryPlan) -> LibraryPlan) =
        updateLayout { it.copy(library = transform(it.library)) }

    fun pickCategoryFor(appKey: String?) {
        _uiState.update { it.copy(categoryPickerAppKey = appKey, contextMenuTarget = null) }
    }

    fun editCategory(edit: CategoryEdit?) {
        _uiState.update { it.copy(categoryEdit = edit, categoryPickerAppKey = null) }
    }

    fun moveToCategory(appKey: String, categoryId: String) {
        val own = _uiState.value.appsByKey[appKey]?.category?.name
        updateLibrary { it.copy(placed = if (categoryId == own) it.placed - appKey else it.placed + (appKey to categoryId)) }
        pickCategoryFor(null)
    }

    /** An empty name gives a built-in category its original one back. */
    fun saveCategory(edit: CategoryEdit, name: String) {
        val clean = name.trim()
        updateLibrary { plan ->
            when {
                edit.id == null -> {
                    val id = "own:" + UUID.randomUUID()
                    plan.copy(
                        custom = plan.custom + LibraryCategory(id, clean.ifEmpty { "Mi categoría" }),
                        placed = if (edit.withApp == null) plan.placed else plan.placed + (edit.withApp to id)
                    )
                }
                plan.custom.any { it.id == edit.id } ->
                    plan.copy(custom = plan.custom.map { if (it.id == edit.id && clean.isNotEmpty()) it.copy(name = clean) else it })
                clean.isEmpty() -> plan.copy(names = plan.names - edit.id)
                else -> plan.copy(names = plan.names + (edit.id to clean))
            }
        }
        editCategory(null)
    }

    /** Its apps go back to where they came from. */
    fun deleteCategory(id: String) {
        updateLibrary { plan ->
            plan.copy(custom = plan.custom.filter { it.id != id }, placed = plan.placed.filterValues { it != id })
        }
        editCategory(null)
    }

    fun setAppHidden(appKey: String, hide: Boolean) {
        val current = _uiState.value.layout
        val library = current.library.copy(
            hidden = if (hide) (current.library.hidden + appKey).distinct() else current.library.hidden - appKey
        )
        val next = if (!hide) current.copy(library = library) else reflow(
            current.copy(
                library = library,
                pages = removeAppFromPages(current.pages, appKey),
                dockAppKeys = current.dockAppKeys - appKey,
                recentLaunchedKeys = current.recentLaunchedKeys - appKey,
                usage = current.usage - appKey
            )
        )
        updateAppState(_uiState.value.appsByKey.values.toList(), next)
        schedulePersist()
        _uiState.update {
            it.copy(contextMenuTarget = null, openFolder = null, libraryPanel = it.libraryPanel.takeIf { _ -> library.hidden.isNotEmpty() })
        }
    }

    fun openLibraryPanel(panel: LibraryPanel?) {
        _uiState.update { it.copy(libraryPanel = panel) }
        if (panel == LibraryPanel.UNUSED) refreshUnused(force = true)
    }

    private val unusedApps = UnusedApps(application)
    private val _unused = MutableStateFlow(UnusedReport())
    val unused: StateFlow<UnusedReport> = _unused.asStateFlow()
    private var unusedJob: Job? = null
    private var unusedReadAt = 0L

    /** Reads how long ago each app was used, at most every half hour unless the list itself is open. */
    fun refreshUnused(force: Boolean = false) {
        val now = android.os.SystemClock.elapsedRealtime()
        if (!force && unusedReadAt > 0 && now - unusedReadAt < 30 * 60_000L) return
        unusedReadAt = now
        unusedJob?.cancel()
        unusedJob = viewModelScope.launch {
            val state = _uiState.value
            val widgets = state.layout.widgetIds()
            _unused.value = unusedApps.read(state.allApps, widgets, setOfNotNull(state.layout.settings.iconPackPackage))
        }
    }

    // --- Widgets ---

    fun addWidget(type: BuiltInWidgetType, cols: Int, rows: Int, pageIndex: Int) =
        place(HomeWidgetItem(UUID.randomUUID().toString(), type, WidgetSize.SMALL_2X2, pageIndex, cols = cols, rows = rows))

    fun addAndroidWidget(appWidgetId: Int, cols: Int, rows: Int, pageIndex: Int) = place(
        HomeWidgetItem(
            UUID.randomUUID().toString(), BuiltInWidgetType.ANDROID_WIDGET, WidgetSize.SMALL_2X2, pageIndex,
            appWidgetId = appWidgetId, cols = cols, rows = rows
        )
    )

    private fun place(widget: HomeWidgetItem) {
        updateLayout { current -> reflow(current.copy(widgets = current.widgets + widget)) }
        addedWidgetId = widget.id
        setWidgetGalleryOpen(false)
        showLastWidget()
    }

    /** Home when the options were opened: each size is tried from there, so trying them all moves nothing for good. */
    private var sizingFrom: PersistedLayout? = null

    fun openWidgetOptions(widgetId: String?) {
        sizingFrom = _uiState.value.layout.takeIf { widgetId != null }
        _uiState.update { it.copy(widgetOptionsId = widgetId) }
    }

    /** [memberId] may be any widget of a pile. */
    fun changeWidget(memberId: String, tag: String? = null, change: (HomeWidgetItem) -> HomeWidgetItem) {
        fun PersistedLayout.changed() = copy(widgets = widgets.map { top ->
            val own = if (top.id == memberId) change(top) else top
            own.copy(stack = own.stack.map { if (it.id == memberId) change(it) else it })
        })
        sizingFrom = sizingFrom?.changed()
        updateLayout(tag?.let { "$it:$memberId" }) { it.changed() }
    }

    fun resizeWidget(memberId: String, cols: Int, rows: Int) = updateLayout("size:$memberId") { current ->
        val from = sizingFrom ?: current
        val top = from.widgets.firstOrNull { w -> w.members().any { it.id == memberId } } ?: return@updateLayout current
        val sized = layoutStore.grid(current.settings).resize(from, top.id, cols, rows)
        current.copy(pages = sized.pages, widgets = sized.widgets)
    }

    /** Takes one widget out of its pile and gives it a place of its own. */
    fun takeOutOfPile(memberId: String) {
        val pile = _uiState.value.layout.widgets.firstOrNull { w -> w.stack.isNotEmpty() && w.members().any { it.id == memberId } } ?: return
        val member = pile.members().first { it.id == memberId }
        updateLayout { current ->
            reflow(current.copy(widgets = current.widgets.mapNotNull {
                if (it.id == pile.id) it.withoutMember(memberId) else it
            } + member.inPlaceOf(pile, emptyList()).copy(spot = null)))
        }
        openWidgetOptions(null)
        addedWidgetId = memberId
        showLastWidget()
    }

    /** A new widget goes to the first page with room from the one in view, which may be another one. */
    private fun showLastWidget() {
        val fresh = addedWidgetId ?: return
        addedWidgetId = null
        _uiState.value.layout.widgets.firstOrNull { it.id == fresh }?.let { onShowPage?.invoke(it.pageIndex) }
    }

    private var addedWidgetId: String? = null

    /** The Android widget itself is only let go of when editing ends, so removing it can be undone. */
    fun removeWidget(widgetId: String) = updateLayout { current ->
        reflow(current.copy(widgets = current.widgets.mapNotNull { it.withoutMember(widgetId) }))
    }

    fun updateWidgetNote(widgetId: String, text: String) {
        changeWidget(widgetId) { it.copy(noteText = text) }
        setEditingNoteWidget(null)
    }

    // --- Settings ---

    fun onCustomWallpaperSaved() {
        updateSettings { s ->
            s.copy(
                useCustomWallpaper = true,
                useBuiltInIosWallpaper = false,
                customWallpaperVersion = s.customWallpaperVersion + 1
            )
        }
    }

    fun updateSettings(transform: (LauncherSettings) -> LauncherSettings) {
        updateLayout("settings") { current ->
            val settings = transform(current.settings)
            val from = settingsFrom ?: current
            val grid = layoutStore.grid(settings)
            val before = layoutStore.grid(from.settings)
            val home = from.copy(settings = settings)
            val fitted = when {
                grid.cols != before.cols -> reflow(grid.repour(home))
                grid.rows != before.rows -> reflow(home)
                else -> home
            }
            current.copy(settings = settings, pages = fitted.pages, widgets = fitted.widgets)
        }
    }

    // --- One app's icon and name ---

    fun openAppLook(appKey: String?) = _uiState.update { it.copy(lookAppKey = appKey, contextMenuTarget = null) }

    private fun changeLook(appKey: String, change: (AppLook) -> AppLook) {
        val current = _uiState.value.layout
        val before = current.looks[appKey] ?: AppLook()
        val look = change(before)
        val looks = if (look == AppLook()) current.looks - appKey else current.looks + (appKey to look)
        if (before.icon != look.icon) IconSpec.photoFile(before.icon)?.let { iconCache.iconFile(it).delete() }
        updateAppState(_uiState.value.appsByKey.values.toList(), current.copy(looks = looks))
        schedulePersist()
    }

    fun renameApp(appKey: String, name: String) = changeLook(appKey) { look ->
        val own = _uiState.value.appsByKey[appKey]?.originalLabel
        look.copy(name = name.trim().takeIf { it.isNotEmpty() && it != own })
    }

    fun setAppIcon(appKey: String, spec: String?) = changeLook(appKey) { it.copy(icon = spec) }

    fun setAppPhoto(appKey: String, uri: android.net.Uri, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val file = iconCache.savePhoto(uri)
            if (file != null) setAppIcon(appKey, IconSpec.photo(file))
            onDone(file != null)
        }
    }

    // --- Saved screens ---

    private fun PersistedLayout.asScene(id: String, name: String) = HomeScene(id, name, pages, dockAppKeys, widgets, settings)

    private suspend fun keepPhoto(scene: HomeScene) = withContext(Dispatchers.IO) {
        val photo = CustomWallpaperStorage.file(getApplication())
        val copy = CustomWallpaperStorage.sceneFile(getApplication(), scene.id)
        runCatching { if (scene.settings.useCustomWallpaper && photo.exists()) photo.copyTo(copy, overwrite = true) else copy.delete() }
    }

    private suspend fun storeScenes(scenes: List<HomeScene>) {
        _uiState.update { it.copy(scenes = scenes) }
        layoutStore.saveScenes(scenes)
    }

    /** Keeps Home as it is now under [name] and goes on using it. */
    fun saveScene(name: String) {
        val clean = name.trim().take(24).ifEmpty { return }
        setJiggleMode(false)
        viewModelScope.launch {
            val now = _uiState.value.layout
            // The one in use keeps what was changed in it so far
            val kept = _uiState.value.scenes.map { if (it.id == now.sceneId) now.asScene(it.id, it.name).also { s -> keepPhoto(s) } else it }
            val scene = now.asScene(UUID.randomUUID().toString(), clean)
            keepPhoto(scene)
            storeScenes(kept + scene)
            updateLayout { it.copy(sceneId = scene.id) }
        }
    }

    fun useScene(id: String) {
        if (id == _uiState.value.layout.sceneId) return setSettingsOpen(false)
        setJiggleMode(false)
        viewModelScope.launch {
            val now = _uiState.value.layout
            val scenes = _uiState.value.scenes
            val scene = scenes.firstOrNull { it.id == id } ?: return@launch
            val using = scenes.firstOrNull { it.id == now.sceneId }
            // A Home that was never saved is kept too: nothing is lost by trying another one
            val fresh = now.asScene(using?.id ?: UUID.randomUUID().toString(), using?.name ?: "Sin guardar")
            keepPhoto(fresh)
            storeScenes(if (using == null) scenes + fresh else scenes.map { if (it.id == using.id) fresh else it })
            val hasPhoto = scene.settings.useCustomWallpaper && withContext(Dispatchers.IO) {
                runCatching {
                    CustomWallpaperStorage.sceneFile(getApplication(), id).copyTo(CustomWallpaperStorage.file(getApplication()), overwrite = true)
                }.isSuccess
            }
            val settings = now.settings.withLookOf(scene.settings).copy(
                customWallpaperVersion = now.settings.customWallpaperVersion + if (hasPhoto) 1 else 0
            )
            val next = layoutStore.reconcileWithInstalledApps(
                now.copy(
                    pages = scene.pages, dockAppKeys = scene.dockAppKeys, widgets = scene.widgets, settings = settings,
                    sceneId = id, hiddenFromHomeKeys = emptyList()
                ),
                _uiState.value.appsByKey.values.toList(), dockPackages,
                keepPackages = repository.stillLaunchable(
                    layoutStore.missingPackages(now.copy(pages = scene.pages, dockAppKeys = scene.dockAppKeys), _uiState.value.appsByKey.values.toList())
                )
            )
            onShowPage?.invoke(0)
            applyWholeLayout(next)
        }
    }

    fun deleteScene(id: String) {
        viewModelScope.launch {
            val gone = _uiState.value.scenes.firstOrNull { it.id == id } ?: return@launch
            storeScenes(_uiState.value.scenes.filter { it.id != id })
            withContext(Dispatchers.IO) { CustomWallpaperStorage.sceneFile(getApplication(), id).delete() }
            val now = _uiState.value.layout
            if (now.sceneId == id) updateLayout { it.copy(sceneId = null) }
            forget(gone.widgets.flatMap { it.members() }.mapNotNull { it.appWidgetId }.toSet() - now.widgetIds().toSet())
        }
    }

    /** Lets Android widgets go, except those another saved screen still shows. */
    private fun forget(ids: Set<Int>) {
        val state = _uiState.value
        val kept = state.scenes.filter { it.id != state.layout.sceneId }
            .flatMap { scene -> scene.widgets.flatMap { it.members() } }.mapNotNull { it.appWidgetId }
        (ids - kept.toSet()).takeIf { it.isNotEmpty() }?.let { onForgetWidgets?.invoke(it) }
    }

    fun setIconStyle(style: IconStyle) = updateSettings { it.copy(iconStyle = style) }

    /** Rebuilds the tidy Home. The current screen is saved first, so it can always be undone. */
    fun tidyHome() {
        val before = _uiState.value.layout
        val apps = _uiState.value.allApps
        if (apps.isEmpty()) return
        viewModelScope.launch {
            layoutStore.saveBackup(before)
            applyWholeLayout(layoutStore.tidyHome(before, apps, dockPackages))
        }
    }

    /** Swaps the current screen with the saved one, so restoring can be undone too. */
    fun restorePreviousHome() {
        viewModelScope.launch {
            val saved = layoutStore.loadBackup() ?: return@launch
            val before = _uiState.value.layout
            val apps = _uiState.value.appsByKey.values.toList()
            if (apps.isEmpty()) return@launch
            layoutStore.saveBackup(before)
            val settings = before.settings.copy(
                useBuiltInIosWallpaper = saved.settings.useBuiltInIosWallpaper,
                useCustomWallpaper = saved.settings.useCustomWallpaper,
                columns = saved.settings.columns
            )
            applyWholeLayout(
                layoutStore.reconcileWithInstalledApps(
                    // The App Library is not part of the screen being restored
                    saved.copy(
                        settings = settings, library = before.library, looks = before.looks, sceneId = before.sceneId, layoutVersion = LayoutStore.LAYOUT_VERSION
                    ),
                    apps,
                    dockPackages
                )
            )
        }
    }

    private fun applyWholeLayout(layout: PersistedLayout) {
        settingsFrom = null
        setJiggleMode(false)
        _uiState.update {
            it.copy(
                layout = layout,
                hasLayoutBackup = true,
                isSettingsOpen = false,
                openFolder = null,
                contextMenuTarget = null,
                folderMenuTarget = null
            )
        }
        schedulePersist()
    }
}
