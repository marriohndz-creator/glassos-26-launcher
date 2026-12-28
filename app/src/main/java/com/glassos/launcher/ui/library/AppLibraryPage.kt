package com.glassos.launcher.ui.library

import android.graphics.Rect
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.glassos.launcher.data.AppCategory
import com.glassos.launcher.data.AppInfo
import com.glassos.launcher.data.IconCache
import com.glassos.launcher.data.IconStyle
import com.glassos.launcher.data.LibraryPlan
import com.glassos.launcher.system.UnusedReport
import com.glassos.launcher.viewmodel.CategoryEdit
import android.text.format.Formatter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.glassos.launcher.search.HitAction
import com.glassos.launcher.search.HitIcon
import com.glassos.launcher.search.HitKind
import com.glassos.launcher.search.SearchEngine
import com.glassos.launcher.search.SearchHit
import com.glassos.launcher.search.SearchSources
import com.glassos.launcher.search.SearchText
import com.glassos.launcher.system.LocalWallpaperEnv
import com.glassos.launcher.ui.components.CoordinatesHolder
import com.glassos.launcher.ui.components.IosAppIcon
import com.glassos.launcher.ui.components.IosOriginPopContainer
import com.glassos.launcher.ui.components.RegisterIconPlace
import com.glassos.launcher.ui.spotlight.AppTile
import com.glassos.launcher.ui.spotlight.GroupTitle
import com.glassos.launcher.ui.spotlight.Hero
import com.glassos.launcher.ui.spotlight.HeroCard
import com.glassos.launcher.ui.spotlight.HitRow
import com.glassos.launcher.ui.spotlight.KeyboardMakesRoom
import com.glassos.launcher.ui.spotlight.floatingStyle
import com.glassos.launcher.ui.theme.DarkGlassInk
import com.glassos.launcher.ui.theme.GlassPalette
import com.glassos.launcher.ui.theme.IosMotion
import com.glassos.launcher.ui.theme.LiquidGlassKind
import com.glassos.launcher.ui.theme.LiquidGlassSurface
import com.glassos.launcher.ui.theme.LocalGlassInk
import com.glassos.launcher.ui.theme.liquidPress
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.TextStyle as DateTextStyle
import java.util.Locale
import kotlin.math.exp
import kotlin.math.roundToInt

/** One square of the App Library. */
@Immutable
data class LibraryGroup(val id: String, val title: String, val apps: List<AppInfo>)

/** What needs attention and what just arrived come first; then every category, most used apps first. */
fun libraryGroups(
    categories: List<LibraryGroup>,
    allApps: List<AppInfo>,
    badges: Map<String, Int>
): List<LibraryGroup> = buildList {
    val waiting = allApps.filter { (badges[it.packageName] ?: 0) > 0 }.distinctBy { it.packageName }
        .sortedByDescending { badges[it.packageName] }
    if (waiting.isNotEmpty()) add(LibraryGroup("#waiting", "Con avisos", waiting))
    val latest = allApps.filter { it.installedAt > 0 && !it.isSystemApp }.sortedByDescending { it.installedAt }.take(4)
    if (latest.isNotEmpty()) add(LibraryGroup("#new", "Nuevas", latest))
    addAll(categories.filter { it.apps.isNotEmpty() })
}

/** The user's own categories, empty ones too, and then the built-in ones that hold something. */
fun libraryCategories(allApps: List<AppInfo>, plan: LibraryPlan, usage: Map<String, List<Int>>): List<LibraryGroup> {
    val own = plan.custom.mapTo(HashSet()) { it.id }
    val builtIn = AppCategory.entries.mapTo(HashSet()) { it.name }
    val apps = allApps.sortedByDescending { usage[it.key]?.sum() ?: 0 }
        .groupBy { app -> plan.placed[app.key]?.takeIf { it in own || it in builtIn } ?: app.category.name }
    return plan.custom.map { LibraryGroup(it.id, it.name, apps[it.id].orEmpty()) } +
        AppCategory.entries.sortedBy { it.order }.mapNotNull { category ->
            apps[category.name]?.let { LibraryGroup(category.name, plan.names[category.name] ?: category.displayName, it) }
        }
}

private val BarHeight = 46.dp
private val CloseRoom = BarHeight + 10.dp
private const val SETTLED = 0.99f

private enum class LibraryMode { SQUARES, LIST, ORGANISE }

