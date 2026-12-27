package com.glassos.launcher.ui

import kotlin.math.roundToInt
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.Job
import com.glassos.launcher.ui.components.rootRectOrNull
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.animation.core.animate
import android.annotation.SuppressLint
import android.app.Activity
import android.app.WallpaperManager
import android.content.Context
import android.graphics.Rect
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.glassos.launcher.R
import com.glassos.launcher.data.AppInfo
import com.glassos.launcher.data.BuiltInWidgetType
import com.glassos.launcher.data.HomeItem
import com.glassos.launcher.system.LocalAppWidgetHostManager
import com.glassos.launcher.system.LocalOpticalMotion
import com.glassos.launcher.system.LocalWallpaperEnv
import com.glassos.launcher.system.rememberLiveMediaState
import com.glassos.launcher.system.rememberLiveOpticalMotion
import com.glassos.launcher.system.rememberLiveWeatherState
import com.glassos.launcher.system.rememberSystemSnapshot
import com.glassos.launcher.system.rememberWallpaperEnvironment
import com.glassos.launcher.ui.components.ExpandedFolderOverlay
import com.glassos.launcher.ui.components.FolderContextMenuOverlay
import com.glassos.launcher.ui.components.HapticTouchMenuOverlay
import com.glassos.launcher.ui.components.LandingIconEvent
import com.glassos.launcher.ui.components.LiquidGlassDockArea
import com.glassos.launcher.ui.components.LocalIconBoundsRegistry
import com.glassos.launcher.ui.components.LocalIconPackPackage
import com.glassos.launcher.ui.components.LocalIos26IconPackEnabled
import com.glassos.launcher.ui.components.LocalLandingIconEvent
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
import com.glassos.launcher.ui.theme.LiquidGlassKind
import com.glassos.launcher.ui.theme.LiquidGlassSurface
import com.glassos.launcher.ui.theme.liquidPress
import com.glassos.launcher.viewmodel.LauncherViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch

