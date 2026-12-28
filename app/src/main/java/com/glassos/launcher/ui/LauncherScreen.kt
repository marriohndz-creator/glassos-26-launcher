package com.glassos.launcher.ui

import com.glassos.launcher.ui.sheets.AppLookOverlay
import com.glassos.launcher.system.accent
import android.appwidget.AppWidgetProviderInfo
import com.glassos.launcher.ui.sheets.WidgetOptionsOverlay
import com.glassos.launcher.ui.widgets.visibleMember
import android.widget.Toast
import com.glassos.launcher.search.HitAction
import com.glassos.launcher.ui.spotlight.LocalSpotlightApps
import com.glassos.launcher.ui.spotlight.SearchSource
import androidx.compose.ui.platform.LocalConfiguration
import com.glassos.launcher.ui.theme.LocalFullEffects
import com.glassos.launcher.system.SystemWallpaper
import com.glassos.launcher.system.HomeReturnTargets
import androidx.compose.runtime.rememberUpdatedState
import android.os.Build
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import androidx.compose.ui.unit.Velocity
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
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.layout.onGloballyPositioned
import com.glassos.launcher.ui.home.HomeDrag
import com.glassos.launcher.ui.home.CarriedPiece
import com.glassos.launcher.ui.home.carriesHomePieces
import com.glassos.launcher.ui.home.homeIconSize
import com.glassos.launcher.ui.components.IosFolderTile
import com.glassos.launcher.ui.widgets.IosWidgetCard
import com.glassos.launcher.ui.spotlight.AppTile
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
import androidx.core.view.WindowInsetsCompat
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
import com.glassos.launcher.ui.library.CategoryEditorOverlay
import com.glassos.launcher.ui.library.CategoryPickerOverlay
import com.glassos.launcher.ui.library.HiddenAppsOverlay
import com.glassos.launcher.ui.library.LibraryGroup
import com.glassos.launcher.ui.library.UnusedAppsOverlay
import com.glassos.launcher.ui.library.libraryCategories
import com.glassos.launcher.ui.library.libraryGroups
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
import com.glassos.launcher.viewmodel.CategoryEdit
import com.glassos.launcher.viewmodel.LauncherViewModel
import com.glassos.launcher.viewmodel.LibraryPanel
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
    homeReturnTargets: HomeReturnTargets,
    onRequestDefaultLauncher: () -> Unit,
    onPickCustomWallpaper: () -> Unit,
    onPickIconPhoto: () -> Unit,
    onToggleSearchSource: (SearchSource, Boolean) -> Unit,
    onRequestAddAndroidWidget: (AppWidgetProviderInfo, Int) -> Unit,
    hasPhoneLock: () -> Boolean,
    onOpenHiddenApps: () -> Unit,
    onGrantUsageAccess: () -> Unit,
    onUninstallApps: (List<AppInfo>) -> Unit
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
    val tintColor = if (settings.wallpaperTint) remember(wallpaperEnv.primary, wallpaperEnv.secondary) { wallpaperEnv.accent(bright = true) }
    else remember(settings.tintColorArgb) { Color(settings.tintColorArgb) }
    val drag = remember { HomeDrag() }
    // While something is in the air, Home shows how it would end up
    val home = drag.shown ?: state.layout
    val homePageCount = home.pages.size.coerceAtLeast(1)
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
        // The 1 px threshold ends the settle on time. Without it the invisible tail of the spring kept the
        // pager "scrolling" and swallowed taps made right after a swipe
        snapAnimationSpec = spring(
            dampingRatio = 1f,
            stiffness = 320f,
            visibilityThreshold = 1f
        )
    )

    val homeGrid = remember(
        settings.columns, settings.rows, settings.showLabels, settings.largeIcons, settings.iconScale, settings.labelScale
    ) { viewModel.gridFor(settings) }
    LaunchedEffect(homeGrid.rows, state.isLoaded) { viewModel.fitHome() }
    drag.pager = pagerState
    drag.grid = homeGrid
    drag.density = density
    drag.iconSize = homeIconSize(settings)
    drag.home = state.layout
    drag.appsByKey = state.appsByKey
    LaunchedEffect(state.isJiggleMode) { if (!state.isJiggleMode) drag.chosen = emptySet() }
    DisposableEffect(viewModel, pagerState) {
        viewModel.onPagesKept = { kept ->
            val now = pagerState.currentPage
            // Past the pages is the App Library
            val target = kept.count { it < now }.coerceAtMost(if (now >= drag.home.pages.size) kept.size else kept.lastIndex)
            if (target != now) pagerState.requestScrollToPage(target)
        }
        viewModel.onShowPage = { page ->
            if (page != pagerState.currentPage) scope.launch {
                withFrameNanos { }
                pagerState.animateScrollToPage(page, animationSpec = IosMotion.fluid())
            }
        }
        viewModel.onForgetWidgets = { ids -> ids.forEach { widgetHostManager?.deleteAppWidgetId(it) } }
        onDispose {
            viewModel.onPagesKept = null
            viewModel.onShowPage = null
            viewModel.onForgetWidgets = null
        }
    }

    // Live root-coordinate registry of all Home & Dock icons
    val iconBoundsRegistry = remember { IconRegistry() }
    val homeMotion = remember { HomeMotion(scope) }

    // Clean native app launch & organic SpringBoard return settle (ZERO fake overlay curtains, ZERO flicker!)
    val outgoingKeyState = remember { mutableStateOf<String?>(null) }
    var outgoingAppKey by outgoingKeyState
    val landingEvent = remember { mutableStateOf<LandingIconEvent?>(null) }
    var lastLaunchedApp by remember { mutableStateOf<AppInfo?>(null) }
    var awaitingReturn by remember { mutableStateOf(false) }
    var wentBackgroundAfterLaunch by remember { mutableStateOf(false) }
    var landingTriggerId by remember { mutableIntStateOf(0) }

    // Synced pop-up progress for native in-launcher overlays (Folders, Haptic Touch, Categories)
    var folderPopProgress by remember { mutableFloatStateOf(0f) }
    var menuPopProgress by remember { mutableFloatStateOf(0f) }
    var folderMenuPopProgress by remember { mutableFloatStateOf(0f) }
    var categoryPopProgress by remember { mutableFloatStateOf(0f) }

    val latestLayout by rememberUpdatedState(state.layout)

    // An app rests in its own icon if that is on screen, otherwise in the folder that holds it
    fun placeKeyFor(packageName: String): String? {
        val last = lastLaunchedApp?.takeIf { it.packageName == packageName }?.key
        val keys = listOfNotNull(last) + latestLayout.run {
            dockAppKeys + pages.flatten().flatMap { item ->
                when (item) {
                    is HomeItem.AppSlot -> listOf(item.appKey)
                    is HomeItem.FolderSlot -> item.appKeys
                }
            }
        }.filter { it.substringBefore('/') == packageName }
        keys.firstOrNull { iconBoundsRegistry.visibleRect(it) != null }?.let { return it }
        return latestLayout.pages.flatten().filterIsInstance<HomeItem.FolderSlot>()
            .firstOrNull { folder -> folder.appKeys.any { it.substringBefore('/') == packageName } }
            ?.let { "folder:" + it.id }
            ?.takeIf { iconBoundsRegistry.visibleRect(it) != null }
    }

    fun landInIcon() {
        val app = lastLaunchedApp ?: return
        if (!awaitingReturn) return
        awaitingReturn = false
        landingTriggerId++
        landingEvent.value = LandingIconEvent(app.key, landingTriggerId)
    }

    DisposableEffect(lifecycleOwner, homeReturnTargets) {
        homeReturnTargets.resolve = { packageName ->
            placeKeyFor(packageName)?.let { iconBoundsRegistry.restingRect(it, homeMotion.homeScale) }
        }
        homeReturnTargets.onArrived = { landInIcon() }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    wentBackgroundAfterLaunch = true
                    outgoingAppKey = null
                    homeMotion.parkBehindApp()
                }
                Lifecycle.Event.ON_START -> {
                    outgoingAppKey = null
                    if (wentBackgroundAfterLaunch) {
                        wentBackgroundAfterLaunch = false
                        val origin = lastLaunchedApp?.takeIf { awaitingReturn }
                            ?.let { placeKeyFor(it.packageName) }
                            ?.let { iconBoundsRegistry.visibleRect(it) }
                        homeMotion.settle(origin?.let { Offset(it.exactCenterX(), it.exactCenterY()) })
                        scope.launch {
                            // The system tells us when the app reaches its icon; this covers button navigation
                            delay(if (homeReturnTargets.isFlying) 700 else 220)
                            landInIcon()
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            homeReturnTargets.resolve = null
            homeReturnTargets.onArrived = null
        }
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
    // One 0..1 for the whole of Spotlight: the pull moves it with the finger, and opening continues from there
    val spotlightOpening = remember { Animatable(0f) }
    LaunchedEffect(state.isSpotlightOpen) {
        spotlightOpening.animateTo(
            if (state.isSpotlightOpen) 1f else 0f,
            if (state.isSpotlightOpen) IosMotion.spotlight() else IosMotion.standard()
        )
    }
    val spotlightProgress = { maxOf(spotlightOpening.value, pullProgress() * 0.55f) }
    // The Dock makes room for the search bar
    val dockAway = { (spotlightProgress() * 1.4f).coerceIn(0f, 1f) }
    val pillRect = remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }

    val hasBlockingOverlay = state.isSpotlightOpen ||
        state.openFolder != null ||
        state.openCategoryLibrary != null ||
        state.contextMenuTarget != null ||
        state.folderMenuTarget != null ||
        state.isWidgetGalleryOpen ||
        state.isSettingsOpen ||
        state.folderPickerAppKey != null ||
        state.categoryPickerAppKey != null ||
        state.categoryEdit != null ||
        state.libraryPanel != null ||
        state.widgetOptionsId != null ||
        state.lookAppKey != null ||
        state.editingNoteWidgetId != null

    // Notice state.isSettingsOpen is excluded so Cristal 26 provides a crystal-clear LIVE preview above the sheet!
    val hasBlurringOverlay = state.isSpotlightOpen ||
        state.isWidgetGalleryOpen ||
        state.folderPickerAppKey != null ||
        state.categoryPickerAppKey != null ||
        state.categoryEdit != null ||
        state.libraryPanel != null ||
        state.editingNoteWidgetId != null

    // Smoothly return to Page 0 when pressing Home button/gesture while already on Launcher
    LaunchedEffect(homePressEvents) {
        homePressEvents.collect {
            outgoingAppKey = null
            drag.cancel()
            viewModel.handleBackPress()
            viewModel.closeSpotlight()
            viewModel.closeFolder()
            viewModel.editCategory(null)
            viewModel.openLibraryPanel(null)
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
        animationSpec = IosMotion.standard(),
        label = "overlayAmount"
    )
    val depth = {
        maxOf(
            maxOf(overlayAmount.value, pullProgress() * 0.8f),
            maxOf(folderPopProgress, menuPopProgress),
            maxOf(folderMenuPopProgress, categoryPopProgress)
        ).coerceIn(0f, 1f)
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

    val dockApps = remember(home.dockAppKeys, state.appsByKey) {
        home.dockAppKeys.mapNotNull { state.appsByKey[it] }
    }

    val allExistingFolders = remember(state.layout.pages) {
        state.layout.pages.flatten().filterIsInstance<HomeItem.FolderSlot>()
    }

    // The system animates the app window out of the icon; Home recedes behind it at the same time
    val launchJob = remember { mutableStateOf<Job?>(null) }
    // ---- App Library ----
    val library = state.layout.library
    val libraryCategories = remember(state.allApps, library, state.layout.usage) {
        libraryCategories(state.allApps, library, state.layout.usage)
    }
    val libraryGroups = remember(libraryCategories, state.badgesByPackage, settings.enableBadges) {
        libraryGroups(
            libraryCategories, state.allApps, if (settings.enableBadges) state.badgesByPackage else emptyMap()
        )
    }
    val hiddenApps = remember(library.hidden, state.appsByKey) { library.hidden.mapNotNull { state.appsByKey[it] } }
    val unusedFound by viewModel.unused.collectAsState()
    val unused = remember(unusedFound, state.allApps) {
        val here = state.allApps.mapTo(HashSet()) { it.key }
        unusedFound.copy(apps = unusedFound.apps.filter { it.app.key in here })
    }
    LaunchedEffect(pagerState.settledPage, homePageCount) {
        if (pagerState.settledPage == homePageCount) viewModel.refreshUnused()
    }
    val launcherSince = remember {
        runCatching { activityContext.packageManager.getPackageInfo(activityContext.packageName, 0).firstInstallTime }.getOrDefault(0L)
    }
    // Installed in the last two weeks and still waiting to be opened. What came before the launcher is not new.
    val newApps = remember(state.allApps, state.layout.usage) {
        val since = maxOf(launcherSince, System.currentTimeMillis() - 14L * 86_400_000L)
        state.allApps.filter {
            it.installedAt > since && it.key !in state.layout.usage && it.key !in state.layout.recentLaunchedKeys
        }.map { it.key }.toSet()
    }

    val launchFromIcon: (AppInfo, Rect?) -> Unit = { app, rect ->
        launchJob.value?.cancel()
        val resolved = rect ?: iconBoundsRegistry.visibleRect(app.key)
        lastLaunchedApp = app
        awaitingReturn = true
        wentBackgroundAfterLaunch = false
        outgoingAppKey = app.key
        homeMotion.push()
        launchJob.value = scope.launch {
            // The system plays its window animation at its own fixed speed, so the icon swells first and
            // is already growing when the app comes out of it
            if (settings.popOpenAnimation) delay(LAUNCH_SWELL_MS)
            viewModel.launchApp(app, activityContext, view, resolved)
            delay(1100)
            // The app never came to the front (disabled, cancelled...): bring Home back
            if (!wentBackgroundAfterLaunch && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                outgoingAppKey = null
                awaitingReturn = false
                homeMotion.settle(null)
            }
        }
    }

    val opticalMotion = rememberLiveOpticalMotion()
    val screenWidthPx = with(density) { LocalConfiguration.current.screenWidthDp.dp.toPx() }
    // Glides when a page is added or goes away, instead of making the wallpaper jump
    val pageSpan = animateFloatAsState((totalPages - 1).coerceAtLeast(1).toFloat(), IosMotion.standard(), label = "pageSpan")
    opticalMotion.pageProvider = {
        val maxIdx = pageSpan.value.coerceAtLeast(1f)
        ((pagerState.currentPage + pagerState.currentPageOffsetFraction) / maxIdx).coerceIn(0f, 1f)
    }
    opticalMotion.wallpaperShiftProvider = {
        (0.5f - opticalMotion.pageProvider()) * 2f * SystemWallpaper.PAGE_SHIFT * screenWidthPx
    }
    opticalMotion.wallpaperScaleProvider = {
        SystemWallpaper.SCALE_IN_FRONT +
            (SystemWallpaper.SCALE_BEHIND_APP - SystemWallpaper.SCALE_IN_FRONT) * homeMotion.appDepth.value
    }
    val canBlur = LocalFullEffects.current && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    CompositionLocalProvider(
        LocalWallpaperEnv provides wallpaperEnv,
        LocalOpticalMotion provides opticalMotion,
        LocalIos26IconPackEnabled provides settings.useIos26IconPack,
        LocalIconPackPackage provides settings.iconPackPackage,
        LocalSystemSnapshot provides snapshot,
        LocalIconBoundsRegistry provides iconBoundsRegistry,
        LocalSpotlightApps provides remember(state.allApps) {
            state.allApps.asReversed().associateBy { it.packageName }
        },
        LocalLandingIconEvent provides landingEvent,
        LocalOutgoingIconKey provides outgoingKeyState,
        LocalHomeMotion provides homeMotion,
        LocalOverscrollConfiguration provides null
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val customWallBmp = wallpaperEnv.customWallpaperBitmap
            val parallaxModifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val shiftPx = opticalMotion.wallpaperShiftProvider()
                    // BackdropShaderPack.mapFromRoot inverts exactly this transform + Crop: keep in sync
                    val wallScale = opticalMotion.wallpaperScaleProvider()
                    scaleX = wallScale
                    scaleY = wallScale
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
                            alpha = maxOf(depth(), dockHidden(), homeMotion.appDepth.value.coerceIn(0f, 1f) * 0.8f)
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                        }
                        .then(parallaxModifier)
                )
            }

            // --- MAIN HOME + APP LIBRARY LAYER (Full height so Dock overlay NEVER causes layout jump!) ---
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { drag.layer = it }
                    .carriesHomePieces(
                        drag = drag,
                        enabled = !hasBlockingOverlay && !isAppLibraryPage,
                        editing = state.isJiggleMode,
                        haptics = settings.enableHaptics,
                        onLift = { viewModel.setJiggleMode(true) },
                        onDrop = {
                            drag.drop(scope, view, settings.enableHaptics) { viewModel.commitHome(it) }
                        }
                    )
                    .graphicsLayer {
                        val d = depth()
                        val combinedScale = (1f - 0.05f * d) * homeMotion.homeScale
                        scaleX = combinedScale
                        scaleY = combinedScale
                        translationY = spotlightPullPx * 0.32f
                        val away = homeMotion.appDepth.value.coerceIn(0f, 1f)
                        // No live blur behind an opening app: a full-screen blur is the costliest thing we could
                        // draw at the very moment that must not drop a frame. Scale and fade carry the depth.
                        val radius = (d * 18f).dp.toPx().roundToInt()
                        // Without live blur (before Android 12, low-memory phones) Home fades back instead
                        alpha = (if (canBlur) 1f else 1f - 0.72f * d) * (1f - 0.40f * away) *
                            // Search results are read over this, so what is behind steps well back
                            (1f - (if (canBlur) 0.55f else 1f) * spotlightProgress().coerceIn(0f, 1f))
                        renderEffect = if (canBlur && radius >= 2) {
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
                                            if (shouldOpen) {
                                                val reached = spotlightProgress()
                                                scope.launch { spotlightOpening.snapTo(reached) }
                                            }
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

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (state.canUndo) LiquidGlassSurface(
                                modifier = Modifier
                                    .liquidPress(
                                        shape = CircleShape,
                                        haptic = settings.enableHaptics,
                                        onClick = {
                                            viewModel.undoEdit()
                                            val last = viewModel.uiState.value.layout.pages.lastIndex.coerceAtLeast(0)
                                            if (pagerState.currentPage > last) pagerState.requestScrollToPage(last)
                                        }
                                    )
                                    .size(34.dp),
                                shape = CircleShape,
                                intensity = 0.68f,
                                elevation = 8.dp,
                                kind = LiquidGlassKind.LENS
                            ) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                                        contentDescription = "Deshacer",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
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
                    }

                    // 120Hz Zero-Recomposition Horizontal Pager
                    HorizontalPager(
                        state = pagerState,
                        flingBehavior = iosFlingBehavior,
                        userScrollEnabled = drag.held == null && !hasBlockingOverlay,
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
                            val pageItems = home.pages.getOrElse(page) { emptyList() }
                            val pageWidgets = remember(home.widgets, page) {
                                home.widgets.filter { it.pageIndex == page }
                            }
                            HomePageGrid(
                                pageIndex = page,
                                grid = homeGrid,
                                drag = drag,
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
                                onDoubleTapEmpty = { viewModel.setSettingsOpen(true, onScenes = true) },
                                tintColor = tintColor,
                                onRemoveAppInJiggle = { app, rect ->
                                    viewModel.showContextMenu(app, page, null, isInDock = false, sourceBounds = rect)
                                },
                                onRemoveWidget = { viewModel.removeWidget(it) },
                                onHomeChanged = { viewModel.commitHome(it) },
                                onWidgetClick = { widget ->
                                    if (state.isJiggleMode) {
                                        viewModel.openWidgetOptions(widget.id)
                                        return@HomePageGrid
                                    }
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
                                }
                            )
                        } else {
                            AppLibraryPage(
                                groups = libraryGroups,
                                categories = libraryCategories,
                                hiddenCount = hiddenApps.size,
                                unused = unused,
                                allApps = state.allApps,
                                usage = state.layout.usage,
                                // Looked up again on every visit: the hour may have changed
                                suggestedApps = remember(state.layout.usage, state.appsByKey, pagerState.settledPage) {
                                    viewModel.search.suggest(
                                        state.allApps, state.layout.recentLaunchedKeys, state.layout.usage,
                                        java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
                                    ).take(4)
                                },
                                newApps = newApps,
                                search = viewModel.search,
                                onPage = pagerState.settledPage == page,
                                covered = hasBlockingOverlay,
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
                                onExpandGroup = { id, rect -> viewModel.openLibraryCategory(id, rect) },
                                onMoveApp = { app, id -> viewModel.moveToCategory(app.key, id) },
                                onPickCategory = { viewModel.pickCategoryFor(it.key) },
                                onEditCategory = { viewModel.editCategory(it) },
                                onOpenHidden = onOpenHiddenApps,
                                onOpenUnused = { viewModel.openLibraryPanel(LibraryPanel.UNUSED) },
                                onRun = { action ->
                                    if (!viewModel.runHit(activityContext, action)) {
                                        Toast.makeText(activityContext, "Tu teléfono no tiene una app para esto", Toast.LENGTH_SHORT).show()
                                    }
                                }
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
                        chosen = drag.chosen,
                        heldKeys = drag.held?.keys.orEmpty(),
                        onIconsPlaced = { drag.dock = it },
                        onSearchPillClick = { viewModel.openSpotlight() },
                        onLaunchApp = { app, rect ->
                            if (state.isJiggleMode) drag.choose(app.key) else launchFromIcon(app, rect)
                        },
                        onLongPressApp = { app, rect ->
                            if (!state.isJiggleMode) viewModel.showContextMenu(app, null, null, isInDock = true, sourceBounds = rect)
                        },
                        onRemoveFromDock = { app -> viewModel.toggleDockApp(app.key) },
                        onPillPlaced = { if (spotlightProgress() < 0.01f) pillRect.value = it },
                        pillHidden = { spotlightProgress() > 0.002f },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .graphicsLayer {
                                translationY = maxOf(dockHidden(), dockAway()) * size.height +
                                    homeMotion.dockDrop() * 26.dp.toPx()
                            }
                    )
                }

                CarriedPiece(drag, settings.enableHaptics, scope) { piece ->
                    val widget = piece.widget
                    if (widget != null) IosWidgetCard(
                        widget = remember(widget) { widget.visibleMember() },
                        snapshot = snapshot,
                        weather = weather,
                        mediaState = mediaState,
                        mediaController = mediaController,
                        glassIntensity = settings.glassIntensity,
                        onClick = {},
                        modifier = Modifier.fillMaxSize()
                    ) else when (val item = piece.items.first()) {
                        is HomeItem.AppSlot -> state.appsByKey[item.appKey]?.let {
                            AppTile(it, homeIconSize(settings), viewModel.iconCache, settings.iconStyle, tintColor, settings.glassIntensity)
                        }
                        is HomeItem.FolderSlot -> IosFolderTile(
                            folder = item,
                            appsByKey = state.appsByKey,
                            iconCache = viewModel.iconCache,
                            iconStyle = settings.iconStyle,
                            tintColor = tintColor,
                            glassIntensity = settings.glassIntensity,
                            iconSize = homeIconSize(settings),
                            showLabel = false,
                            onClick = {},
                            onLongClick = {}
                        )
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
            // Still filled while it shrinks back into its square
            val lastGroup = remember { arrayOfNulls<LibraryGroup>(1) }
            val openGroup = libraryGroups.firstOrNull { it.id == openCat?.id }
            if (openGroup != null) lastGroup[0] = openGroup
            val categoryApps = lastGroup[0]?.apps.orEmpty()
            ExpandedCategoryOverlay(
                title = openGroup?.title,
                newApps = newApps,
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
            val rankedApps = remember(state.spotlightQuery, state.allApps, state.isSpotlightOpen) {
                viewModel.search.rankApps(state.spotlightQuery, state.allApps, state.layout.usage)
            }
            SpotlightOverlay(
                isOpen = state.isSpotlightOpen,
                progress = spotlightProgress,
                pillRect = { pillRect.value },
                query = state.spotlightQuery,
                mathResult = remember(state.spotlightQuery) { state.spotlightMathResult },
                apps = rankedApps,
                // Chosen when it opens; they must not shuffle under the finger
                suggestions = remember(state.isSpotlightOpen, state.allApps) {
                    viewModel.search.suggest(
                        state.allApps, state.layout.recentLaunchedKeys, state.layout.usage,
                        java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
                    )
                },
                hits = state.spotlightHits,
                web = state.spotlightWeb,
                webOn = settings.searchWeb,
                places = remember(state.spotlightQuery, state.allApps) { viewModel.search.places(state.spotlightQuery) },
                topShortcuts = remember(rankedApps.firstOrNull()?.first?.packageName, state.spotlightHits) {
                    rankedApps.firstOrNull()?.first?.let { viewModel.search.shortcutsOf(it.packageName) }.orEmpty()
                },
                sourcesOff = remember(settings.searchContacts, settings.searchCalendar, settings.searchMusic, settings.searchWeb) {
                    listOfNotNull(
                        SearchSource.CONTACTS.takeUnless { settings.searchContacts },
                        SearchSource.CALENDAR.takeUnless { settings.searchCalendar },
                        SearchSource.MUSIC.takeUnless { settings.searchMusic },
                        SearchSource.WEB.takeUnless { settings.searchWeb }
                    )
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
                onClearRecents = { viewModel.clearRecentSearches() },
                onTurnOnSource = { onToggleSearchSource(it, true) },
                onRun = { action ->
                    if (viewModel.runHit(activityContext, action)) {
                        if (action != HitAction.ToggleTorch) scope.launch {
                            delay(500)
                            viewModel.closeSpotlight()
                        }
                    } else {
                        Toast.makeText(activityContext, "Tu teléfono no tiene una app para esto", Toast.LENGTH_SHORT).show()
                    }
                },
                onDismiss = { viewModel.closeSpotlight() },
                onLaunchApp = launchFromIcon,
                onLongPressApp = { app, rect ->
                    viewModel.showContextMenu(app, null, null, isInDock = false, sourceBounds = rect)
                }
            )

            // --- OVERLAY 3b: HIDDEN AND UNUSED APPS ---
            HiddenAppsOverlay(
                visible = state.libraryPanel == LibraryPanel.HIDDEN,
                apps = hiddenApps,
                hasLock = remember(state.libraryPanel) { hasPhoneLock() },
                iconCache = viewModel.iconCache,
                iconStyle = settings.iconStyle,
                tintColor = tintColor,
                glassIntensity = settings.glassIntensity,
                enableHaptics = settings.enableHaptics,
                onDismiss = { viewModel.openLibraryPanel(null) },
                onLaunchApp = launchFromIcon,
                onLongPressApp = { app, rect ->
                    viewModel.showContextMenu(app, null, null, isInDock = false, sourceBounds = rect)
                }
            )
            UnusedAppsOverlay(
                visible = state.libraryPanel == LibraryPanel.UNUSED,
                report = unused,
                iconCache = viewModel.iconCache,
                iconStyle = settings.iconStyle,
                tintColor = tintColor,
                glassIntensity = settings.glassIntensity,
                onDismiss = { viewModel.openLibraryPanel(null) },
                onGrant = onGrantUsageAccess,
                onUninstall = onUninstallApps
            )

            // The keyboard is another window and would cover the menu of an app found by searching
            LaunchedEffect(state.contextMenuTarget != null) {
                val window = (activityContext as? Activity)?.window
                if (state.contextMenuTarget != null && window != null) {
                    WindowInsetsControllerCompat(window, view).hide(WindowInsetsCompat.Type.ime())
                }
            }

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
                onMoveToCategory = { state.contextMenuTarget?.let { viewModel.pickCategoryFor(it.app.key) } },
                isHidden = state.contextMenuTarget?.app?.key.let { key ->
                    // The menu outlives its target while it closes
                    val last = remember { mutableStateOf(false) }
                    if (key != null) last.value = key in library.hidden
                    last.value
                },
                onSetHidden = { hide ->
                    state.contextMenuTarget?.let {
                        viewModel.setAppHidden(it.app.key, hide)
                        if (hide) Toast.makeText(
                            activityContext, "${it.app.label} está en Apps ocultas, al final de la biblioteca", Toast.LENGTH_LONG
                        ).show()
                    }
                },
                onChangeLook = { state.contextMenuTarget?.let { viewModel.openAppLook(it.app.key) } },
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
                scenes = state.scenes,
                sceneId = state.layout.sceneId,
                startOnScenes = state.settingsOnScenes,
                maxRows = remember(settings) { viewModel.gridFor(settings.copy(rows = null)).rows },
                wallpaperColor = remember(wallpaperEnv.primary, wallpaperEnv.secondary) { wallpaperEnv.accent(bright = true) },
                onSaveScene = { viewModel.saveScene(it) },
                onUseScene = { viewModel.useScene(it) },
                onDeleteScene = { viewModel.deleteScene(it) },
                onDismiss = { viewModel.setSettingsOpen(false) },
                onUpdateSettings = { viewModel.updateSettings(it) },
                onPickCustomWallpaper = onPickCustomWallpaper,
                onSetDefaultLauncher = {
                    viewModel.setSettingsOpen(false)
                    onRequestDefaultLauncher()
                },
                hasLayoutBackup = state.hasLayoutBackup,
                onTidyHome = { viewModel.tidyHome() },
                onRestoreHome = { viewModel.restorePreviousHome() },
                onToggleSearchSource = onToggleSearchSource,
                hasYouTubeKey = viewModel.web.hasYouTubeKey.collectAsState().value,
                onConnectYouTube = { pasted, done -> viewModel.connectYouTube(pasted, done) },
                onDisconnectYouTube = { viewModel.web.disconnectYouTube() }
            )

            // --- OVERLAY 6: WIDGET GALLERY ---
            WidgetGalleryOverlay(
                visible = state.isWidgetGalleryOpen,
                gridCols = homeGrid.cols,
                onDismiss = { viewModel.setWidgetGalleryOpen(false) },
                onAdd = { type, w, h -> viewModel.addWidget(type, w, h, clampedHomePage) },
                onAddAndroid = { onRequestAddAndroidWidget(it, clampedHomePage) }
            ) { sample ->
                IosWidgetCard(
                    widget = sample, snapshot = snapshot, weather = weather, mediaState = mediaState,
                    mediaController = mediaController, glassIntensity = settings.glassIntensity,
                    onClick = {}, modifier = Modifier.fillMaxSize()
                )
            }

            // --- OVERLAY 6b: ONE WIDGET'S OPTIONS (it changes live behind the sheet) ---
            val optionsPile = state.layout.widgets.firstOrNull { w -> w.members().any { it.id == state.widgetOptionsId } }
            WidgetOptionsOverlay(
                widget = optionsPile?.members()?.firstOrNull { it.id == state.widgetOptionsId },
                cols = optionsPile?.let(homeGrid::widthOf) ?: 0,
                rows = optionsPile?.let(homeGrid::heightOf) ?: 0,
                gridCols = homeGrid.cols,
                isInPile = optionsPile?.stack?.isNotEmpty() == true,
                onDismiss = { viewModel.openWidgetOptions(null) },
                onChange = { tag, change -> state.widgetOptionsId?.let { viewModel.changeWidget(it, tag, change) } },
                onResize = { w, h -> state.widgetOptionsId?.let { viewModel.resizeWidget(it, w, h) } },
                onTakeOut = { state.widgetOptionsId?.let { viewModel.takeOutOfPile(it) } },
                onRemove = {
                    state.widgetOptionsId?.let { viewModel.removeWidget(it) }
                    viewModel.openWidgetOptions(null)
                }
            )

            // --- OVERLAY 6c: ONE APP'S ICON AND NAME ---
            AppLookOverlay(
                app = state.lookAppKey?.let { state.appsByKey[it] },
                packs = state.installedIconPacks,
                iconCache = viewModel.iconCache,
                iconStyle = settings.iconStyle,
                tintColor = tintColor,
                glassIntensity = settings.glassIntensity,
                onDismiss = { viewModel.openAppLook(null) },
                onRename = { name -> state.lookAppKey?.let { viewModel.renameApp(it, name) } },
                onIcon = { spec -> state.lookAppKey?.let { viewModel.setAppIcon(it, spec) } },
                onPickPhoto = onPickIconPhoto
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

            CategoryPickerOverlay(
                app = state.categoryPickerAppKey?.let { state.appsByKey[it] },
                groups = libraryCategories,
                onDismiss = { viewModel.pickCategoryFor(null) },
                onPick = { group -> state.categoryPickerAppKey?.let { viewModel.moveToCategory(it, group.id) } },
                onCreate = { viewModel.editCategory(CategoryEdit(null, state.categoryPickerAppKey)) }
            )
            CategoryEditorOverlay(
                edit = state.categoryEdit,
                currentName = libraryCategories.firstOrNull { it.id == state.categoryEdit?.id }?.title.orEmpty(),
                isOwn = library.custom.any { it.id == state.categoryEdit?.id },
                isRenamed = state.categoryEdit?.id in library.names,
                onDismiss = { viewModel.editCategory(null) },
                onSave = { name -> state.categoryEdit?.let { viewModel.saveCategory(it, name) } },
                onDelete = { state.categoryEdit?.id?.let { viewModel.deleteCategory(it) } }
            )

            val editingWidget = remember(state.editingNoteWidgetId, state.layout.widgets) {
                state.layout.widgets.flatMap { it.members() }.firstOrNull { it.id == state.editingNoteWidgetId }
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

private const val LAUNCH_SWELL_MS = 110L