/** How the rows of the library draw an app. */
@Immutable
internal class IconLook(
    val cache: IconCache, val style: IconStyle, val tint: Color, val glass: Float,
    val badges: Map<String, Int>, val newApps: Set<String>, val haptics: Boolean
)

/**
 * The App Library, last page of Home. It opens with the apps for this time of day, keeps the ones with
 * something pending at hand, and its search understands typos and can do things, not only open apps.
 */
@Composable
fun AppLibraryPage(
    groups: List<LibraryGroup>,
    categories: List<LibraryGroup>,
    hiddenCount: Int,
    unused: UnusedReport,
    allApps: List<AppInfo>,
    usage: Map<String, List<Int>>,
    suggestedApps: List<AppInfo>,
    newApps: Set<String>,
    search: SearchEngine,
    onPage: Boolean,
    covered: Boolean,
    iconCache: IconCache,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float,
    badgesByPackage: Map<String, Int>,
    enableBadges: Boolean,
    enableHaptics: Boolean,
    onLaunchApp: (AppInfo, Rect?) -> Unit,
    onLongPressApp: (AppInfo, Rect?) -> Unit,
    onExpandGroup: (String, Rect?) -> Unit,
    onRun: (HitAction) -> Unit,
    onMoveApp: (AppInfo, String) -> Unit,
    onPickCategory: (AppInfo) -> Unit,
    onEditCategory: (CategoryEdit) -> Unit,
    onOpenHidden: () -> Unit,
    onOpenUnused: () -> Unit,
    modifier: Modifier = Modifier
) {
    val look = remember(iconCache, iconStyle, tintColor, glassIntensity, badgesByPackage, enableBadges, newApps, enableHaptics) {
        IconLook(
            iconCache, iconStyle, tintColor, glassIntensity,
            if (enableBadges) badgesByPackage else emptyMap(), newApps, enableHaptics
        )
    }
    var query by remember { mutableStateOf("") }
    var listMode by remember { mutableStateOf(false) }
    var organising by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()

    fun hideKeyboard() {
        focusManager.clearFocus()
        keyboard?.hide()
    }

    fun close() {
        query = ""
        listMode = false
        organising = false
        hideKeyboard()
    }

    fun launchApp(app: AppInfo, rect: Rect?) {
        if (listMode) {
            keyboard?.hide()
            // Back to the squares once the app covers the screen
            scope.launch {
                delay(900)
                close()
            }
        }
        onLaunchApp(app, rect)
    }

    BackHandler(enabled = (listMode || organising) && onPage && !covered) { close() }
    LaunchedEffect(onPage) { if (!onPage && (listMode || organising)) close() }

    KeyboardMakesRoom(listMode)

    // What each app offers inside is read when the search opens, and dropped with it
    var ready by remember { mutableIntStateOf(0) }
    LaunchedEffect(listMode) {
        if (listMode) {
            search.load(SearchSources(contacts = false, calendar = false, music = false), allApps)
            ready++
        } else if (ready > 0) {
            search.forget()
        }
    }

    val dark = isSystemInDarkTheme()
    val sheetInk = if (dark) Color.White else DarkGlassInk
    val floatingInk = if (LocalWallpaperEnv.current.isLightWallpaper) DarkGlassInk else Color.White
    val searching = listMode && query.isNotBlank()
    val grown = animateFloatAsState(if (searching) 1f else 0f, IosMotion.standard(), label = "librarySheet")
    val aside = animateFloatAsState(if (listMode || organising) 1f else 0f, IosMotion.standard(), label = "libraryClose")
    val sheet = { grown.value.coerceIn(0f, 1f) }
    val covering by remember { derivedStateOf { grown.value >= SETTLED } }
    val open by remember { derivedStateOf { grown.value > 0.01f } }
    val barInk by animateColorAsState(if (searching) sheetInk else floatingInk, tween(90), label = "libraryInk")

    val lastQuery = remember { arrayOf("") }
    if (searching) lastQuery[0] = query
    val asked = lastQuery[0]
    val ranked = remember(asked, allApps, usage) { search.rankApps(asked, allApps, usage) }
    val hits by produceState(emptyList<SearchHit>(), asked, ready) {
        value = if (asked.isBlank()) emptyList() else search.search(asked)
            .filter { it.kind != HitKind.CONTACT && it.kind != HitKind.EVENT }
    }
    val found = remember(asked, ranked, hits, ready) { find(asked, ranked, hits, search) }

    fun submit() {
        when (val best = found.hero) {
            is Hero.App -> launchApp(best.app, null)
            is Hero.Hit -> onRun(best.hit.action)
            else -> found.elsewhere.firstOrNull()?.let { onRun(it.action) }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(
                // The squares scroll on under the navigation bar; the list and the results stop above the keyboard
                if (listMode) WindowInsets.navigationBars.union(WindowInsets.ime) else WindowInsets(0)
            )
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = if (listMode) 8.dp else 0.dp)
    ) {
        if (!covering) AnimatedContent(
            targetState = if (organising) LibraryMode.ORGANISE else if (listMode) LibraryMode.LIST else LibraryMode.SQUARES,
            transitionSpec = { fadeIn(IosMotion.snappy()) togetherWith fadeOut(tween(130)) },
            label = "appLibraryMode",
            modifier = Modifier
                .fillMaxSize()
                .padding(top = BarHeight + 12.dp)
                .graphicsLayer { alpha = 1f - sheet() }
        ) { mode ->
            val tools: @Composable (Boolean) -> Unit = { canOrganise ->
                LibraryTools(
                    look, floatingInk, hiddenCount, unused,
                    onOrganise = if (canOrganise) ({ organising = true }) else null,
                    onOpenHidden = onOpenHidden, onOpenUnused = onOpenUnused
                )
            }
            if (mode == LibraryMode.ORGANISE) {
                OrganiseLibrary(
                    categories, look, floatingInk,
                    onMove = onMoveApp, onPick = onPickCategory,
                    onEdit = { onEditCategory(CategoryEdit(it)) },
                    onCreate = { onEditCategory(CategoryEdit(null, it?.key)) },
                    tools = { tools(false) }
                )
            } else if (mode == LibraryMode.LIST) {
                AlphabeticalList(
                    allApps, usage, look, dark, sheetInk, floatingInk,
                    onScroll = ::hideKeyboard, onLaunchApp = ::launchApp, onLongPressApp = onLongPressApp
                )
            } else {
                val squares = rememberLazyGridState()
                LazyVerticalGrid(
                    state = squares,
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(
                        bottom = 28.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    ),
                    horizontalArrangement = Arrangement.spacedBy(15.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize().meltsAtTop { squares.canScrollBackward }
                ) {
                    if (suggestedApps.size >= 2) item(key = "now", span = { GridItemSpan(maxLineSpan) }) {
                        RightNow(suggestedApps, look, onPage, ::launchApp, onLongPressApp)
                    }
                    items(groups, key = { it.id }) { group ->
                        Pod(group, look, floatingInk, ::launchApp, onLongPressApp, { organising = true }) {
                            onExpandGroup(group.id, it)
                        }
                    }
                    item(key = "tools", span = { GridItemSpan(maxLineSpan) }) { tools(true) }
                }
            }
        }

        // ---- The search bar, which grows into the sheet of results ----
        if (organising) LiquidGlassSurface(
            modifier = Modifier.fillMaxWidth().padding(end = CloseRoom).height(BarHeight),
            shape = CircleShape,
            intensity = (glassIntensity + 0.10f).coerceAtMost(1f),
            elevation = 8.dp,
            kind = LiquidGlassKind.LENS
        ) {
            Text(
                "Organiza a tu modo", color = floatingInk, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                style = floatingStyle(floatingInk), modifier = Modifier.align(Alignment.CenterStart).padding(start = 20.dp)
            )
        } else LiquidGlassSurface(
            modifier = Modifier.layout { measurable, constraints ->
                val room = CloseRoom.toPx() * aside.value.coerceIn(0f, 1f) * (1f - sheet())
                val width = (constraints.maxWidth - room).roundToInt().coerceAtLeast(1)
                val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width, minHeight = 0))
                layout(width, placeable.height) { placeable.place(0, 0) }
            },
            shape = RoundedCornerShape(33.dp),
            intensity = (glassIntensity + 0.10f).coerceAtMost(1f),
            lightBackdrop = !dark,
            darkBackdrop = dark,
            elevation = 8.dp,
            kind = LiquidGlassKind.LENS,
            body = sheet
        ) {
            Column {
                val well = Color.White.copy(alpha = if (dark) 0.12f else 0.52f)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .layout { measurable, constraints ->
                            val h = lerp(BarHeight.toPx(), (BarHeight + 12.dp).toPx(), sheet()).roundToInt()
                            val placeable = measurable.measure(constraints.copy(minHeight = h, maxHeight = h))
                            layout(placeable.width, h) { placeable.place(0, 0) }
                        }
                        .drawBehind {
                            val inset = 6.dp.toPx()
                            drawRoundRect(
                                well, Offset(inset, inset),
                                Size(size.width - inset * 2 - CloseRoom.toPx() + 4.dp.toPx(), size.height - inset * 2),
                                CornerRadius(size.height / 2f), alpha = sheet()
                            )
                        }
                        .clickable(remember { MutableInteractionSource() }, indication = null) {
                            runCatching { focusRequester.requestFocus() }
                            keyboard?.show()
                        }
                        .padding(start = 18.dp, end = if (searching) CloseRoom + 2.dp else 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Search, null, tint = barInk.copy(alpha = 0.85f), modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) Text(
                            "Biblioteca de apps", color = barInk.copy(alpha = 0.80f), fontSize = 16.sp, maxLines = 1
                        )
                        BasicTextField(
                            value = query,
                            onValueChange = {
                                query = it
                                listMode = true
                            },
                            singleLine = true,
                            cursorBrush = SolidColor(if (searching && !dark) GlassPalette.AccentBlue else GlassPalette.AccentCyan),
                            textStyle = TextStyle(color = barInk, fontSize = 16.sp),
                            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = { submit() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                                .semantics { contentDescription = "Biblioteca de apps" }
                                .onFocusChanged { if (it.isFocused) listMode = true }
                        )
                    }
                    if (query.isNotEmpty()) Box(
                        modifier = Modifier.size(38.dp).clip(CircleShape).clickable { query = "" },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            Modifier.size(20.dp).background(barInk.copy(alpha = 0.18f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) { Icon(Icons.Rounded.Close, "Limpiar", tint = barInk, modifier = Modifier.size(13.dp)) }
                    }
                }

                if (open || searching) CompositionLocalProvider(LocalGlassInk provides sheetInk) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clipToBounds()
                            .layout { measurable, constraints ->
                                // Uncovered from the top down as the bar grows
                                val placeable = measurable.measure(constraints)
                                layout(placeable.width, (placeable.height * grown.value.coerceAtLeast(0f)).roundToInt()) {
                                    placeable.place(0, 0)
                                }
                            }
                            .graphicsLayer { alpha = ((sheet() - 0.3f) / 0.7f).coerceIn(0f, 1f) }
                            .animateContentSize(IosMotion.standard())
                            .verticalScroll(rememberScrollState())
                            .padding(start = 8.dp, end = 8.dp, top = 2.dp, bottom = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        found.hero?.let {
                            HeroCard(
                                it, iconCache, iconStyle, tintColor, glassIntensity,
                                onCopy = {}, onRun = onRun,
                                onOpenApp = { app -> launchApp(app, null) }, onLongPressApp = onLongPressApp
                            )
                        }
                        if (found.apps.isNotEmpty()) Column {
                            GroupTitle("También")
                            found.apps.forEach { app ->
                                key(app.key) { AppRow(app, app.category.displayName, look, ::launchApp, onLongPressApp) }
                            }
                        }
                        if (found.things.isNotEmpty() || found.elsewhere.isNotEmpty()) Column {
                            GroupTitle("Hacer algo")
                            (found.things + found.elsewhere).forEach { hit ->
                                key(hit.id) { HitRow(hit, iconCache, iconStyle, tintColor, glassIntensity, onRun) }
                            }
                        }
                    }
                }
            }
        }

        // ---- Close: a drop of its own until the sheet takes it in ----
        if (listMode || organising || aside.value > 0.01f) {
            val place = Modifier
                .align(Alignment.TopEnd)
                .graphicsLayer {
                    val p = aside.value.coerceIn(0f, 1.1f)
                    alpha = p.coerceAtMost(1f)
                    scaleX = 0.4f + 0.6f * p
                    scaleY = scaleX
                    translationX = -6.dp.toPx() * sheet()
                    translationY = 6.dp.toPx() * sheet()
                }
                .size(BarHeight)
            LiquidGlassSurface(
                modifier = place.graphicsLayer { alpha = 1f - sheet() },
                shape = CircleShape,
                intensity = (glassIntensity + 0.10f).coerceAtMost(1f),
                elevation = 8.dp,
                kind = LiquidGlassKind.LENS
            ) {}
            val well = Color.White.copy(alpha = if (dark) 0.12f else 0.52f)
            Box(
                modifier = place.liquidPress(onClick = ::close).drawBehind { drawCircle(well, alpha = sheet()) },
                contentAlignment = Alignment.Center
            ) { Icon(if (organising) Icons.Rounded.Check else Icons.Rounded.Close, if (organising) "Listo" else "Cerrar", tint = barInk, modifier = Modifier.size(21.dp)) }
        }
    }
}

