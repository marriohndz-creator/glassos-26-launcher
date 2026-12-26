package com.glassos.launcher.ui

import android.graphics.Rect
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.glassos.launcher.R
import com.glassos.launcher.data.AppInfo
import com.glassos.launcher.data.BuiltInWidgetType
import com.glassos.launcher.data.HomeItem
import com.glassos.launcher.system.rememberSystemSnapshot
import com.glassos.launcher.ui.components.AppLaunchPopOverlay
import com.glassos.launcher.ui.components.AppReturnFlybackOverlay
import com.glassos.launcher.ui.components.ExpandedFolderOverlay
import com.glassos.launcher.ui.components.HapticTouchMenuOverlay
import com.glassos.launcher.ui.components.LiquidGlassDockArea
import com.glassos.launcher.ui.components.LocalHiddenIconKey
import com.glassos.launcher.ui.components.LocalIconBoundsRegistry
import com.glassos.launcher.ui.components.LocalIos26IconPackEnabled
import com.glassos.launcher.ui.components.LocalSystemSnapshot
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
    val lifecycleOwner = LocalLifecycleOwner.current

    val settings = state.layout.settings
    val tintColor = remember(settings.tintColorArgb) { Color(settings.tintColorArgb) }
    val homePageCount = state.layout.pages.size.coerceAtLeast(1)
    val totalPages = homePageCount + 1 // Last page = App Library
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { totalPages })

    val isAppLibraryPage by remember(homePageCount) {
        derivedStateOf { pagerState.currentPage == homePageCount }
    }
    val isScrollingPages by remember {
        derivedStateOf { pagerState.isScrollInProgress }
    }
    val clampedHomePage by remember(homePageCount) {
        derivedStateOf { pagerState.currentPage.coerceAtMost(homePageCount - 1) }
    }

    // Ultra-responsive iOS 120Hz horizontal fling physics
    val iosFlingBehavior = PagerDefaults.flingBehavior(
        state = pagerState,
        pagerSnapDistance = PagerSnapDistance.atMost(1),
        snapPositionalThreshold = 0.22f,
        snapAnimationSpec = spring(
            dampingRatio = 0.86f,
            stiffness = 260f
        )
    )

    var isDraggingItem by remember { mutableStateOf(false) }

    // Live bounds map of all Home/Dock icons so apps launched from Spotlight/Folders still fly back into their exact icon!
    val iconBoundsRegistry = remember { mutableMapOf<String, Rect>() }

    // --- Full-screen App Open Pop-Up & App Close Return-to-Icon state ---
    var launchingApp by remember { mutableStateOf<AppInfo?>(null) }
    var launchingBounds by remember { mutableStateOf<Rect?>(null) }
    var launchTrigger by remember { mutableIntStateOf(0) }
    var launchProgress by remember { mutableFloatStateOf(0f) }

    var lastLaunchedApp by remember { mutableStateOf<AppInfo?>(null) }
    var lastLaunchedBounds by remember { mutableStateOf<Rect?>(null) }
    var wentBackgroundAfterLaunch by remember { mutableStateOf(false) }
    var awaitingReturnFlyback by remember { mutableStateOf(false) }
    var returnFlybackTrigger by remember { mutableIntStateOf(0) }
    var returnProgress by remember { mutableFloatStateOf(0f) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    // Launcher actually went behind the opened app -> clear launch overlay & arm return flyback!
                    if (awaitingReturnFlyback) {
                        wentBackgroundAfterLaunch = true
                    }
                    launchingApp = null
                    launchProgress = 0f
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (wentBackgroundAfterLaunch && lastLaunchedApp != null) {
                        wentBackgroundAfterLaunch = false
                        awaitingReturnFlyback = false
                        returnFlybackTrigger++
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Direct 1:1 vertical Spotlight pull-down (zero conflict since Home pages don't scroll vertically!)
    var spotlightPullPx by remember { mutableFloatStateOf(0f) }
    val pullThresholdPx = with(density) { 44.dp.toPx() }
    val pullProgress = (spotlightPullPx / pullThresholdPx).coerceIn(0f, 1f)

    val hasBlockingOverlay = state.isSpotlightOpen ||
        state.openFolder != null ||
        state.openCategoryLibrary != null ||
        state.contextMenuTarget != null ||
        state.isWidgetGalleryOpen ||
        state.isSettingsOpen ||
        state.folderPickerAppKey != null ||
        state.editingNoteWidgetId != null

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

    val activeAppTransitionProgress = maxOf(launchProgress, returnProgress)

    // Hardware blur activates ONLY while an overlay, pull, or app transition is active (0dp at idle = 0% battery cost!)
    val targetBlur = when {
        hasBlockingOverlay -> 22.dp
        activeAppTransitionProgress > 0.04f -> (activeAppTransitionProgress * 16f).dp
        pullProgress > 0.03f -> (pullProgress * 18f).dp
        else -> 0.dp
    }
    val animatedBlur by animateDpAsState(
        targetValue = targetBlur,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 280f),
        label = "overlayBlur"
    )
    val overlayHomeScale by animateFloatAsState(
        targetValue = when {
            state.openFolder != null || state.openCategoryLibrary != null -> 0.91f
            state.contextMenuTarget != null -> 0.94f
            state.isSpotlightOpen -> 0.95f
            pullProgress > 0.03f -> 1f - (pullProgress * 0.035f)
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 260f),
        label = "homeOverlayScale"
    )

    // Real iOS SpringBoard zoom: opening an app zooms Home IN (1.0 -> 1.14); closing zooms Home back OUT (1.14 -> 1.0)!
    val springboardZoom = 1f + (activeAppTransitionProgress * 0.14f)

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

    // Hide the target icon cleanly while its full-screen glass card is launching out of it or flying back into it
    val hiddenIconKey = when {
        launchingApp != null && launchProgress > 0.01f -> launchingApp?.key
        returnProgress > 0.04f -> lastLaunchedApp?.key
        else -> null
    }

    val launchWithPopAndFlyback: (AppInfo, Rect?) -> Unit = { app, rect ->
        if (launchingApp == null) {
            val resolved = rect ?: iconBoundsRegistry[app.key]
            launchingApp = app
            launchingBounds = resolved
            lastLaunchedApp = app
            lastLaunchedBounds = resolved
            awaitingReturnFlyback = true
            wentBackgroundAfterLaunch = false
            launchTrigger++
        }
    }

    CompositionLocalProvider(
        LocalIos26IconPackEnabled provides settings.useIos26IconPack,
        LocalSystemSnapshot provides snapshot,
        LocalIconBoundsRegistry provides iconBoundsRegistry,
        LocalHiddenIconKey provides hiddenIconKey,
        LocalOverscrollConfiguration provides null
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (settings.useBuiltInIosWallpaper) {
                Image(
                    painter = painterResource(id = R.drawable.ios26_wallpaper),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (animatedBlur > 0.5.dp) Modifier.blur(animatedBlur) else Modifier)
                )
            }

            // --- MAIN HOME + APP LIBRARY LAYER ---
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .graphicsLayer {
                        val combinedScale = overlayHomeScale * springboardZoom
                        scaleX = combinedScale
                        scaleY = combinedScale
                        translationY = spotlightPullPx * 0.34f
                    }
                    .then(if (animatedBlur > 0.5.dp) Modifier.blur(animatedBlur) else Modifier)
                    .pointerInput(hasBlockingOverlay, state.isJiggleMode, isAppLibraryPage, settings.enableHaptics) {
                        if (!hasBlockingOverlay && !state.isJiggleMode && !isAppLibraryPage) {
                            detectVerticalDragGestures(
                                onDragEnd = {
                                    val shouldOpen = spotlightPullPx >= pullThresholdPx
                                    spotlightPullPx = 0f
                                    if (shouldOpen) {
                                        if (settings.enableHaptics) {
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        }
                                        viewModel.openSpotlight()
                                    }
                                },
                                onDragCancel = { spotlightPullPx = 0f },
                                onVerticalDrag = { _, dragAmount ->
                                    if (dragAmount > 0f || spotlightPullPx > 0f) {
                                        spotlightPullPx = (spotlightPullPx + dragAmount * 0.72f)
                                            .coerceIn(0f, pullThresholdPx * 1.7f)
                                    }
                                }
                            )
                        }
                    }
            ) {
                // Peeking Liquid Glass Spotlight bar while pulling down
                if (pullProgress > 0.06f && !state.isSpotlightOpen) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 6.dp)
                            .graphicsLayer {
                                alpha = pullProgress
                                scaleX = 0.84f + 0.16f * pullProgress
                                scaleY = 0.84f + 0.16f * pullProgress
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        LiquidGlassSurface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp),
                            shape = RoundedCornerShape(21.dp),
                            intensity = 0.74f,
                            darkBackdrop = true
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.88f),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (pullProgress >= 0.92f) "Suelta para abrir Spotlight" else "Desliza para buscar…",
                                    color = Color.White.copy(alpha = 0.82f),
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                }

                // Top Jiggle Mode Liquid Glass Bar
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

                // 120Hz Zero-Recomposition Horizontal Pager
                HorizontalPager(
                    state = pagerState,
                    flingBehavior = iosFlingBehavior,
                    userScrollEnabled = !isDraggingItem && !hasBlockingOverlay && launchingApp == null,
                    beyondViewportPageCount = 1,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) { page ->
                    val pageModifier = Modifier.graphicsLayer {
                        val signedOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                        val absOffset = signedOffset.absoluteValue.coerceIn(0f, 1f)
                        val scale = 1f - (absOffset * 0.036f)
                        scaleX = scale
                        scaleY = scale
                        alpha = 1f - (absOffset * 0.14f)
                        translationX = signedOffset * -18f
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
                            onLaunchApp = launchWithPopAndFlyback,
                            onLongPressApp = { app, rect ->
                                viewModel.showContextMenu(
                                    app = app,
                                    pageIndex = page,
                                    folderId = null,
                                    isInDock = false,
                                    sourceBounds = rect
                                )
                            },
                            onOpenFolder = { folderId, rect -> viewModel.openFolder(page, folderId, rect) },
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
                                            ?.let { launchWithPopAndFlyback(it, null) }
                                    }
                                    BuiltInWidgetType.CALENDAR -> {
                                        state.allApps.firstOrNull { it.packageName.contains("calendar", ignoreCase = true) }
                                            ?.let { launchWithPopAndFlyback(it, null) }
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
                            onLaunchApp = launchWithPopAndFlyback,
                            onLongPressApp = { app, rect ->
                                viewModel.showContextMenu(app, null, null, isInDock = false, sourceBounds = rect)
                            },
                            onExpandCategory = { cat, rect -> viewModel.openLibraryCategory(cat, rect) },
                            modifier = pageModifier
                        )
                    }
                }

                // Floating Liquid Glass Dock + Search/Dots Pill
                if (dockVisibility > 0.02f) {
                    LiquidGlassDockArea(
                        dockApps = dockApps,
                        pageCount = homePageCount,
                        currentPage = clampedHomePage,
                        isScrollingPages = isScrollingPages,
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
                        onLaunchApp = launchWithPopAndFlyback,
                        onLongPressApp = { app, rect ->
                            viewModel.showContextMenu(app, null, null, isInDock = true, sourceBounds = rect)
                        },
                        onRemoveFromDock = { app -> viewModel.toggleDockApp(app.key) },
                        modifier = Modifier.graphicsLayer {
                            alpha = dockVisibility
                            translationY = (1f - dockVisibility) * 80f
                        }
                    )
                }
            }

            // --- OVERLAY 1: EXPANDED LIQUID GLASS FOLDER (origin-to-icon morph) ---
            val openFolderSlot = state.openFolder?.let { open ->
                state.layout.pages.getOrNull(open.pageIndex)
                    ?.filterIsInstance<HomeItem.FolderSlot>()
                    ?.firstOrNull { it.id == open.folderId }
            }
            ExpandedFolderOverlay(
                folder = openFolderSlot,
                sourceBounds = state.openFolder?.sourceBounds,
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
                onLaunchApp = launchWithPopAndFlyback,
                onLongPressApp = { app, rect ->
                    state.openFolder?.let { open ->
                        viewModel.showContextMenu(app, open.pageIndex, open.folderId, isInDock = false, sourceBounds = rect)
                    }
                }
            )

            // --- OVERLAY 2: EXPANDED APP LIBRARY CATEGORY (origin-to-pod morph) ---
            val openCat = state.openCategoryLibrary
            val categoryApps = remember(openCat?.category, state.categorizedApps) {
                state.categorizedApps.firstOrNull { it.first == openCat?.category }?.second.orEmpty()
            }
            ExpandedCategoryOverlay(
                category = openCat?.category,
                sourceBounds = openCat?.sourceBounds,
                apps = categoryApps,
                iconCache = viewModel.iconCache,
                iconStyle = settings.iconStyle,
                tintColor = tintColor,
                glassIntensity = settings.glassIntensity,
                badgesByPackage = state.badgesByPackage,
                enableBadges = settings.enableBadges,
                enableHaptics = settings.enableHaptics,
                onDismiss = { viewModel.openLibraryCategory(null) },
                onLaunchApp = launchWithPopAndFlyback,
                onLongPressApp = { app, rect ->
                    viewModel.showContextMenu(app, null, null, isInDock = false, sourceBounds = rect)
                }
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
                onLaunchApp = launchWithPopAndFlyback,
                onLongPressApp = { app, rect ->
                    viewModel.showContextMenu(app, null, null, isInDock = false, sourceBounds = rect)
                }
            )

            // --- OVERLAY 4: HAPTIC TOUCH CONTEXT MENU (origin-to-icon morph) ---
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
                currentPage = clampedHomePage,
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

            // --- TOPMOST LAYER: FULL-SCREEN APP LAUNCH POP-UP (Icon -> Full Screen) ---
            AppLaunchPopOverlay(
                app = launchingApp,
                sourceBounds = launchingBounds,
                triggerId = launchTrigger,
                iconCache = viewModel.iconCache,
                iconStyle = settings.iconStyle,
                tintColor = tintColor,
                glassIntensity = settings.glassIntensity,
                onProgressChanged = { p -> launchProgress = p },
                onLaunchActivityNow = {
                    launchingApp?.let { app ->
                        viewModel.launchApp(app, view, launchingBounds)
                    }
                },
                onFinished = {
                    launchingApp = null
                    launchProgress = 0f
                }
            )

            // --- TOPMOST LAYER: FULL-SCREEN APP CLOSE FLYBACK (Full Screen -> Exact Icon) ---
            val returnTargetBounds = lastLaunchedApp?.let { iconBoundsRegistry[it.key] } ?: lastLaunchedBounds
            AppReturnFlybackOverlay(
                app = lastLaunchedApp,
                targetBounds = returnTargetBounds,
                triggerId = returnFlybackTrigger,
                iconCache = viewModel.iconCache,
                iconStyle = settings.iconStyle,
                tintColor = tintColor,
                glassIntensity = settings.glassIntensity,
                onProgressChanged = { p -> returnProgress = p },
                onFinished = {
                    returnProgress = 0f
                }
            )
        }
    }
}