@SuppressLint("WrongConstant")
private fun expandSystemNotificationsPanel(context: Context) {
    runCatching {
        val statusBarService = context.getSystemService("statusbar") ?: return
        val statusBarManager = Class.forName("android.app.StatusBarManager")
        val expand = statusBarManager.getMethod("expandNotificationsPanel")
        expand.invoke(statusBarService)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LauncherScreen(
    viewModel: LauncherViewModel,
    homePressEvents: SharedFlow<Unit>,
    onRequestDefaultLauncher: () -> Unit,
    onPickCustomWallpaper: () -> Unit,
    onRequestAddAndroidWidget: (Int) -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val snapshot by rememberSystemSnapshot()
    val weather = rememberLiveWeatherState()
    val (mediaState, mediaController) = rememberLiveMediaState()
    val widgetHostManager = LocalAppWidgetHostManager.current
    val activityContext = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    val settings = state.layout.settings
    val wallpaperEnv = rememberWallpaperEnvironment(
        useBuiltInIosWallpaper = settings.useBuiltInIosWallpaper,
        useCustomWallpaper = settings.useCustomWallpaper,
        customWallpaperVersion = settings.customWallpaperVersion
    )
    val tintColor = remember(settings.tintColorArgb) { Color(settings.tintColorArgb) }
    val homePageCount = state.layout.pages.size.coerceAtLeast(1)
    val totalPages = homePageCount + 1 // Last page = App Library
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { totalPages })

    // Automatic status bar icon contrast for light vs dark Pixel wallpapers (0% idle cost)
    LaunchedEffect(wallpaperEnv.isLightWallpaper) {
        val window = (activityContext as? Activity)?.window ?: return@LaunchedEffect
        WindowInsetsControllerCompat(window, view).isAppearanceLightStatusBars = wallpaperEnv.isLightWallpaper
    }

    // Real system WallpaperManager parallax synced smoothly to HorizontalPager (0% idle cost)
    val wallpaperManager = remember(activityContext) {
        runCatching { WallpaperManager.getInstance(activityContext) }.getOrNull()
    }
    LaunchedEffect(pagerState, totalPages, settings.useBuiltInIosWallpaper, settings.useCustomWallpaper) {
        val maxIdx = (totalPages - 1).coerceAtLeast(1).toFloat()
        runCatching { wallpaperManager?.setWallpaperOffsetSteps(1f / maxIdx, 1f) }
        snapshotFlow {
            ((pagerState.currentPage + pagerState.currentPageOffsetFraction) / maxIdx).coerceIn(0f, 1f)
        }.collect { fraction ->
            if (!settings.useBuiltInIosWallpaper && !settings.useCustomWallpaper) {
                val token = view.windowToken
                if (token != null) {
                    runCatching { wallpaperManager?.setWallpaperOffsets(token, fraction, 0.5f) }
                }
            }
        }
    }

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
            dampingRatio = 1f,
            stiffness = 320f
        )
    )

    var isDraggingItem by remember { mutableStateOf(false) }

    // Live root-coordinate registry of all Home & Dock icons
    val iconBoundsRegistry = remember { mutableMapOf<String, LayoutCoordinates>() }

    // Clean native app launch & organic SpringBoard return settle (ZERO fake overlay curtains, ZERO flicker!)
    val outgoingKeyState = remember { mutableStateOf<String?>(null) }
    var outgoingAppKey by outgoingKeyState
    val landingEvent = remember { mutableStateOf<LandingIconEvent?>(null) }
    var lastLaunchedApp by remember { mutableStateOf<AppInfo?>(null) }
    var awaitingReturn by remember { mutableStateOf(false) }
    var wentBackgroundAfterLaunch by remember { mutableStateOf(false) }
    var landingTriggerId by remember { mutableIntStateOf(0) }
    val springboardReturnScale = remember { Animatable(1f) }

    // Synced pop-up progress for native in-launcher overlays (Folders, Haptic Touch, Categories)
    var folderPopProgress by remember { mutableFloatStateOf(0f) }
    var menuPopProgress by remember { mutableFloatStateOf(0f) }
    var folderMenuPopProgress by remember { mutableFloatStateOf(0f) }
    var categoryPopProgress by remember { mutableFloatStateOf(0f) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    if (awaitingReturn) {
                        wentBackgroundAfterLaunch = true
                    }
                    outgoingAppKey = null
                    scope.launch { springboardReturnScale.snapTo(1f) }
                }
                Lifecycle.Event.ON_RESUME -> {
                    outgoingAppKey = null
                    if (wentBackgroundAfterLaunch && lastLaunchedApp != null) {
                        wentBackgroundAfterLaunch = false
                        awaitingReturn = false
                        landingTriggerId++
                        landingEvent.value = lastLaunchedApp?.let { LandingIconEvent(it.key, landingTriggerId) }
                        // Subtle, organic SpringBoard settle synchronized with Pixel's system close
                        scope.launch {
                            springboardReturnScale.snapTo(1.045f)
                            springboardReturnScale.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(
                                    dampingRatio = 0.84f,
                                    stiffness = 260f
                                )
                            )
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Direct 1:1 vertical Spotlight pull-down (plus optional right-edge notification shade pull)
    var spotlightPullPx by remember { mutableFloatStateOf(0f) }
    val pullThresholdPx = with(density) { 44.dp.toPx() }
    // Read only while drawing: reading any of these in composition rebuilt this whole screen per frame
    val pullProgress = { (spotlightPullPx / pullThresholdPx).coerceIn(0f, 1f) }
    var pullReleaseJob by remember { mutableStateOf<Job?>(null) }
    val releasePull = {
        pullReleaseJob = scope.launch {
            animate(spotlightPullPx, 0f, animationSpec = spring(dampingRatio = 1f, stiffness = 420f)) { v, _ ->
                spotlightPullPx = v
            }
        }
    }
    val willOpen by remember { derivedStateOf { spotlightPullPx >= pullThresholdPx } }
    val showPullBar by remember { derivedStateOf { spotlightPullPx > pullThresholdPx * 0.06f } }

    val hasBlockingOverlay = state.isSpotlightOpen ||
        state.openFolder != null ||
        state.openCategoryLibrary != null ||
        state.contextMenuTarget != null ||
        state.folderMenuTarget != null ||
        state.isWidgetGalleryOpen ||
        state.isSettingsOpen ||
        state.folderPickerAppKey != null ||
        state.editingNoteWidgetId != null

    // Notice state.isSettingsOpen is excluded so Cristal 26 provides a crystal-clear LIVE preview above the sheet!
    val hasBlurringOverlay = state.isSpotlightOpen ||
        state.isWidgetGalleryOpen ||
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

    // One 0..1 depth drives scale, icon blur and wallpaper blur for every overlay, so nothing jumps
    val overlayAmount = animateFloatAsState(
        targetValue = if (hasBlurringOverlay) 1f else 0f,
        animationSpec = spring(dampingRatio = 1f, stiffness = 320f),
        label = "overlayAmount"
    )
    val depth = {
        maxOf(
            maxOf(overlayAmount.value, pullProgress() * 0.8f),
            maxOf(folderPopProgress, menuPopProgress),
            maxOf(folderMenuPopProgress, categoryPopProgress)
        ).coerceIn(0f, 1f)
    }

    val outgoingHomeScale = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        snapshotFlow { outgoingAppKey != null }.collectLatest { outgoing ->
            outgoingHomeScale.animateTo(
                if (outgoing) 0.965f else 1f,
                spring(dampingRatio = 0.82f, stiffness = 360f)
            )
        }
    }

    // The Dock follows the finger into the App Library instead of animating on its own halfway through
    val dockHidden = {
        (pagerState.currentPage + pagerState.currentPageOffsetFraction - (homePageCount - 1)).coerceIn(0f, 1f)
    }
    val isDockPresent by remember(homePageCount) {
        derivedStateOf {
            pagerState.currentPage + pagerState.currentPageOffsetFraction < homePageCount - 0.02f
        }
    }

    // iOS edge resistance on the first and last page
    val edgePull = remember { mutableFloatStateOf(0f) }
    val edgeConnection = remember {
        object : NestedScrollConnection {
            var release: Job? = null

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val pulled = edgePull.floatValue
                if (source != NestedScrollSource.UserInput || pulled == 0f || available.x * pulled >= 0f) {
                    return Offset.Zero
                }
                release?.cancel()
                val next = pulled + available.x
                edgePull.floatValue = if (next * pulled <= 0f) 0f else next
                return Offset(edgePull.floatValue - pulled, 0f)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || available.x == 0f) return Offset.Zero
                release?.cancel()
                edgePull.floatValue += available.x
                return Offset(available.x, 0f)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (edgePull.floatValue == 0f) return Velocity.Zero
                release = scope.launch {
                    animate(edgePull.floatValue, 0f, animationSpec = spring(dampingRatio = 1f, stiffness = 260f)) { v, _ ->
                        edgePull.floatValue = v
                    }
                }
                return available
            }
        }
    }

    val dockApps = remember(state.layout.dockAppKeys, state.appsByKey) {
        state.layout.dockAppKeys.mapNotNull { state.appsByKey[it] }
    }

    val allExistingFolders = remember(state.layout.pages) {
        state.layout.pages.flatten().filterIsInstance<HomeItem.FolderSlot>()
    }

    // Instant native launch from icon bounds using ActivityOptions.makeClipRevealAnimation
    val launchFromIcon: (AppInfo, Rect?) -> Unit = { app, rect ->
        val resolved = rect ?: iconBoundsRegistry[app.key]?.rootRectOrNull()
        lastLaunchedApp = app
        awaitingReturn = true
        wentBackgroundAfterLaunch = false
        outgoingAppKey = app.key
        viewModel.launchApp(app, activityContext, view, resolved)
        scope.launch {
            delay(500)
            if (!wentBackgroundAfterLaunch) outgoingAppKey = null
        }
    }

    val opticalMotion = rememberLiveOpticalMotion()
    opticalMotion.wallpaperShiftProvider = {
        val maxIdx = (totalPages - 1).coerceAtLeast(1).toFloat()
        val frac = ((pagerState.currentPage + pagerState.currentPageOffsetFraction) / maxIdx)
            .coerceIn(0f, 1f)
        -(frac - 0.5f) * 60f
    }
    opticalMotion.wallpaperScale = 1.12f

    CompositionLocalProvider(
        LocalWallpaperEnv provides wallpaperEnv,
        LocalOpticalMotion provides opticalMotion,
        LocalIos26IconPackEnabled provides settings.useIos26IconPack,
        LocalIconPackPackage provides settings.iconPackPackage,
        LocalSystemSnapshot provides snapshot,
        LocalIconBoundsRegistry provides iconBoundsRegistry,
        LocalLandingIconEvent provides landingEvent,
        LocalOutgoingIconKey provides outgoingKeyState,
        LocalOverscrollConfiguration provides null
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val customWallBmp = wallpaperEnv.customWallpaperBitmap
            val parallaxModifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val shiftPx = opticalMotion.wallpaperShiftProvider()
                    // BackdropShaderPack.mapFromRoot inverts exactly this transform + Crop: keep in sync
                    scaleX = opticalMotion.wallpaperScale
                    scaleY = opticalMotion.wallpaperScale
                    translationX = shiftPx
                }

            if (settings.useCustomWallpaper && customWallBmp != null) {
                Image(
                    bitmap = customWallBmp,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = parallaxModifier
                )
            } else if (settings.useBuiltInIosWallpaper) {
                Image(
                    painter = painterResource(id = R.drawable.ios26_wallpaper),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = parallaxModifier
                )
            }

            // Overlay blur of the wallpaper: fade in the copy already blurred for the glass, instead of
            // running a full-screen blur on the GPU every frame
            wallpaperEnv.shaderPack?.let { pack ->
                val frosted = remember(pack) { pack.frostBitmap.asImageBitmap() }
                Image(
                    bitmap = frosted,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .graphicsLayer {
                            alpha = maxOf(depth(), dockHidden())
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                        }
                        .then(parallaxModifier)
                )
            }

            // --- MAIN HOME + APP LIBRARY LAYER (Full height so Dock overlay NEVER causes layout jump!) ---
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val d = depth()
                        val combinedScale = (1f - 0.05f * d) * outgoingHomeScale.value * springboardReturnScale.value
                        scaleX = combinedScale
                        scaleY = combinedScale
                        translationY = spotlightPullPx * 0.32f
                        val radius = (d * 18.dp.toPx()).roundToInt()
                        renderEffect = if (radius >= 2) {
                            BlurEffect(radius.toFloat(), radius.toFloat(), TileMode.Decal)
                        } else null
                    }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .pointerInput(
                            hasBlockingOverlay,
                            state.isJiggleMode,
                            isAppLibraryPage,
                            settings.enableHaptics,
                            settings.rightSwipeNotifications
                        ) {
                            if (!hasBlockingOverlay && !state.isJiggleMode && !isAppLibraryPage) {
                                var isNotificationSwipe = false
                                var notifTriggered = false
                                detectVerticalDragGestures(
                                    onDragStart = { startOffset ->
                                        pullReleaseJob?.cancel()
                                        isNotificationSwipe = settings.rightSwipeNotifications &&
                                            startOffset.x > size.width * 0.68f
                                        notifTriggered = false
                                    },
                                    onDragEnd = {
                                        if (!isNotificationSwipe) {
                                            val shouldOpen = spotlightPullPx >= pullThresholdPx
                                            releasePull()
                                            if (shouldOpen) {
                                                if (settings.enableHaptics) {
                                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                }
                                                viewModel.openSpotlight()
                                            }
                                        }
                                        isNotificationSwipe = false
                                        notifTriggered = false
                                    },
                                    onDragCancel = {
                                        releasePull()
                                        isNotificationSwipe = false
                                        notifTriggered = false
                                    },
                                    onVerticalDrag = { _, dragAmount ->
                                        if (isNotificationSwipe) {
                                            if (!notifTriggered && dragAmount > 14f) {
                                                notifTriggered = true
                                                if (settings.enableHaptics) {
                                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                }
                                                expandSystemNotificationsPanel(activityContext)
                                            }
                                        } else if (dragAmount > 0f || spotlightPullPx > 0f) {
                                            spotlightPullPx = (spotlightPullPx + dragAmount * 0.72f)
                                                .coerceIn(0f, pullThresholdPx * 1.7f)
                                        }
                                    }
                                )
                            }
                        }
                ) {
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
                                        .liquidPress(
                                            shape = CircleShape,
                                            haptic = state.layout.settings.enableHaptics,
                                            onClick = { viewModel.setWidgetGalleryOpen(true) }
                                        )
                                        .height(34.dp),
                                    shape = CircleShape,
                                    intensity = 0.68f,
                                    elevation = 8.dp,
                                    kind = LiquidGlassKind.LENS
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
                                        .liquidPress(
                                            shape = CircleShape,
                                            haptic = state.layout.settings.enableHaptics,
                                            onClick = { viewModel.setSettingsOpen(true) }
                                        )
                                        .height(34.dp),
                                    shape = CircleShape,
                                    intensity = 0.68f,
                                    elevation = 8.dp,
                                    kind = LiquidGlassKind.LENS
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
                                    .liquidPress(
                                        shape = CircleShape,
                                        haptic = state.layout.settings.enableHaptics,
                                        onClick = { viewModel.setJiggleMode(false) }
                                    )
                                    .height(34.dp),
                                shape = CircleShape,
                                intensity = 0.72f,
                                elevation = 8.dp,
                                kind = LiquidGlassKind.LENS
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
                            .nestedScroll(edgeConnection)
                            .graphicsLayer {
                                translationX = IosMotion.rubberband(edgePull.floatValue, size.width, 0.55f)
                            }
                    ) { page ->
                        // Pages slide flat, like iOS. The old scale + alpha also forced each page through an
                        // offscreen buffer during the swipe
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
                                weather = weather,
                                mediaState = mediaState,
                                mediaController = mediaController,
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
                                onLongPressFolder = { folder, rect ->
                                    viewModel.showFolderContextMenu(page, folder, rect)
                                },
                                onLongPressEmpty = { viewModel.setJiggleMode(!state.isJiggleMode) },
                                onTapEmptyInJiggle = { viewModel.setJiggleMode(false) },
                                onSwapItems = { from, to -> viewModel.swapItemsOnPage(page, from, to) },
                                onMergeIntoFolder = { dragged, target -> viewModel.mergeAppsIntoFolder(page, dragged, target) },
                                onRemoveAppInJiggle = { app, rect ->
                                    viewModel.showContextMenu(app, page, null, isInDock = false, sourceBounds = rect)
                                },
                                onRemoveWidget = { widgetId ->
                                    val removedAndroidId = viewModel.removeWidget(widgetId)
                                    if (removedAndroidId != null) {
                                        widgetHostManager?.deleteAppWidgetId(removedAndroidId)
                                    }
                                },
                                onWidgetClick = { widget ->
                                    if (state.isJiggleMode) return@HomePageGrid
                                    when (widget.type) {
                                        BuiltInWidgetType.NOTE -> viewModel.setEditingNoteWidget(widget.id)
                                        BuiltInWidgetType.SMART_STACK -> {
                                            val weatherApp = state.allApps.firstOrNull {
                                                it.packageName.contains("weather", ignoreCase = true)
                                            }
                                            if (weatherApp != null) launchFromIcon(weatherApp, null)
                                            else viewModel.openSpotlight()
                                        }
                                        BuiltInWidgetType.MEDIA -> {
                                            val pkg = mediaState.packageName
                                            val playerApp = if (pkg != null) {
                                                state.allApps.firstOrNull { it.packageName == pkg }
                                            } else {
                                                state.allApps.firstOrNull {
                                                    it.packageName.contains("spotify", ignoreCase = true) ||
                                                        it.packageName.contains("music", ignoreCase = true)
                                                }
                                            }
                                            if (playerApp != null) launchFromIcon(playerApp, null)
                                        }
                                        BuiltInWidgetType.CLOCK -> {
                                            state.allApps.firstOrNull { it.packageName.contains("clock", ignoreCase = true) }
                                                ?.let { launchFromIcon(it, null) }
                                        }
                                        BuiltInWidgetType.CALENDAR -> {
                                            state.allApps.firstOrNull { it.packageName.contains("calendar", ignoreCase = true) }
                                                ?.let { launchFromIcon(it, null) }
                                        }
                                        BuiltInWidgetType.BATTERY -> viewModel.setSettingsOpen(true)
                                        BuiltInWidgetType.ANDROID_WIDGET -> Unit
                                    }
                                },
                                onDraggingStateChange = { dragging -> isDraggingItem = dragging }
                            )
                        } else {
                            AppLibraryPage(
                                categorizedApps = state.categorizedApps,
                                allApps = state.allApps,
                                suggestedApps = remember(state.layout.recentLaunchedKeys, state.appsByKey) {
                                    state.layout.recentLaunchedKeys.mapNotNull { state.appsByKey[it] }.take(4)
                                },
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
                                onExpandCategory = { cat, rect -> viewModel.openLibraryCategory(cat, rect) }
                            )
                        }
                    }
                }

                // Floating Liquid Glass Dock overlaid cleanly at BottomCenter (ZERO layout jump on App Library swipe!)
                if (isDockPresent) {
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
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .graphicsLayer {
                                translationY = dockHidden() * size.height
                            }
                    )
                }
            }

            // Spotlight bar while pulling down. Floats above Home: inside the column it pushed the whole
            // page down at once, and it was blurred together with the icons
            if (showPullBar && !state.isSpotlightOpen) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 6.dp)
                        .graphicsLayer {
                            val pull = pullProgress()
                            alpha = pull
                            scaleX = 0.86f + 0.14f * pull
                            scaleY = 0.86f + 0.14f * pull
                        },
                    contentAlignment = Alignment.Center
                ) {
                    LiquidGlassSurface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp),
                        shape = RoundedCornerShape(20.dp),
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
                                text = if (willOpen) "Suelta para abrir Spotlight" else "Desliza para buscar…",
                                color = Color.White.copy(alpha = 0.82f),
                                fontSize = 14.sp
                            )
                        }
                    }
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

            // --- OVERLAY 2: EXPANDED APP LIBRARY CATEGORY ---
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
                mathResult = remember(state.spotlightQuery) { state.spotlightMathResult },
                filteredApps = remember(state.spotlightQuery, state.allApps, state.layout.recentLaunchedKeys) {
                    state.spotlightFilteredApps
                },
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

            // --- OVERLAY 4: HAPTIC TOUCH APP CONTEXT MENU ---
            HapticTouchMenuOverlay(
                target = state.contextMenuTarget,
                iconCache = viewModel.iconCache,
                iconStyle = settings.iconStyle,
                tintColor = tintColor,
                glassIntensity = settings.glassIntensity,
                onProgressChanged = { p -> menuPopProgress = p },
                onDismiss = { viewModel.dismissContextMenu() },
                onShortcutClick = { viewModel.launchShortcut(it) },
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
                onMoveToNextPage = state.contextMenuTarget?.let { t ->
                    if (t.pageIndex != null && t.folderId == null && !t.isInDock) {
                        { viewModel.moveAppToNextPage(t.pageIndex, t.app.key) }
                    } else null
                },
                onRemoveFromHome = state.contextMenuTarget?.let { t ->
                    if (t.isOnHomeScreen) {
                        { viewModel.removeAppFromHome(t.app.key) }
                    } else null
                },
                onAddToHome = state.contextMenuTarget?.let { t ->
                    if (!t.isOnHomeScreen) {
                        { viewModel.addAppToHome(t.app.key, clampedHomePage) }
                    } else null
                },
                onOpenLauncherSettings = { viewModel.setSettingsOpen(true) },
                onAppInfo = {
                    state.contextMenuTarget?.let { viewModel.openAppInfo(it.app.packageName) }
                },
                onUninstall = {
                    state.contextMenuTarget?.let { viewModel.uninstallApp(it.app.packageName) }
                }
            )

            // --- OVERLAY 4b: FOLDER CONTEXT MENU ---
            FolderContextMenuOverlay(
                target = state.folderMenuTarget,
                glassIntensity = settings.glassIntensity,
                onProgressChanged = { p -> folderMenuPopProgress = p },
                onDismiss = { viewModel.dismissFolderContextMenu() },
                onOpenAndRename = {
                    state.folderMenuTarget?.let { t ->
                        viewModel.openFolder(t.pageIndex, t.folder.id, t.sourceBounds)
                    }
                },
                onEditHomeScreen = { viewModel.setJiggleMode(true) },
                onDissolveFolder = {
                    state.folderMenuTarget?.let { t ->
                        viewModel.dissolveFolder(t.pageIndex, t.folder.id)
                    }
                }
            )

            // --- OVERLAY 5: LIQUID GLASS CUSTOMIZATION SHEET (LIVE PREVIEW) ---
            CustomizeLauncherOverlay(
                visible = state.isSettingsOpen,
                settings = settings,
                installedIconPacks = state.installedIconPacks,
                onDismiss = { viewModel.setSettingsOpen(false) },
                onUpdateSettings = { viewModel.updateSettings(it) },
                onPickCustomWallpaper = onPickCustomWallpaper,
                onSetDefaultLauncher = {
                    viewModel.setSettingsOpen(false)
                    onRequestDefaultLauncher()
                },
                hasLayoutBackup = state.hasLayoutBackup,
                onTidyHome = { viewModel.tidyHome() },
                onRestoreHome = { viewModel.restorePreviousHome() }
            )

            // --- OVERLAY 6: WIDGET GALLERY ---
            WidgetGalleryOverlay(
                visible = state.isWidgetGalleryOpen,
                currentPage = clampedHomePage,
                onDismiss = { viewModel.setWidgetGalleryOpen(false) },
                onAddWidget = { type, size, pageIdx -> viewModel.addWidget(type, size, pageIdx) },
                onAddAndroidWidget = onRequestAddAndroidWidget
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
}