@Immutable
private class Found(
    val hero: Hero?, val apps: List<AppInfo>, val things: List<SearchHit>, val elsewhere: List<SearchHit>
)

private fun find(query: String, ranked: List<Pair<AppInfo, Int>>, hits: List<SearchHit>, search: SearchEngine): Found {
    if (query.isBlank()) return Found(null, emptyList(), emptyList(), emptyList())
    val top = ranked.firstOrNull()
    val leading = hits.firstOrNull()?.takeIf { it.score > (top?.second ?: 0) }
    val asked = SearchText.fold(query)
    // Only a typo reaches an app whose name does not hold what was typed: say what was understood
    val guessed = top != null && asked.length >= 5 && top.second < 560 && asked !in SearchText.fold(top.first.label)
    val hero = when {
        leading != null -> Hero.Hit(leading)
        top != null -> Hero.App(
            top.first, search.shortcutsOf(top.first.packageName),
            if (guessed) "Quisiste decir «${top.first.label}»" else null
        )
        else -> null
    }
    val taken = (hero as? Hero.App)?.shortcuts.orEmpty().map { "sc:${it.packageName}:${it.id}" }
    val words = if (guessed) top!!.first.label else query.trim()
    val elsewhere = search.places(words).mapNotNull { place ->
        val title = when (place.packageName) {
            "com.android.vending" -> "Más apps de «$words»"
            "com.google.android.youtube" -> "Buscar «$words» en YouTube"
            else -> return@mapNotNull null
        }
        SearchHit(
            "place:${place.name}", HitKind.ACTION, title, place.name, 0,
            HitIcon.App(place.packageName), HitAction.Open(place.open)
        )
    }
    return Found(
        hero,
        (if (hero is Hero.App) ranked.drop(1) else ranked).take(4).map { it.first },
        hits.filter { it.id !in taken && it.id != leading?.id }.take(4),
        elsewhere
    )
}

