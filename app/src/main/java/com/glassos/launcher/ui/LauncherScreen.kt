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
import androidx.compose.foundation.background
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import com.glassos.launcher.data.LaunchAnimMode
import com.glassos.launcher.system.rememberSystemSnapshot
import com.glassos.launcher.ui.components.AppLaunchPopOverlay
import com.glassos.launcher.ui.components.AppMorphProgressState
import com.glassos.launcher.ui.components.AppReturnPopOverlay
import com.glassos.launcher.ui.components.ExpandedFolderOverlay
import com.glassos.launcher.ui.components.HapticTouchMenuOverlay
import com.glassos.launcher.ui.components.LandingIconEvent
import com.glassos.launcher.ui.components.LiquidGlassDockArea
import com.glassos.launcher.ui.components.LocalIconBoundsRegistry
import com.glassos.launcher.ui.components.LocalIos26IconPackEnabled
import com.glassos.launcher.ui.components.LocalLandingIconEvent
import com.glassos.launcher.ui.components.LocalLaunchingIconKey
import com.glassos.launcher.ui.components.LocalOutgoingIconKey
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
import kotlinx.coroutines.delay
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
    val activityContext = LocalContext.current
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

    // Live root-coordinate registry of all Home & Dock icons
    val iconBoundsRegistry = remember { mutableMapOf<String, Rect>() }

    // --- Unified iOS 26 Morph Launch (Zero-Recomposition GPU Path) + Optional Native Mode ---
    var outgoingAppKey by remember { mutableStateOf<String?>(null) }
    var launchingApp by remember { mutableStateOf<AppInfo?>(null) }
    var launchingBounds by remember { mutableStateOf<Rect?>(null) }
    var launchTriggerId by remember { mutableIntStateOf(0) }

    var lastLaunchedApp by remember { mutableStateOf<AppInfo?>(null) }
    var lastLaunchedBounds by remember { mutableStateOf<Rect?>(null) }
    var awaitingReturn by remember { mutableStateOf(false) }
    var wentBackgroundAfterLaunch by remember { mutableStateOf(false) }
    var landingTriggerId by remember { mutableIntStateOf(0) }
    var dockBounceTriggerId by remember { mutableIntStateOf(0) }
    var isReturnOverlayActive by remember { mutableStateOf(false) }

    // Read ONLY inside Layout / GraphicsLayer / Draw phases -> ZERO recompositions at 120Hz!
    val morphState = remember { AppMorphProgressState() }
    val currentLaunchMode by rememberUpdatedState(settings.launchAnimMode)

    // Synced pop-up progress for Folders, Haptic Touch, and App Library Categories
    var folderPopProgress by remember { mutableFloatStateOf(0f) }
    var menuPopProgress by remember { mutableFloatStateOf(0f) }
    var categoryPopProgress by remember { mutableFloatStateOf(0f) }
    val maxPopProgress = maxOf(folderPopProgress, menuPopProgress, categoryPopProgress)

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    if (awaitingReturn) {
                        wentBackgroundAfterLaunch = true
                    }
                    launchingApp = null
                    isReturnOverlayActive = false
                    morphState.openProgress = 0f
                    morphState.returnProgress = 0f
                    morphState.isReturnPrimed = false
                }
                Lifecycle.Event.ON_START -> {
                    // Phase 1 Return: as soon as Pixel begins revealing GlassOS behind the closing app,
                    // prime Home Screen spatial zoom so there is zero visual jump when ON_RESUME arrives!
                    if (wentBackgroundAfterLaunch && lastLaunchedApp != null && currentLaunchMode == LaunchAnimMode.GLASS_POPUP) {
                        morphState.isReturnPrimed = true
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    outgoingAppKey = null
                    if (wentBackgroundAfterLaunch && lastLaunchedApp != null) {
                        wentBackgroundAfterLaunch = false
                        awaitingReturn = false
                        if (currentLaunchMode == LaunchAnimMode.GLASS_POPUP) {
                            morphState.isReturnPrimed = false
                            morphState.returnProgress = 0.90f
                            isReturnOverlayActive = true
                        }
                        landingTriggerId++
                    } else {
                        morphState.isReturnPrimed = false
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

    val hasNonPopOverlay = state.isSpotlightOpen ||
        state.isWidgetGalleryOpen ||
        state.isSettingsOpen ||
        state.folderPickerAppKey != null ||
        state.editingNoteWidgetId != null

    // Smoothly return to Page 0 when pressing Home button/gesture while already on Launcher
    LaunchedEffect(homePressEvents) {
        homePressEvents.collect {
            outgoingAppKey = null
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
        outgoingAppKey = null
        val consumed = viewModel.handleBackPress()
        if (!consumed && pagerState.currentPage != 0) {
            scope.launch {
                pagerState.animateScrollToPage(0, animationSpec = IosMotion.fluid())
            }
        }
    }

    // Hardware blur ONLY for persistent/interactive overlays (Folders, Spotlight, Settings, Haptic Touch).
    // Fast app open/close morph uses pure GPU spatial zoom + depth dim instead of 120Hz RenderEffect blur churn!
    val targetBlur = when {
        hasNonPopOverlay -> 22.dp
        outgoingAppKey != null -> 16.dp
        maxPopProgress > 0.02f -> (maxPopProgress * 22f).dp
        pullProgress > 0.03f -> (pullProgress * 18f).dp
        else -> 0.dp
    }
    val animatedBlur by animateDpAsState(
        targetValue = targetBlur,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 360f),
        label = "overlayBlur"
    )

    val outgoingHomeScale by animateFloatAsState(
        targetValue = if (outgoingAppKey != null) 0.93f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 320f),
        label = "outgoingHomeScale"
    )

    val overlayHomeScale = when {
        state.isSpotlightOpen -> 0.95f
        maxPopProgress > 0.01f -> 1f - (maxPopProgress * 0.08f)
        pullProgress > 0.03f -> 1f - (pullProgress * 0.035f)
        else -> outgoingHomeScale
    }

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

    // Native mode plays elastic catch bounce on ON_RESUME; Glass Morph mode plays crisp dock micro-settle on arrival
    val landingEvent = remember(lastLaunchedApp?.key, landingTriggerId, dockBounceTriggerId, settings.launchAnimMode) {
        val app = lastLaunchedApp
        when {
            app == null -> null
            settings.launchAnimMode == LaunchAnimMode.ILAUNCHER_NATIVE && landingTriggerId > 0 ->
                LandingIconEvent(app.key, landingTriggerId, subtleDockBounce = false)
            settings.launchAnimMode == LaunchAnimMode.GLASS_POPUP && dockBounceTriggerId > 0 ->
                LandingIconEvent(app.key, dockBounceTriggerId, subtleDockBounce = true)
            else -> null
        }
    }

    // Hide the grid icon cleanly while its unified morph card is lifting off OR returning into that slot
    val hiddenMorphIconKey = when {
        launchingApp != null -> launchingApp?.key
        isReturnOverlayActive -> lastLaunchedApp?.key
        else -> null
    }

    val launchFromIcon: (AppInfo, Rect?) -> Unit = { app, rect ->
        val resolved = rect ?: iconBoundsRegistry[app.key]
        lastLaunchedApp = app
        lastLaunchedBounds = resolved
        awaitingReturn = true
        wentBackgroundAfterLaunch = false
        morphState.isReturnPrimed = false
        isReturnOverlayActive = false

        when (settings.launchAnimMode) {
            LaunchAnimMode.ILAUNCHER_NATIVE -> {
                outgoingAppKey = app.key
                viewModel.launchApp(app, activityContext, view, resolved, useFadeHandoff = false)
                scope.launch {
                    delay(700)
                    if (!wentBackgroundAfterLaunch) outgoingAppKey = null
                }
            }
            LaunchAnimMode.GLASS_POPUP -> {
                if (launchingApp == null) {
                    launchingApp = app
                    launchingBounds = resolved
                    launchTriggerId++
                }
            }
        }
    }

    val activeSpatialAnchor = remember(launchingApp, launchingBounds, lastLaunchedApp, lastLaunchedBounds) {
        if (launchingApp != null) {
            launchingBounds
        } else {
            lastLaunchedApp?.let { iconBoundsRegistry[it.key] } ?: lastLaunchedBounds
        }
    }

    CompositionLocalProvider(
        LocalIos26IconPackEnabled provides settings.useIos26IconPack,
        LocalSystemSnapshot provides snapshot,
        LocalIconBoundsRegistry provides iconBoundsRegistry,
        LocalLandingIconEvent provides landingEvent,
        LocalLaunchingIconKey provides hiddenMorphIconKey,
        LocalOutgoingIconKey provides outgoingAppKey,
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
                        .graphicsLayer {
                            val mp = morphState.activeProgress
                            val ws = 1f + (mp * 0.055f)
                            scaleX = ws
                            scaleY = ws
                        }
                        .then(if (animatedBlur > 0.5.dp) Modifier.blur(animatedBlur) else Modifier)
                )
            }

            // --- MAIN HOME + APP LIBRARY LAYER ---
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .graphicsLayer {
                        val mp = morphState.activeProgress
                        val finalScale = if (mp > 0.001f) {
                            // True iOS SpringBoard spatial zoom: radiates outward from the tapped icon on open,
                            // and regroups smoothly back around it on close (ZERO Compose recompositions!)
                            1f + (mp * 0.11f)
                        } else {
                            overlayHomeScale
                        }
                        if (mp > 0.001f && activeSpatialAnchor != null && size.width > 0f && size.height > 0f) {
                            val iconFracX = (activeSpatialAnchor.exactCenterX() / size.width).coerceIn(0.05f, 0.95f)
                            val iconFracY = (activeSpatialAnchor.exactCenterY() / size.height).coerceIn(0.05f, 0.95f)
                            transformOrigin = TransformOrigin(
                                pivotFractionX = 0.5f + (iconFracX - 0.5f) * 0.38f,
                                pivotFractionY = 0.5f + (iconFracY - 0.5f) * 0.38f
                            )
                        } else {
                            transformOrigin = TransformOrigin.Center
                        }
                        scaleX = finalScale
                        scaleY = finalScale
                        alpha = 1f - (mp * 0.24f)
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
                    userScrollEnabled = !isDraggingItem && !hasBlockingOverlay,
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
                            onLaunchApp = launchFromIcon,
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
                                            ?.let { launchFromIcon(it, null) }
                                    }
                                    BuiltInWidgetType.CALENDAR -> {
                                        state.allApps.firstOrNull { it.packageName.contains("calendar", ignoreCase = true) }
                                            ?.let { launchFromIcon(it, null) }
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
                            onLaunchApp = launchFromIcon,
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
                        onLaunchApp = launchFromIcon,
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

            // --- OVERLAY 1: EXPANDED LIQUID GLASS FOLDER (Frame-0 origin-to-icon morph) ---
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
                onProgressChanged = { p -> folderPopProgress = p },
                onDismiss = { viewModel.closeFolder() },
                onRename = { newName ->
                    state.openFolder?.let { viewModel.renameFolder(it.pageIndex, it.folderId, newName) }
                },
                onLaunchApp = launchFromIcon,
                onLongPressApp = { app, rect ->
                    state.openFolder?.let { open ->
                        viewModel.showContextMenu(app, open.pageIndex, open.folderId, isInDock = false, sourceBounds = rect)
                    }
                }
            )

            // --- OVERLAY 2: EXPANDED APP LIBRARY CATEGORY (Frame-0 origin-to-pod morph) ---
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
                onProgressChanged = { p -> categoryPopProgress = p },
                onDismiss = { viewModel.openLibraryCategory(null) },
                onLaunchApp = launchFromIcon,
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
                onLaunchApp = launchFromIcon,
                onLongPressApp = { app, rect ->
                    viewModel.showContextMenu(app, null, null, isInDock = false, sourceBounds = rect)
                }
            )

            // --- OVERLAY 4: HAPTIC TOUCH CONTEXT MENU (Frame-0 origin-to-icon morph) ---
            HapticTouchMenuOverlay(
                target = state.contextMenuTarget,
                iconCache = viewModel.iconCache,
                iconStyle = settings.iconStyle,
                tintColor = tintColor,
                glassIntensity = settings.glassIntensity,
                onProgressChanged = { p -> menuPopProgress = p },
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

            // --- GPU DEPTH VEIL (Zero-Recomposition, Zero Blur Stutter during 120Hz App Morph) ---
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = (morphState.activeProgress * 0.22f).coerceIn(0f, 0.22f)
                    }
                    .background(Color.Black)
            )

            // --- TOPMOST LAYER: UNIFIED iOS 26 SQUIRCLE-TO-SCREEN APP OPEN MORPH ---
            AppLaunchPopOverlay(
                app = launchingApp,
                sourceBounds = launchingBounds,
                triggerId = launchTriggerId,
                feelPreset = settings.animFeelPreset,
                morphState = morphState,
                iconCache = viewModel.iconCache,
                iconStyle = settings.iconStyle,
                tintColor = tintColor,
                glassIntensity = settings.glassIntensity,
                onLaunchActivityNow = {
                    launchingApp?.let { app ->
                        viewModel.launchApp(
                            app = app,
                            launcherContext = activityContext,
                            sourceView = view,
                            sourceBounds = launchingBounds,
                            useFadeHandoff = true
                        )
                    }
                },
                onFinished = {
                    launchingApp = null
                    morphState.openProgress = 0f
                }
            )

            // --- TOPMOST LAYER: EXACT INVERSE SQUIRCLE APP CLOSE MORPH ---
            val returnTargetBounds = lastLaunchedApp?.let { iconBoundsRegistry[it.key] } ?: lastLaunchedBounds
            AppReturnPopOverlay(
                app = lastLaunchedApp,
                targetBounds = returnTargetBounds,
                triggerId = if (settings.launchAnimMode == LaunchAnimMode.GLASS_POPUP) landingTriggerId else 0,
                feelPreset = settings.animFeelPreset,
                morphState = morphState,
                iconCache = viewModel.iconCache,
                iconStyle = settings.iconStyle,
                tintColor = tintColor,
                glassIntensity = settings.glassIntensity,
                onDocked = {
                    isReturnOverlayActive = false
                    dockBounceTriggerId++
                },
                onFinished = {
                    isReturnOverlayActive = false
                    morphState.returnProgress = 0f
                }
            )
        }
    }
}
