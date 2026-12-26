package com.glassos.launcher.ui

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassos.launcher.data.BuiltInWidgetType
import com.glassos.launcher.data.HomeItem
import com.glassos.launcher.system.rememberSystemSnapshot
import com.glassos.launcher.ui.components.ExpandedFolderOverlay
import com.glassos.launcher.ui.components.HapticTouchMenuOverlay
import com.glassos.launcher.ui.components.LiquidGlassDockArea
import com.glassos.launcher.ui.home.HomePageGrid
import com.glassos.launcher.ui.library.AppLibraryPage
import com.glassos.launcher.ui.library.ExpandedCategoryOverlay
import com.glassos.launcher.ui.sheets.CustomizeLauncherOverlay
import com.glassos.launcher.ui.sheets.FolderPickerOverlay
import com.glassos.launcher.ui.sheets.NoteEditorOverlay
import com.glassos.launcher.ui.sheets.WidgetGalleryOverlay
import com.glassos.launcher.ui.spotlight.SpotlightOverlay
import com.glassos.launcher.ui.theme.IosMotion
import com.glassos.launcher.ui.theme.LiquidGlassSurface
import com.glassos.launcher.viewmodel.LauncherViewModel
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LauncherScreen(
    viewModel: LauncherViewModel,
    homePressEvents: SharedFlow<Unit>,
    onRequestDefaultLauncher: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val snapshot by rememberSystemSnapshot()
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val settings = state.layout.settings
    val tintColor = remember(settings.tintColorArgb) { Color(settings.tintColorArgb) }
    val homePageCount = state.layout.pages.size.coerceAtLeast(1)
    val totalPages = homePageCount + 1 // Last page = App Library
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { totalPages })

    var isDraggingItem by remember { mutableStateOf(false) }
    var spotlightPullPx by remember { mutableFloatStateOf(0f) }
    val pullThresholdPx = with(density) { 64.dp.toPx() }
    val pullProgress = (spotlightPullPx / pullThresholdPx).coerceIn(0f, 1f)

    // Smoothly return to Page 0 when pressing Home button/gesture while on Launcher
    LaunchedEffect(homePressEvents) {
        homePressEvents.collect {
            viewModel.handleBackPress()
            viewModel.closeSpotlight()
            viewModel.closeFolder()
            viewModel.setJiggleMode(false)
            if (pagerState.currentPage != 0) {
                pagerState.animateScrollToPage(0, animationSpec = IosMotion.fluid())
            }
        }
    }

    BackHandler(enabled = true) {
        val consumed = viewModel.handleBackPress()
        if (!consumed && pagerState.currentPage != 0) {
            scope.launch {
                pagerState.animateScrollToPage(0, animationSpec = IosMotion.fluid())
            }
        }
    }

    val hasBlockingOverlay = state.isSpotlightOpen ||
        state.openFolder != null ||
        state.openCategoryLibrary != null ||
        state.contextMenuTarget != null ||
        state.isWidgetGalleryOpen ||
        state.isSettingsOpen ||
        state.folderPickerAppKey != null ||
        state.editingNoteWidgetId != null

    // Hardware blur activates ONLY while an overlay is open or actively pulling Spotlight (0dp at idle = zero battery cost!)
    val targetBlur = when {
        hasBlockingOverlay -> 20.dp
        pullProgress > 0.05f -> (pullProgress * 18f).dp
        else -> 0.dp
    }
    val animatedBlur by animateDpAsState(
        targetValue = targetBlur,
        animationSpec = IosMotion.snappy(),
        label = "overlayBlur"
    )
    val homeScale by animateFloatAsState(
        targetValue = when {
            state.openFolder != null || state.openCategoryLibrary != null -> 0.94f
            state.isSpotlightOpen -> 0.96f
            pullProgress > 0.05f -> 1f - (pullProgress * 0.03f)
            else -> 1f
        },
        animationSpec = IosMotion.fluid(),
        label = "homeOverlayScale"
    )

    // Hide Dock smoothly as user swipes onto App Library (last page)
    val isAppLibraryPage = pagerState.currentPage == homePageCount
    val dockVisibility by animateFloatAsState(
        targetValue = if (isAppLibraryPage) 0f else 1f,
        animationSpec = IosMotion.snappy(),
        label = "dockVisibility"
    )

    val dockApps = remember(state.layout.dockAppKeys, state.appsByKey) {
        state.layout.dockAppKeys.mapNotNull { state.appsByKey[it] }
    }

    val allExistingFolders = remember(state.layout.pages) {
        state.layout.pages.flatten().filterIsInstance<HomeItem.FolderSlot>()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // --- MAIN HOME + APP LIBRARY LAYER ---
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .graphicsLayer {
                    scaleX = homeScale
                    scaleY = homeScale
                }
                .then(if (animatedBlur > 0.5.dp) Modifier.blur(animatedBlur) else Modifier)
                .pointerInput(hasBlockingOverlay, state.isJiggleMode, isAppLibraryPage) {
                    if (!hasBlockingOverlay && !state.isJiggleMode && !isAppLibraryPage) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                if (spotlightPullPx >= pullThresholdPx) {
                                    if (settings.enableHaptics) {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    }
                                    viewModel.openSpotlight()
                                }
                                spotlightPullPx = 0f
                            },
                            onDragCancel = { spotlightPullPx = 0f },
                            onVerticalDrag = { _, dragAmount ->
                                if (dragAmount > 0f || spotlightPullPx > 0f) {
                                    spotlightPullPx = (spotlightPullPx + dragAmount).coerceAtLeast(0f)
                                }
                            }
                        )
                    }
                }
        ) {
            // Top Jiggle Mode Liquid Glass Bar (appears smoothly when editing)
            AnimatedVisibility(
                visible = state.isJiggleMode,
                enter = fadeIn(IosMotion.snappy()) + slideInVertically(initialOffsetY = { -it }),
                exit = fadeOut() + slideOutVertically(targetOffsetY = { -it })
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LiquidGlassSurface(
                            modifier = Modifier
                                .height(34.dp)
                                .clickable { viewModel.setWidgetGalleryOpen(true) },
                            shape = CircleShape,
                            intensity = 0.72f
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Widget",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        LiquidGlassSurface(
                            modifier = Modifier
                                .height(34.dp)
                                .clickable { viewModel.setSettingsOpen(true) },
                            shape = CircleShape,
                            intensity = 0.72f
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Palette,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "Cristal 26",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    LiquidGlassSurface(
                        modifier = Modifier
                            .height(34.dp)
                            .clickable { viewModel.setJiggleMode(false) },
                        shape = CircleShape,
                        intensity = 0.78f
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Listo",
                                color = Color.White,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Horizontal Pager: Home Pages + App Library
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = !isDraggingItem && !hasBlockingOverlay,
                beyondViewportPageCount = 1,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) { page ->
                val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).absoluteValue
                val pageModifier = Modifier.graphicsLayer {
                    // Subtle iOS depth curve during horizontal swipes
                    val scale = 1f - (pageOffset.coerceIn(0f, 1f) * 0.04f)
                    scaleX = scale
                    scaleY = scale
                    alpha = 1f - (pageOffset.coerceIn(0f, 1f) * 0.16f)
                }

                if (page < homePageCount) {
                    val pageItems = state.layout.pages.getOrElse(page) { emptyList() }
                    val pageWidgets = remember(state.layout.widgets, page) {
                        state.layout.widgets.filter { it.pageIndex == page }
                    }
                    HomePageGrid(
                        pageIndex = page,
                        items = pageItems,
                        widgets = pageWidgets,
                        appsByKey = state.appsByKey,
                        badgesByPackage = state.badgesByPackage,
                        snapshot = snapshot,
                        iconCache = viewModel.iconCache,
                        settings = settings,
                        isJiggleMode = state.isJiggleMode,
                        onLaunchApp = { app, rect -> viewModel.launchApp(app, view, rect) },
                        onLongPressApp = { app ->
                            viewModel.showContextMenu(
                                app = app,
                                pageIndex = page,
                                folderId = null,
                                isInDock = false
                            )
                        },
                        onOpenFolder = { folderId -> viewModel.openFolder(page, folderId) },
                        onLongPressEmpty = { viewModel.setJiggleMode(!state.isJiggleMode) },
                        onTapEmptyInJiggle = { viewModel.setJiggleMode(false) },
                        onSwapItems = { from, to -> viewModel.swapItemsOnPage(page, from, to) },
                        onMergeIntoFolder = { dragged, target -> viewModel.mergeAppsIntoFolder(page, dragged, target) },
                        onRemoveAppInJiggle = { app ->
                            viewModel.showContextMenu(app, page, null, isInDock = false)
                        },
                        onRemoveWidget = { widgetId -> viewModel.removeWidget(widgetId) },
                        onWidgetClick = { widget ->
                            if (state.isJiggleMode) return@HomePageGrid
                            when (widget.type) {
                                BuiltInWidgetType.NOTE -> viewModel.setEditingNoteWidget(widget.id)
                                BuiltInWidgetType.SMART_STACK -> viewModel.openSpotlight()
                                BuiltInWidgetType.CLOCK -> {
                                    state.allApps.firstOrNull { it.packageName.contains("clock", ignoreCase = true) }
                                        ?.let { viewModel.launchApp(it, view, null) }
                                }
                                BuiltInWidgetType.CALENDAR -> {
                                    state.allApps.firstOrNull { it.packageName.contains("calendar", ignoreCase = true) }
                                        ?.let { viewModel.launchApp(it, view, null) }
                                }
                                BuiltInWidgetType.BATTERY -> viewModel.setSettingsOpen(true)
                            }
                        },
                        onDraggingStateChange = { dragging -> isDraggingItem = dragging },
                        modifier = pageModifier
                    )
                } else {
                    AppLibraryPage(
                        categorizedApps = state.categorizedApps,
                        allApps = state.allApps,
                        iconCache = viewModel.iconCache,
                        iconStyle = settings.iconStyle,
                        tintColor = tintColor,
                        glassIntensity = settings.glassIntensity,
                        badgesByPackage = state.badgesByPackage,
                        enableBadges = settings.enableBadges,
                        enableHaptics = settings.enableHaptics,
                        onLaunchApp = { app, rect -> viewModel.launchApp(app, view, rect) },
                        onLongPressApp = { app ->
                            viewModel.showContextMenu(app, null, null, isInDock = false)
                        },
                        onExpandCategory = { cat -> viewModel.openLibraryCategory(cat) },
                        modifier = pageModifier
                    )
                }
            }

            // Floating Liquid Glass Dock + Search/Dots Pill (fades away cleanly on App Library)
            if (dockVisibility > 0.02f) {
                LiquidGlassDockArea(
                    dockApps = dockApps,
                    pageCount = homePageCount,
                    currentPage = pagerState.currentPage.coerceAtMost(homePageCount - 1),
                    isScrollingPages = pagerState.isScrollInProgress,
                    showSearchPill = settings.showSearchPill,
                    iconCache = viewModel.iconCache,
                    iconStyle = settings.iconStyle,
                    tintColor = tintColor,
                    glassIntensity = settings.glassIntensity,
                    badgesByPackage = state.badgesByPackage,
                    enableBadges = settings.enableBadges,
                    enableHaptics = settings.enableHaptics,
                    isJiggleMode = state.isJiggleMode,
                    onSearchPillClick = { viewModel.openSpotlight() },
                    onLaunchApp = { app, rect -> viewModel.launchApp(app, view, rect) },
                    onLongPressApp = { app ->
                        viewModel.showContextMenu(app, null, null, isInDock = true)
                    },
                    onRemoveFromDock = { app -> viewModel.toggleDockApp(app.key) },
                    modifier = Modifier.graphicsLayer {
                        alpha = dockVisibility
                        translationY = (1f - dockVisibility) * 80f
                    }
                )
            }
        }

        // --- OVERLAY 1: EXPANDED LIQUID GLASS FOLDER ---
        val openFolderSlot = state.openFolder?.let { open ->
            state.layout.pages.getOrNull(open.pageIndex)
                ?.filterIsInstance<HomeItem.FolderSlot>()
                ?.firstOrNull { it.id == open.folderId }
        }
        ExpandedFolderOverlay(
            folder = openFolderSlot,
            pageIndex = state.openFolder?.pageIndex ?: 0,
            appsByKey = state.appsByKey,
            badgesByPackage = state.badgesByPackage,
            iconCache = viewModel.iconCache,
            iconStyle = settings.iconStyle,
            tintColor = tintColor,
            glassIntensity = settings.glassIntensity,
            showLabels = settings.showLabels,
            enableBadges = settings.enableBadges,
            enableHaptics = settings.enableHaptics,
            onDismiss = { viewModel.closeFolder() },
            onRename = { newName ->
                state.openFolder?.let { viewModel.renameFolder(it.pageIndex, it.folderId, newName) }
            },
            onLaunchApp = { app, rect -> viewModel.launchApp(app, view, rect) },
            onLongPressApp = { app ->
                state.openFolder?.let { open ->
                    viewModel.showContextMenu(app, open.pageIndex, open.folderId, isInDock = false)
                }
            }
        )

        // --- OVERLAY 2: EXPANDED APP LIBRARY CATEGORY ---
        val categoryApps = remember(state.openCategoryLibrary, state.categorizedApps) {
            state.categorizedApps.firstOrNull { it.first == state.openCategoryLibrary }?.second.orEmpty()
        }
        ExpandedCategoryOverlay(
            category = state.openCategoryLibrary,
            apps = categoryApps,
            iconCache = viewModel.iconCache,
            iconStyle = settings.iconStyle,
            tintColor = tintColor,
            glassIntensity = settings.glassIntensity,
            badgesByPackage = state.badgesByPackage,
            enableBadges = settings.enableBadges,
            enableHaptics = settings.enableHaptics,
            onDismiss = { viewModel.openLibraryCategory(null) },
            onLaunchApp = { app, rect -> viewModel.launchApp(app, view, rect) },
            onLongPressApp = { app -> viewModel.showContextMenu(app, null, null, isInDock = false) }
        )

        // --- OVERLAY 3: SPOTLIGHT SEARCH ---
        SpotlightOverlay(
            visible = state.isSpotlightOpen,
            query = state.spotlightQuery,
            mathResult = state.spotlightMathResult,
            filteredApps = state.spotlightFilteredApps,
            recentSearches = state.layout.recentSearches,
            iconCache = viewModel.iconCache,
            iconStyle = settings.iconStyle,
            tintColor = tintColor,
            glassIntensity = settings.glassIntensity,
            badgesByPackage = state.badgesByPackage,
            enableBadges = settings.enableBadges,
            enableHaptics = settings.enableHaptics,
            onQueryChange = { viewModel.updateSpotlightQuery(it) },
            onRecordSearch = { viewModel.recordSpotlightSearch(it) },
            onDismiss = { viewModel.closeSpotlight() },
            onLaunchApp = { app, rect -> viewModel.launchApp(app, view, rect) },
            onLongPressApp = { app -> viewModel.showContextMenu(app, null, null, isInDock = false) }
        )

        // --- OVERLAY 4: HAPTIC TOUCH CONTEXT MENU ---
        HapticTouchMenuOverlay(
            target = state.contextMenuTarget,
            iconCache = viewModel.iconCache,
            iconStyle = settings.iconStyle,
            tintColor = tintColor,
            glassIntensity = settings.glassIntensity,
            onDismiss = { viewModel.dismissContextMenu() },
            onShortcutClick = { sc -> viewModel.launchShortcut(sc) },
            onEditHomeScreen = { viewModel.setJiggleMode(true) },
            onToggleDock = {
                state.contextMenuTarget?.let { viewModel.toggleDockApp(it.app.key) }
            },
            onMoveToFolder = {
                state.contextMenuTarget?.let { viewModel.openFolderPickerForApp(it.app.key) }
            },
            onRemoveFromFolder = state.contextMenuTarget?.let { t ->
                if (t.folderId != null && t.pageIndex != null) {
                    { viewModel.removeAppFromFolder(t.pageIndex, t.folderId, t.app.key) }
                } else null
            },
            onAppInfo = {
                state.contextMenuTarget?.let { viewModel.openAppInfo(it.app.packageName) }
            },
            onUninstall = {
                state.contextMenuTarget?.let { viewModel.uninstallApp(it.app.packageName) }
            }
        )

        // --- OVERLAY 5: LIQUID GLASS CUSTOMIZATION SHEET ---
        CustomizeLauncherOverlay(
            visible = state.isSettingsOpen,
            settings = settings,
            onDismiss = { viewModel.setSettingsOpen(false) },
            onUpdateSettings = { viewModel.updateSettings(it) },
            onSetDefaultLauncher = {
                viewModel.setSettingsOpen(false)
                onRequestDefaultLauncher()
            },
            onResetLayout = { viewModel.resetLayoutToDefault() }
        )

        // --- OVERLAY 6: WIDGET GALLERY ---
        WidgetGalleryOverlay(
            visible = state.isWidgetGalleryOpen,
            currentPage = pagerState.currentPage.coerceAtMost(homePageCount - 1),
            onDismiss = { viewModel.setWidgetGalleryOpen(false) },
            onAddWidget = { type, size, pageIdx -> viewModel.addWidget(type, size, pageIdx) }
        )

        // --- OVERLAY 7: FOLDER PICKER & NOTE EDITOR ---
        FolderPickerOverlay(
            appKey = state.folderPickerAppKey,
            existingFolders = allExistingFolders,
            onDismiss = { viewModel.openFolderPickerForApp(null) },
            onSelectFolder = { folderId, newName ->
                state.folderPickerAppKey?.let { key ->
                    viewModel.moveAppToFolder(key, folderId, newName)
                }
            }
        )

        val editingWidget = remember(state.editingNoteWidgetId, state.layout.widgets) {
            state.layout.widgets.firstOrNull { it.id == state.editingNoteWidgetId }
        }
        NoteEditorOverlay(
            widgetId = state.editingNoteWidgetId,
            initialText = editingWidget?.noteText.orEmpty(),
            onDismiss = { viewModel.setEditingNoteWidget(null) },
            onSave = { newText ->
                state.editingNoteWidgetId?.let { viewModel.updateWidgetNote(it, newText) }
            }
        )
    }
}