// ---------------- Squares ----------------

/** What is usually opened around this time. */
@Composable
private fun RightNow(
    apps: List<AppInfo>, look: IconLook, onPage: Boolean,
    onLaunchApp: (AppInfo, Rect?) -> Unit, onLongPressApp: (AppInfo, Rect?) -> Unit
) {
    val moment = remember(onPage) {
        val now = LocalDateTime.now()
        val day = now.dayOfWeek.getDisplayName(DateTextStyle.FULL, Locale("es", "MX")).replaceFirstChar { it.uppercase() }
        day + when (now.hour) { in 5..11 -> " por la mañana"; in 12..18 -> " por la tarde"; else -> " por la noche" }
    }
    LiquidGlassSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(30.dp),
        intensity = look.glass,
        elevation = 6.dp
    ) {
        Column(modifier = Modifier.padding(top = 11.dp, bottom = 12.dp)) {
            val ink = if (LocalWallpaperEnv.current.isLightWallpaper) DarkGlassInk else Color.White
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
                Text(
                    "Para esta hora", color = ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    style = floatingStyle(ink), modifier = Modifier.weight(1f)
                )
                Text(moment, color = ink.copy(alpha = 0.88f), fontSize = 12.5.sp, style = floatingStyle(ink), maxLines = 1)
            }
            Spacer(Modifier.height(9.dp))
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
                for (i in 0 until 4) {
                    val app = apps.getOrNull(i)
                    if (app == null) Spacer(Modifier.weight(1f)) else key(app.key) {
                        LibraryIcon(app, 58, true, look, onLaunchApp, onLongPressApp, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Pod(
    group: LibraryGroup, look: IconLook, ink: Color,
    onLaunchApp: (AppInfo, Rect?) -> Unit, onLongPressApp: (AppInfo, Rect?) -> Unit,
    onOrganise: () -> Unit,
    onExpand: (Rect?) -> Unit
) {
    var bounds by remember { mutableStateOf<Rect?>(null) }
    val apps = group.apps
    val expand = { onExpand(bounds) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        LiquidGlassSurface(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .onGloballyPositioned { coords ->
                    val b = coords.boundsInRoot()
                    bounds = Rect(b.left.toInt(), b.top.toInt(), b.right.toInt(), b.bottom.toInt())
                },
            shape = RoundedCornerShape(30.dp),
            intensity = look.glass,
            elevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .combinedClickable(
                        remember { MutableInteractionSource() }, indication = null, onLongClick = onOrganise, onClick = expand
                    )
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (row in 0..1) Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (column in 0..1) {
                        val slot = row * 2 + column
                        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                            val app = apps.getOrNull(slot)
                            if (slot == 3 && apps.size > 4) Cluster(apps.drop(3).take(4), look)
                            else if (app != null) key(app.key) {
                                LibraryIcon(app, 62, false, look, onLaunchApp, onLongPressApp)
                            }
                        }
                    }
                }
            }
        }
        PodTitle(
            group.title, ink,
            Modifier.combinedClickable(
                remember { MutableInteractionSource() }, indication = null, onLongClick = onOrganise, onClick = expand
            )
        )
    }
}

/** What is not an app: arranging the squares, the hidden ones and what could go. */
@Composable
private fun LibraryTools(
    look: IconLook, ink: Color, hiddenCount: Int, unused: UnusedReport,
    onOrganise: (() -> Unit)?, onOpenHidden: () -> Unit, onOpenUnused: () -> Unit
) {
    val context = LocalContext.current
    LiquidGlassSurface(
        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(30.dp), intensity = look.glass, elevation = 6.dp
    ) {
        Column(Modifier.padding(vertical = 6.dp)) {
            if (onOrganise != null) ToolRow(
                Icons.Rounded.DashboardCustomize, "Organizar a tu modo", "Mueve apps y crea tus categorías", ink, onOrganise
            )
            if (hiddenCount > 0) ToolRow(
                Icons.Rounded.Lock, "Apps ocultas", if (hiddenCount == 1) "1 app" else "$hiddenCount apps", ink, onOpenHidden
            )
            ToolRow(
                Icons.Rounded.CleaningServices, "Casi no las usas",
                when {
                    !unused.granted -> "Descubre qué puedes borrar"
                    unused.apps.isEmpty() -> "Todo en orden"
                    else -> (if (unused.apps.size == 1) "1 app" else "${unused.apps.size} apps") +
                        " · ${Formatter.formatShortFileSize(context, unused.bytes)} por liberar"
                },
                ink, onOpenUnused
            )
        }
    }
}

@Composable
private fun ToolRow(icon: ImageVector, title: String, note: String, ink: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = ink, modifier = Modifier.size(25.dp))
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, style = floatingStyle(ink))
            Text(note, color = ink.copy(alpha = 0.88f), fontSize = 13.sp, style = floatingStyle(ink))
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = ink.copy(alpha = 0.85f), modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun LibraryIcon(
    app: AppInfo, size: Int, label: Boolean, look: IconLook,
    onLaunchApp: (AppInfo, Rect?) -> Unit, onLongPressApp: (AppInfo, Rect?) -> Unit, modifier: Modifier = Modifier
) {
    Box(modifier, contentAlignment = Alignment.TopCenter) {
        IosAppIcon(
            app = app,
            iconCache = look.cache,
            iconStyle = look.style,
            tintColor = look.tint,
            glassIntensity = look.glass,
            iconSize = size.dp,
            showLabel = label,
            badgeCount = look.badges[app.packageName] ?: 0,
            enableHaptics = look.haptics,
            onClick = { onLaunchApp(app, it) },
            onLongClick = { onLongPressApp(app, it) }
        )
        if (app.key in look.newApps && (look.badges[app.packageName] ?: 0) == 0) {
            NewDot(Modifier.offset(x = (size / 2 - 2).dp, y = (-3).dp))
        }
    }
}

/** Installed and not opened yet. */
@Composable
private fun NewDot(modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(14.dp)
            .background(GlassPalette.AccentBlue, CircleShape)
            .border(2.dp, Color.White, CircleShape)
            .semantics { contentDescription = "Nueva" }
    )
}

@Composable
private fun Cluster(apps: List<AppInfo>, look: IconLook) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        for (row in 0..1) Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            for (column in 0..1) {
                val app = apps.getOrNull(row * 2 + column)
                if (app == null) Spacer(Modifier.size(28.dp)) else key(app.key) {
                    AppTile(app, 28.dp, look.cache, look.style, look.tint, look.glass)
                }
            }
        }
    }
}

// ---------------- A to Z ----------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppRow(
    app: AppInfo, note: String?, look: IconLook,
    onLaunchApp: (AppInfo, Rect?) -> Unit, onLongPressApp: (AppInfo, Rect?) -> Unit
) {
    val ink = LocalGlassInk.current
    // Registered like any icon, so the app grows out of it
    val place = remember(app.key) { CoordinatesHolder() }
    RegisterIconPlace(app.key, place)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .combinedClickable(
                onClick = { onLaunchApp(app, place.rootRect()) },
                onLongClick = { onLongPressApp(app, place.rootRect()) }
            )
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.onGloballyPositioned { place.coordinates = it }) {
            AppTile(app, 44.dp, look.cache, look.style, look.tint, look.glass)
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                app.label, color = ink, fontSize = 16.5.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            if (note != null) Text(note, color = ink.copy(alpha = 0.70f), fontSize = 12.5.sp, maxLines = 1)
        }
        val badge = look.badges[app.packageName] ?: 0
        if (badge > 0) Box(
            Modifier.heightIn(min = 21.dp).widthIn(min = 21.dp).background(GlassPalette.BadgeRed, CircleShape)
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(if (badge > 99) "99+" else "$badge", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        } else if (app.key in look.newApps) NewDot()
    }
}

@Composable
private fun AlphabeticalList(
    allApps: List<AppInfo>, usage: Map<String, List<Int>>, look: IconLook, dark: Boolean, sheetInk: Color, floatingInk: Color,
    onScroll: () -> Unit, onLaunchApp: (AppInfo, Rect?) -> Unit, onLongPressApp: (AppInfo, Rect?) -> Unit
) {
    // Accents do not send an app to another letter
    val sections = remember(allApps) {
        allApps.map { SearchText.fold(it.label) to it }.sortedBy { it.first }
            .groupBy({ (name, _) -> name.firstOrNull()?.uppercaseChar()?.takeIf { it in 'A'..'Z' }?.toString() ?: "#" }, { it.second })
            .toSortedMap().toList()
    }
    val starts = remember(sections) {
        var at = 0
        sections.map { (_, apps) -> at.also { at += 1 + apps.size } }
    }
    val favourites = remember(usage) {
        usage.mapValues { it.value.sum() }.filterValues { it >= 5 }.entries.sortedByDescending { it.value }.take(5)
            .map { it.key }.toSet()
    }
    val list = rememberLazyListState()
    LaunchedEffect(list) { list.interactionSource.interactions.collect { if (it is DragInteraction.Start) onScroll() } }

    Box(Modifier.fillMaxSize()) {
        LiquidGlassSurface(
            modifier = Modifier.fillMaxSize().padding(end = if (sections.size > 3) 24.dp else 0.dp),
            shape = RoundedCornerShape(30.dp),
            intensity = look.glass,
            lightBackdrop = !dark,
            darkBackdrop = dark,
            elevation = 8.dp,
            body = { 1f }
        ) {
            CompositionLocalProvider(LocalGlassInk provides sheetInk) {
                LazyColumn(
                    state = list,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            // Rows melt away before the clear edge of the glass
                            val fade = 34.dp.toPx()
                            if (list.canScrollBackward) drawRect(
                                Brush.verticalGradient(0.2f to Color.Transparent, 1f to Color.Black, endY = fade),
                                size = Size(size.width, fade), blendMode = BlendMode.DstIn
                            )
                            if (list.canScrollForward) drawRect(
                                Brush.verticalGradient(
                                    0f to Color.Black, 0.8f to Color.Transparent, startY = size.height - fade, endY = size.height
                                ),
                                topLeft = Offset(0f, size.height - fade),
                                size = Size(size.width, fade), blendMode = BlendMode.DstIn
                            )
                        }
                ) {
                    sections.forEach { (letter, apps) ->
                        item(key = "hdr_$letter") {
                            Text(
                                letter, color = sheetInk.copy(alpha = 0.70f), fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 3.dp)
                            )
                        }
                        items(apps, key = { it.key }) { app ->
                            AppRow(
                                app, if (app.key in favourites) "De las que más usas" else null,
                                look, onLaunchApp, onLongPressApp
                            )
                        }
                    }
                }
            }
        }
        if (sections.size > 3) LetterRail(
            sections.map { it.first }, floatingInk, look.haptics,
            onTouch = onScroll,
            onLetter = { list.scrollToItem(starts[it]) },
            modifier = Modifier.align(Alignment.CenterEnd)
        )
    }
}

/** The letters lean towards the finger like seen through a lens, and the one under it shows large beside it. */
@Composable
private fun LetterRail(
    letters: List<String>, ink: Color, haptics: Boolean,
    onTouch: () -> Unit, onLetter: suspend (Int) -> Unit, modifier: Modifier
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var touching by remember { mutableStateOf(false) }
    var finger by remember { mutableFloatStateOf(0f) }
    var picked by remember { mutableIntStateOf(-1) }
    val lens = animateFloatAsState(if (touching) 1f else 0f, IosMotion.quick(), label = "railLens")

    Box(modifier.fillMaxHeight().padding(vertical = 10.dp)) {
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(26.dp)
                .fillMaxHeight()
                .pointerInput(letters) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        var jump: Job? = null
                        fun follow(y: Float) {
                            finger = (y / size.height * letters.size).coerceIn(0f, letters.size - 0.01f)
                            val at = finger.toInt()
                            if (at != picked) {
                                picked = at
                                if (haptics) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                jump?.cancel()
                                jump = scope.launch { onLetter(at) }
                            }
                        }
                        picked = -1
                        down.consume()
                        onTouch()
                        touching = true
                        follow(down.position.y)
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            if (!change.pressed) break
                            follow(change.position.y)
                        }
                        touching = false
                    }
                },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            letters.forEachIndexed { i, letter ->
                Box(
                    Modifier.weight(1f).fillMaxWidth().graphicsLayer {
                        val away = i + 0.5f - finger
                        val k = exp(-away * away / 5f) * lens.value
                        scaleX = 1f + 0.65f * k
                        scaleY = scaleX
                        translationX = -5.dp.toPx() * k
                    },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        letter, color = ink.copy(alpha = 0.92f), fontSize = 11.5.sp, fontWeight = FontWeight.Bold,
                        style = floatingStyle(ink), maxLines = 1, softWrap = false
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                    layout(26.dp.roundToPx(), constraints.maxHeight) {
                        val y = finger / letters.size * constraints.maxHeight - placeable.height / 2f
                        placeable.place(IntOffset(-placeable.width - 14.dp.roundToPx(), y.roundToInt()))
                    }
                }
                .graphicsLayer {
                    alpha = lens.value.coerceIn(0f, 1f)
                    scaleX = 0.5f + 0.5f * lens.value
                    scaleY = scaleX
                }
                .size(62.dp)
                .background(GlassPalette.AccentBlue, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(letters.getOrNull(picked).orEmpty(), color = Color.White, fontSize = 31.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/**
 * Origin-morphing expanded category overlay:
 * pops straight out of the tapped App Library pod and springs right back into it when dismissed.
 */
@Composable
fun ExpandedCategoryOverlay(
    title: String?,
    newApps: Set<String>,
    sourceBounds: Rect?,
    apps: List<AppInfo>,
    iconCache: IconCache,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float,
    badgesByPackage: Map<String, Int>,
    enableBadges: Boolean,
    enableHaptics: Boolean,
    onProgressChanged: (Float) -> Unit = {},
    onDismiss: () -> Unit,
    onLaunchApp: (AppInfo, Rect?) -> Unit,
    onLongPressApp: (AppInfo, Rect?) -> Unit
) {
    IosOriginPopContainer(
        target = title,
        sourceBounds = sourceBounds,
        scrimMaxAlpha = 0.14f,
        onProgressChanged = onProgressChanged,
        onDismiss = onDismiss
    ) { active ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = active,
                color = Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 16.dp)
            )
            LiquidGlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 240.dp, max = 440.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                shape = RoundedCornerShape(36.dp),
                intensity = 1f,
                elevation = 20.dp
            ) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    contentPadding = PaddingValues(18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(apps, key = { it.key }) { app ->
                        val badge = if (enableBadges) badgesByPackage[app.packageName] ?: 0 else 0
                        Box(contentAlignment = Alignment.TopCenter) {
                        IosAppIcon(
                            app = app,
                            iconCache = iconCache,
                            iconStyle = iconStyle,
                            tintColor = tintColor,
                            glassIntensity = glassIntensity,
                            iconSize = 54.dp,
                            showLabel = true,
                            badgeCount = badge,
                            enableHaptics = enableHaptics,
                            onClick = { rect ->
                                onLaunchApp(app, rect)
                                onDismiss()
                            },
                            onLongClick = { rect -> onLongPressApp(app, rect) }
                        )
                        if (app.key in newApps && badge == 0) NewDot(Modifier.offset(x = 25.dp, y = (-3).dp))
                        }
                    }
                }
            }
        }
    }
}
