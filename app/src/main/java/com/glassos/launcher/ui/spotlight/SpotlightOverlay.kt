package com.glassos.launcher.ui.spotlight

import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.interaction.DragInteraction
import java.time.ZonedDateTime
import java.time.LocalDate
import java.security.SecureRandom
import java.net.URL
import com.glassos.launcher.search.WebWeather
import com.glassos.launcher.search.WebVideo
import com.glassos.launcher.search.WebResults
import com.glassos.launcher.search.WebArticle
import com.glassos.launcher.search.QuickFacts
import androidx.compose.material.icons.rounded.Translate
import android.util.LruCache
import android.os.PersistableBundle
import android.content.Intent
import android.app.Activity
import android.content.ContextWrapper
import android.os.Build
import android.view.WindowManager
import androidx.compose.runtime.DisposableEffect
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.glassos.launcher.data.AppInfo
import com.glassos.launcher.data.AppShortcutItem
import com.glassos.launcher.data.IconCache
import com.glassos.launcher.data.IconStyle
import com.glassos.launcher.data.Ios26IconPack
import com.glassos.launcher.search.HitAction
import com.glassos.launcher.search.HitButtonKind
import com.glassos.launcher.search.HitIcon
import com.glassos.launcher.search.HitKind
import com.glassos.launcher.search.HitSymbol
import com.glassos.launcher.search.QuickAnswers
import com.glassos.launcher.search.SearchHit
import com.glassos.launcher.search.SearchPlace
import com.glassos.launcher.search.SearchText
import com.glassos.launcher.ui.components.CoordinatesHolder
import com.glassos.launcher.ui.components.IosAppIcon
import com.glassos.launcher.ui.components.IosIconTile
import com.glassos.launcher.ui.components.LocalIconPackPackage
import com.glassos.launcher.ui.components.RegisterIconPlace
import com.glassos.launcher.ui.components.rememberAppIconBitmap
import com.glassos.launcher.ui.theme.GlassPalette
import com.glassos.launcher.ui.theme.IosMotion
import com.glassos.launcher.ui.theme.LiquidGlassKind
import com.glassos.launcher.ui.theme.LiquidGlassSurface
import com.glassos.launcher.ui.theme.liquidPress
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import android.graphics.Bitmap
import com.glassos.launcher.system.LocalWallpaperEnv
import com.glassos.launcher.ui.theme.DarkGlassInk
import com.glassos.launcher.ui.theme.LocalGlassInk
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Private things Spotlight may look into once the user turns them on. */
enum class SearchSource(val title: String) { CONTACTS("Contactos"), CALENDAR("Agenda"), MUSIC("Música que escuchas"), WEB("Internet") }

private val BarHeight = 50.dp

/**
 * Spotlight. The search pill above the Dock stretches into the search bar, next to the keyboard, and once
 * something is typed the bar itself grows into a sheet of glass just as tall as what was found. [progress] is 0..1 and follows the finger while pulling down; it is read only
 * in layout and draw, so the pull itself recomposes nothing.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun SpotlightOverlay(
    isOpen: Boolean,
    progress: () -> Float,
    pillRect: () -> androidx.compose.ui.geometry.Rect?,
    query: String,
    mathResult: String?,
    apps: List<Pair<AppInfo, Int>>,
    suggestions: List<AppInfo>,
    hits: List<SearchHit>,
    web: WebResults,
    webOn: Boolean,
    places: List<SearchPlace>,
    topShortcuts: List<AppShortcutItem>,
    sourcesOff: List<SearchSource>,
    recentSearches: List<String>,
    iconCache: IconCache,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float,
    badgesByPackage: Map<String, Int>,
    enableBadges: Boolean,
    enableHaptics: Boolean,
    onQueryChange: (String) -> Unit,
    onRecordSearch: (String) -> Unit,
    onClearRecents: () -> Unit,
    onTurnOnSource: (SearchSource) -> Unit,
    onRun: (HitAction) -> Unit,
    onDismiss: () -> Unit,
    onLaunchApp: (AppInfo, Rect?) -> Unit,
    onLongPressApp: (AppInfo, Rect?) -> Unit
) {
    val shown by remember { derivedStateOf { progress() > 0.002f } }
    if (!shown && !isOpen) return

    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    val ime = WindowInsets.ime
    val navigation = WindowInsets.navigationBars

    KeyboardMakesRoom(isOpen)

    LaunchedEffect(isOpen) {
        if (isOpen) runCatching {
            focus.requestFocus()
            keyboard?.show()
        } else {
            keyboard?.hide()
        }
    }

    val conversion = remember(query) { QuickAnswers.convert(SearchText.fold(query)) }
    val folded = remember(query) { SearchText.fold(query) }
    val fact = remember(folded) {
        QuickFacts.date(folded, LocalDate.now()) ?: QuickFacts.clock(folded, ZonedDateTime.now())
    }
    val secret = remember(folded) {
        val random = SecureRandom()
        QuickFacts.passwordLength(folded)?.let { QuickFacts.password(it) { n -> random.nextInt(n) } }
    }
    val needsWeb = !webOn && remember(folded) {
        QuickFacts.money(folded, "MXN") != null || QuickFacts.weatherPlace(folded) != null
    }
    // While the next letter is being looked up, what was found for the previous one stays a moment
    var fresh by remember { mutableStateOf(false) }
    LaunchedEffect(query) {
        fresh = true
        delay(3000)
        fresh = false
    }
    val related = web.query.isNotEmpty() && query.isNotBlank() && (query.startsWith(web.query) || web.query.startsWith(query))
    val shownWeb = when {
        web.query == query -> web
        fresh && webOn && related -> web.copy(money = null, weather = null, notice = null)
        else -> WebResults()
    }
    val answer = when {
        conversion != null -> conversion.from to conversion.to
        fact != null -> fact.question to fact.answer
        secret != null -> "Contraseña segura" to secret
        mathResult != null -> query.trim() to mathResult
        web.query == query && web.money != null -> web.money.question to web.money.answer
        else -> null
    }
    val topApp = apps.firstOrNull()
    // Whatever matches best goes first, whether it is an app, a person or a song
    val leading = hits.firstOrNull()?.takeIf { it.score > (topApp?.second ?: 0) }

    fun copy(text: String) {
        val clip = ClipData.newPlainText("Spotlight", text)
        if (text == secret) clip.description.extras = PersistableBundle().apply {
            // Keeps the keyboard and the clipboard preview from showing it
            putBoolean("android.content.extra.IS_SENSITIVE", true)
        }
        (context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)?.setPrimaryClip(clip)
        Toast.makeText(context, if (text == secret) "Contraseña copiada" else "Copiado: $text", Toast.LENGTH_SHORT).show()
    }

    fun run(action: HitAction) {
        onRecordSearch(query)
        keyboard?.hide()
        onRun(action)
    }

    fun launch(app: AppInfo, rect: Rect?) {
        if (query.isNotBlank()) onRecordSearch(query)
        keyboard?.hide()
        onLaunchApp(app, rect)
    }

    fun submit() {
        when {
            query.isBlank() -> Unit
            answer != null -> copy(answer.second)
            leading != null -> run(leading.action)
            topApp != null -> launch(topApp.first, null)
            else -> places.firstOrNull()?.let { run(HitAction.Open(it.open)) }
        }
    }

    // ---- What the sheet shows ----
    val dark = isSystemInDarkTheme()
    val floatingInk = if (LocalWallpaperEnv.current.isLightWallpaper) DarkGlassInk else Color.White
    val sheetInk = if (dark) Color.White else DarkGlassInk
    val writing = isOpen && query.isNotBlank()
    var picked by remember { mutableStateOf<String?>(null) }

    val hero: Hero? = when {
        answer != null -> Hero.Answer(answer.first, answer.second)
        leading != null -> Hero.Hit(leading)
        topApp != null -> Hero.App(topApp.first, topShortcuts)
        else -> null
    }
    val gridApps = (if (hero is Hero.App) apps.drop(1) else apps).take(4).map { it.first }
    val sections = remember(hits, hero is Hero.Hit) {
        hits.drop(if (hero is Hero.Hit) 1 else 0).groupBy { it.kind }.toList()
    }
    val heroGroup = when (hero) {
        is Hero.App -> APPS
        is Hero.Hit -> hero.hit.kind.short()
        else -> null
    }
    val groups = buildList {
        heroGroup?.let(::add)
        if (gridApps.isNotEmpty()) add(APPS)
        sections.forEach { add(it.first.short()) }
        if (shownWeb.videos.isNotEmpty()) add(VIDEOS)
        if (shownWeb.article != null) add(WEB)
    }.distinct()
    // The sheet keeps showing the last results while it shrinks, instead of going blank at once
    val last = remember { arrayOfNulls<Found>(1) }
    if (writing) last[0] = Found(query, hero, heroGroup, gridApps, sections, groups, shownWeb, places, needsWeb)
    val filter = picked?.takeIf { it in groups }
    LaunchedEffect(writing) { if (!writing) picked = null }

    // ---- How tall the sheet is ----
    val density = LocalDensity.current
    val bodyAt = with(density) { 56.dp.toPx() }
    val rise = remember { Animatable(0f) }
    val sheet = { (rise.value / bodyAt).coerceIn(0f, 1f) * progress().coerceIn(0f, 1f) }
    var resultsPx by remember { mutableIntStateOf(0) }
    LaunchedEffect(writing) {
        var shrinking: Job? = null
        snapshotFlow { if (writing) resultsPx.toFloat() else 0f }.collect { target ->
            shrinking?.cancel()
            // Between one letter and the next some results come and go: it grows at once but waits to shrink
            if (writing && target < rise.targetValue) shrinking = launch {
                delay(320)
                rise.animateTo(target, IosMotion.standard())
            } else launch {
                rise.animateTo(target, if (writing) IosMotion.spotlight() else IosMotion.standard())
            }
        }
    }
    val onSheet by remember { derivedStateOf { rise.value > bodyAt * 0.3f } }
    val barInk by animateColorAsState(if (onSheet) sheetInk else floatingInk, tween(80), label = "barInk")
    val risen by remember { derivedStateOf { rise.value > 1f } }
    val floating by remember { derivedStateOf { rise.value < bodyAt } }
    val entered = remember(writing) { mutableSetOf<String>() }

    fun Density.bar(constraints: Constraints): BarFrame {
        val p = progress().coerceIn(0f, 1.04f)
        val s = sheet()
        val barHeight = BarHeight.toPx()
        val wide = minOf(constraints.maxWidth - 32.dp.toPx(), 560.dp.toPx())
        val bottom = maxOf(ime.getBottom(this), navigation.getBottom(this)) + 10.dp.toPx() + 6.dp.toPx() * s
        val endLeft = (constraints.maxWidth - wide) / 2f
        val endTop = constraints.maxHeight - bottom - barHeight
        val pill = pillRect()
        val startWidth = pill?.width ?: 84.dp.toPx()
        return BarFrame(
            left = lerp(pill?.left ?: ((constraints.maxWidth - startWidth) / 2f), endLeft, p),
            top = lerp(pill?.top ?: (constraints.maxHeight - 146.dp.toPx()), endTop, p),
            width = lerp(startWidth, wide - (BarHeight + 10.dp).toPx(), p),
            height = lerp(pill?.height ?: 28.dp.toPx(), barHeight, p),
            endLeft = endLeft, endTop = endTop, wide = wide
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind { drawRect(if (floatingInk == Color.White) Color(0xFF0A0F1A) else Color.White, alpha = 0.26f * progress().coerceIn(0f, 1f)) }
            .then(
                if (isOpen) Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                ) else Modifier
            )
    ) {
        // ---- Nothing typed: everything floats over the blurred wallpaper, from the top down ----
        if (floating) CompositionLocalProvider(LocalGlassInk provides floatingInk) {
            val ideas = rememberLazyListState()
            LazyColumn(
                state = ideas,
                userScrollEnabled = isOpen && !writing,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .widthIn(max = 560.dp)
                    .fillMaxSize()
                    .statusBarsPadding()
                    .windowInsetsPadding(ime.union(navigation))
                    .padding(bottom = BarHeight + 14.dp)
                    .graphicsLayer {
                        val p = ((progress() - 0.50f) / 0.50f).coerceIn(0f, 1.05f)
                        val s = sheet()
                        alpha = p.coerceAtMost(1f) * (1f - s * 1.7f).coerceAtLeast(0f)
                        translationY = (p - 1f) * 46.dp.toPx() - s * 26.dp.toPx()
                        scaleX = 0.94f + 0.06f * p
                        scaleY = 0.94f + 0.06f * p
                        compositingStrategy =
                            if (ideas.canScrollForward) CompositingStrategy.Offscreen else CompositingStrategy.Auto
                    }
                    .drawWithContent {
                        drawContent()
                        val fade = 30.dp.toPx()
                        if (ideas.canScrollForward) drawRect(
                            Brush.verticalGradient(
                                listOf(Color.Black, Color.Transparent), startY = size.height - fade, endY = size.height
                            ),
                            topLeft = Offset(0f, size.height - fade),
                            size = Size(size.width, fade),
                            blendMode = BlendMode.DstIn
                        )
                    },
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                item(key = "suggestions") {
                    Column {
                        val hour = remember(isOpen) { java.time.LocalTime.now().hour }
                        Text(
                            text = when (hour) { in 5..11 -> "Buenos días"; in 12..18 -> "Buenas tardes"; else -> "Buenas noches" },
                            color = floatingInk, fontSize = 30.sp, fontWeight = FontWeight.Light,
                            style = floatingStyle(floatingInk), modifier = Modifier.padding(horizontal = 12.dp)
                        )
                        Text(
                            text = "Sugerencias para esta hora",
                            color = floatingInk.copy(alpha = 0.88f), fontSize = 14.sp, fontWeight = FontWeight.Medium,
                            style = floatingStyle(floatingInk),
                            modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 1.dp, bottom = 14.dp)
                        )
                        AppGrid(
                            suggestions, null, iconCache, iconStyle, tintColor, glassIntensity, badgesByPackage,
                            enableBadges, enableHaptics, ::launch, onLongPressApp
                        )
                    }
                }
                if (recentSearches.isNotEmpty()) item(key = "recents") {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Recientes", color = floatingInk, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                                style = floatingStyle(floatingInk), modifier = Modifier.weight(1f).padding(start = 12.dp)
                            )
                            Text(
                                text = "Borrar",
                                color = floatingInk.copy(alpha = 0.85f),
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                style = floatingStyle(floatingInk),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(onClick = onClearRecents)
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            recentSearches.forEach { term -> GlassChip(term, glassIntensity) { onQueryChange(term) } }
                        }
                    }
                }
                if (sourcesOff.isNotEmpty()) item(key = "sources") {
                    Column {
                        Text(
                            "Buscar también en", color = floatingInk, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                            style = floatingStyle(floatingInk), modifier = Modifier.padding(start = 12.dp, bottom = 10.dp)
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            sourcesOff.forEach { source ->
                                GlassChip(source.title, glassIntensity, Icons.Rounded.Add) { onTurnOnSource(source) }
                            }
                        }
                        Text(
                            text = if (SearchSource.WEB in sourcesOff) "Contactos, agenda y música se buscan solo dentro de tu teléfono. Con Internet, lo que escribes se envía a Wikipedia, YouTube y otros servicios, salvo si coincide con un contacto o una cita."
                            else "Contactos, agenda y música se buscan solo dentro de tu teléfono.",
                            color = floatingInk.copy(alpha = 0.85f),
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            style = floatingStyle(floatingInk),
                            modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp)
                        )
                    }
                }
            }
        }

        // ---- The pill that becomes the bar, and the bar that becomes the sheet: one single piece of glass ----
        LiquidGlassSurface(
            modifier = Modifier.layout { measurable, constraints ->
                val bar = bar(constraints)
                val s = sheet()
                val around = 8.dp.toPx() * s
                val left = bar.left - around
                val right = lerp(bar.left + bar.width, bar.endLeft + bar.wide + 8.dp.toPx(), s)
                val top = bar.top - around - rise.value.coerceAtLeast(0f) * progress().coerceIn(0f, 1f)
                val placeable = measurable.measure(
                    Constraints.fixed(
                        (right - left).roundToInt().coerceAtLeast(1),
                        (bar.top + bar.height + around - top).roundToInt().coerceAtLeast(1)
                    )
                )
                layout(constraints.maxWidth, constraints.maxHeight) {
                    placeable.place(left.roundToInt(), top.roundToInt())
                }
            },
            // Concentric with the search field it holds
            shape = RoundedCornerShape(33.dp),
            intensity = (glassIntensity + 0.10f).coerceAtMost(1f),
            lightBackdrop = !dark,
            darkBackdrop = dark,
            elevation = 10.dp,
            kind = LiquidGlassKind.LENS,
            body = sheet
        ) {
            val found = last[0]
            if (found != null && (writing || risen)) CompositionLocalProvider(LocalGlassInk provides sheetInk) {
                fun shows(group: String?) = filter == null || filter == group
                val statusBar = WindowInsets.statusBars
                val screen = LocalView.current
                Column(
                    modifier = Modifier
                        .layout { measurable, constraints ->
                            // Measured at its full size and hung from the bottom, so growing uncovers it upwards
                            val around = 8.dp.roundToPx()
                            val full = minOf(screen.width - 16.dp.roundToPx(), 576.dp.roundToPx()).coerceAtLeast(1)
                            val bottom = maxOf(ime.getBottom(this), navigation.getBottom(this))
                            val room = screen.height - bottom - statusBar.getTop(this) -
                                BarHeight.roundToPx() - around * 2 - 24.dp.roundToPx()
                            val placeable = measurable.measure(
                                Constraints(minWidth = full, maxWidth = full, maxHeight = room.coerceAtLeast(0))
                            )
                            resultsPx = placeable.height
                            layout(constraints.maxWidth, constraints.maxHeight) {
                                val hidden = constraints.maxHeight - BarHeight.roundToPx() - (around * sheet()).roundToInt()
                                placeable.place(constraints.maxWidth - full, hidden - placeable.height)
                            }
                        }
                        .graphicsLayer { alpha = ((sheet() - 0.35f) / 0.65f).coerceIn(0f, 1f) }
                        .pointerInput(Unit) { detectTapGestures { } }
                ) {
                    val list = rememberLazyListState()
                    var browsing by remember { mutableStateOf(false) }
                    LaunchedEffect(query, filter) { browsing = false }
                    LaunchedEffect(list) {
                        list.interactionSource.interactions.collect { if (it is DragInteraction.Start) browsing = true }
                    }
                    // Results that arrive later must not push the best one out of sight
                    LaunchedEffect(query, hits, web, filter) { if (!browsing) list.scrollToItem(0) }
                    // Nothing on the phone matches: searching elsewhere is then the likeliest next step
                    val placesFirst = found.hero == null
                    LazyColumn(
                        state = list,
                        userScrollEnabled = isOpen,
                        reverseLayout = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .graphicsLayer {
                                compositingStrategy =
                                    if (list.canScrollForward) CompositingStrategy.Offscreen else CompositingStrategy.Auto
                            }
                            .drawWithContent {
                                drawContent()
                                // What goes on above melts away before the clear edge of the glass
                                if (list.canScrollForward) drawRect(
                                    Brush.verticalGradient(
                                        0.15f to Color.Transparent, 1f to Color.Black, endY = 40.dp.toPx()
                                    ),
                                    size = Size(size.width, 40.dp.toPx()),
                                    blendMode = BlendMode.DstIn
                                )
                            },
                        contentPadding = PaddingValues(top = 14.dp, bottom = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.Bottom)
                    ) {
                        var index = 0
                        val present = mutableSetOf<String>()
                        fun piece(key: String, side: Dp = 8.dp, content: @Composable () -> Unit) {
                            val order = index++
                            present += key
                            item(key = key) {
                                Box(Modifier.animateItem(fadeInSpec = null, placementSpec = IosMotion.standard(), fadeOutSpec = null).padding(horizontal = side)) {
                                    Arriving(key, order, entered, content)
                                }
                            }
                        }
                        val placesRow: @Composable () -> Unit = {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp)
                            ) {
                                found.places.forEach { place ->
                                    PlaceButton(place, iconCache, iconStyle, tintColor, glassIntensity) {
                                        run(HitAction.Open(place.open))
                                    }
                                }
                            }
                        }

                        if (placesFirst && filter == null) piece("places", 0.dp, placesRow)

                        if (found.needsWeb && filter == null) piece("needsWeb") {
                            Column {
                                GroupTitle("Para responder esto hace falta internet")
                                Row(Modifier.padding(start = 10.dp)) {
                                    PlainChip("Activar", icon = Icons.Rounded.Add) { onTurnOnSource(SearchSource.WEB) }
                                }
                            }
                        }

                        found.web.weather?.takeIf { filter == null }?.let { w ->
                            piece("weather") { ColourCard(Color(0xFF2468C8)) { WeatherRow(w) } }
                        }

                        if (found.hero != null && shows(found.heroGroup)) piece("hero") {
                            HeroCard(
                                found.hero, iconCache, iconStyle, tintColor, glassIntensity,
                                onCopy = ::copy, onRun = ::run,
                                onOpenApp = { launch(it, null) }, onLongPressApp = onLongPressApp
                            )
                        }

                        if (found.gridApps.isNotEmpty() && shows(APPS)) piece("apps") {
                            Column {
                                GroupTitle("Apps")
                                AppGrid(
                                    found.gridApps, sheetInk, iconCache, iconStyle, tintColor, glassIntensity, badgesByPackage,
                                    enableBadges, enableHaptics, ::launch, onLongPressApp
                                )
                            }
                        }

                        found.sections.filter { shows(it.first.short()) }.forEach { (kind, matches) ->
                            piece(kind.name) {
                                Column {
                                    GroupTitle(kind.title)
                                    matches.forEach { hit ->
                                        key(hit.id) { HitRow(hit, iconCache, iconStyle, tintColor, glassIntensity, ::run) }
                                    }
                                }
                            }
                        }

                        found.web.article?.takeIf { shows(WEB) }?.let { a ->
                            piece("article") { ArticleRow(a) { run(open(a.url)) } }
                        }

                        if (found.web.videos.isNotEmpty() && shows(VIDEOS)) piece("videos", 0.dp) {
                            Column {
                                GroupTitle("YouTube", 20.dp)
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    found.web.videos.forEach { video ->
                                        key(video.id) {
                                            VideoCard(video) { run(open("https://www.youtube.com/watch?v=" + video.id)) }
                                        }
                                    }
                                }
                            }
                        }

                        found.web.notice?.takeIf { filter == null }?.let { text ->
                            piece("notice") {
                                Text(
                                    text, color = sheetInk.copy(alpha = 0.72f), fontSize = 12.5.sp,
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                )
                            }
                        }

                        if (!placesFirst && filter == null) piece("places", 0.dp) {
                            Column {
                                GroupTitle("Buscar «${found.query.trim()}» en", 20.dp)
                                placesRow()
                            }
                        }
                        // What left and comes back enters again, instead of appearing under what is still moving
                        entered.retainAll(present)
                    }
                    if (found.groups.size > 1) Filters(found.groups, filter) { picked = it }
                    Spacer(Modifier.height(if (found.groups.size > 1) 4.dp else 8.dp))
                }
            }
        }

        // ---- Close: its own drop of glass, until the sheet reaches it and takes it in ----
        val closePlace = Modifier.layout { measurable, constraints ->
            val bar = bar(constraints)
            val size = BarHeight.roundToPx()
            val placeable = measurable.measure(Constraints.fixed(size, size))
            layout(size, size) {
                placeable.place((bar.endLeft + bar.wide - size).roundToInt(), bar.endTop.roundToInt())
            }
        }.graphicsLayer {
            val p = ((progress() - 0.45f) / 0.55f).coerceIn(0f, 1.1f)
            alpha = p.coerceAtMost(1f)
            scaleX = 0.4f + 0.6f * p
            scaleY = scaleX
        }
        LiquidGlassSurface(
            modifier = closePlace.graphicsLayer { alpha = 1f - sheet() },
            shape = CircleShape,
            intensity = (glassIntensity + 0.10f).coerceAtMost(1f),
            elevation = 10.dp,
            kind = LiquidGlassKind.LENS
        ) {}

        // ---- The field ----
        val well = if (dark) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.52f)
        Box(
            modifier = Modifier
                .layout { measurable, constraints ->
                    val bar = bar(constraints)
                    val placeable = measurable.measure(
                        Constraints.fixed(bar.width.roundToInt().coerceAtLeast(1), bar.height.roundToInt().coerceAtLeast(1))
                    )
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        placeable.place(bar.left.roundToInt(), bar.top.roundToInt())
                    }
                }
                .drawBehind { drawRoundRect(well, cornerRadius = CornerRadius(size.height / 2f), alpha = sheet()) }
        ) {
            // The pill's own label hands over to the field
            Row(
                modifier = Modifier
                    .align(Alignment.Center)
                    .graphicsLayer { alpha = (1f - progress() * 3.2f).coerceIn(0f, 1f) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Search, null, tint = Color.White, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(4.dp))
                Text("Buscar", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
            }
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = ((progress() - 0.40f) * 2.6f).coerceIn(0f, 1f) }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Search, null, tint = barInk.copy(alpha = 0.85f), modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Text(
                        text = "Buscar en todo",
                        color = barInk.copy(alpha = 0.78f),
                        fontSize = 17.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (isOpen) BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        cursorBrush = SolidColor(if (onSheet && !dark) GlassPalette.AccentBlue else GlassPalette.AccentCyan),
                        textStyle = TextStyle(color = barInk, fontSize = 17.sp),
                        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { submit() }),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus)
                    )
                }
                if (query.isNotEmpty()) Box(
                    modifier = Modifier.size(40.dp).clip(CircleShape).clickable { onQueryChange("") },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier.size(20.dp).background(barInk.copy(alpha = 0.18f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Close, "Limpiar", tint = barInk, modifier = Modifier.size(13.dp))
                    }
                }
            }
        }
        Box(
            modifier = closePlace
                .liquidPress(onClick = onDismiss)
                .drawBehind { drawCircle(well, alpha = sheet()) },
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Rounded.Close, "Cerrar", tint = barInk, modifier = Modifier.size(22.dp)) }
    }
}

/** Before Android 11 the keyboard's height is only reported to windows that resize for it. */
@Composable
internal fun KeyboardMakesRoom(active: Boolean) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) return
    val context = LocalContext.current
    val window = remember(context) {
        generateSequence(context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>().firstOrNull()?.window
    }
    DisposableEffect(active, window) {
        @Suppress("DEPRECATION")
        if (active) window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        onDispose { if (active) window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING) }
    }
}

private class Found(
    val query: String, val hero: Hero?, val heroGroup: String?, val gridApps: List<AppInfo>,
    val sections: List<Pair<HitKind, List<SearchHit>>>, val groups: List<String>,
    val web: WebResults, val places: List<SearchPlace>, val needsWeb: Boolean
)

private class BarFrame(
    val left: Float, val top: Float, val width: Float, val height: Float,
    val endLeft: Float, val endTop: Float, val wide: Float
)

private const val APPS = "Apps"
private const val VIDEOS = "Videos"
private const val WEB = "Web"

private fun HitKind.short() = when (this) {
    HitKind.SHORTCUT -> "En tus apps"
    HitKind.SETTING -> "Ajustes"
    else -> title
}

/** The best result, whatever it is. */
internal sealed interface Hero {
    data class Answer(val question: String, val answer: String) : Hero
    data class Hit(val hit: SearchHit) : Hero
    data class App(val app: AppInfo, val shortcuts: List<AppShortcutItem>, val note: String? = null) : Hero
}

// ---------------- Pieces ----------------

/** Comes up from the bar like a drop, each a little after the one below; only the first time it appears. */
@Composable
private fun Arriving(key: String, order: Int, entered: MutableSet<String>, content: @Composable () -> Unit) {
    val arrival = remember { Animatable(if (entered.add(key)) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (arrival.value < 1f) {
            delay(minOf(order, 5) * 38L)
            arrival.animateTo(1f, IosMotion.spotlight())
        }
    }
    Box(
        Modifier.fillMaxWidth().graphicsLayer {
            val a = arrival.value
            alpha = a.coerceIn(0f, 1f)
            translationY = (1f - a) * 30.dp.toPx()
            scaleX = 0.95f + 0.05f * a
            scaleY = scaleX
        }
    ) { content() }
}

internal fun floatingStyle(ink: Color) = TextStyle(
    shadow = Shadow(
        color = if (ink == Color.White) Color.Black.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.5f),
        offset = Offset(0f, 1.5f), blurRadius = 8f
    )
)

/** Coloured glass set in the sheet, with the same lamp on its rim. */
@Composable
private fun ColourCard(colour: Color, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    LiquidGlassSurface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(25.dp),
        fill = readable(colour).copy(alpha = 0.92f)
    ) { content() }
}

@Composable
internal fun HeroCard(
    hero: Hero,
    iconCache: IconCache,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float,
    onCopy: (String) -> Unit,
    onRun: (HitAction) -> Unit,
    onOpenApp: (AppInfo) -> Unit,
    onLongPressApp: (AppInfo, Rect?) -> Unit
) {
    val packages = LocalSpotlightApps.current
    val target = when (hero) {
        is Hero.Answer -> Color(0xFF2B5FD9)
        is Hero.App -> rememberIconColour(hero.app, iconCache)
        is Hero.Hit -> when (val icon = hero.hit.icon) {
            is HitIcon.App -> packages[icon.packageName]?.let { rememberIconColour(it, iconCache) } ?: Slate
            is HitIcon.Symbol -> if (icon.symbol == HitSymbol.SETTING) Slate else icon.symbol.look().second
            is HitIcon.Person -> PersonColours[(icon.name.hashCode() and 0x7fffffff) % PersonColours.size]
        }
    }
    // One card that turns into the next result, instead of a card per result blinking in and out
    val colour by animateColorAsState(target, IosMotion.standard(), label = "heroColour")
    ColourCard(colour) {
        AnimatedContent(
            targetState = hero,
            contentKey = {
                when (it) {
                    is Hero.Answer -> "answer"
                    is Hero.Hit -> it.hit.id
                    is Hero.App -> it.app.key
                }
            },
            transitionSpec = {
                (fadeIn(tween(180, delayMillis = 50)) togetherWith fadeOut(tween(110)))
                    .using(SizeTransform(clip = false) { _, _ -> IosMotion.standard() })
            },
            label = "hero"
        ) { shown ->
            when (shown) {
                is Hero.Answer -> Row(
                    modifier = Modifier.fillMaxWidth().clickable { onCopy(shown.answer) }
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            shown.question, color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = shown.answer,
                            color = Color.White,
                            fontSize = if (shown.answer.length > 14) 21.sp else 32.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(Icons.Rounded.ContentCopy, "Copiar", tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(20.dp))
                }
                is Hero.App -> TopApp(
                    shown.app, shown.note, shown.shortcuts, iconCache, iconStyle, tintColor, glassIntensity,
                    onOpen = { onOpenApp(shown.app) },
                    onLongPress = { onLongPressApp(shown.app, it) },
                    onShortcut = { onRun(HitAction.Shortcut(it)) }
                )
                is Hero.Hit -> HitRow(shown.hit, iconCache, iconStyle, tintColor, glassIntensity, onRun, large = true)
            }
        }
    }
}

private val Slate = Color(0xFF3D5C94)
private val PersonColours = listOf(
    Color(0xFFC23A5E), Color(0xFF7A48C8), Color(0xFF2E67C9), Color(0xFF1C7D74), Color(0xFFB4531F), Color(0xFF8A3E9C)
)

/** Dark enough for white text on it. */
private fun readable(colour: Color): Color {
    var c = colour
    repeat(20) { if (c.luminance() > 0.17f) c = androidx.compose.ui.graphics.lerp(c, Color.Black, 0.08f) }
    return c
}

private val iconColours = LruCache<String, Color>(64)

@Composable
private fun rememberIconColour(app: AppInfo, iconCache: IconCache): Color {
    val icon = rememberAppIconBitmap(app, iconCache)
    val colour by produceState(iconColours.get(app.key) ?: Slate, app.key, icon) {
        val known = iconColours.get(app.key)
        if (known != null) value = known else if (icon != null) {
            value = withContext(Dispatchers.Default) { runCatching { mainColour(icon) }.getOrDefault(Slate) }
                .also { iconColours.put(app.key, it) }
        }
    }
    return colour
}

private fun mainColour(icon: ImageBitmap): Color {
    val soft = icon.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false) ?: return Slate
    val small = Bitmap.createScaledBitmap(soft, 20, 20, true)
    val pixels = IntArray(400)
    small.getPixels(pixels, 0, 20, 0, 0, 20, 20)
    // Twelve hues vote with how vivid they are; averaging them all would turn a colourful icon brown
    val votes = Array(12) { FloatArray(4) }
    val hsv = FloatArray(3)
    pixels.forEach { px ->
        if (px ushr 24 < 160) return@forEach
        android.graphics.Color.colorToHSV(px, hsv)
        val weight = hsv[1] * hsv[1] * hsv[2]
        val v = votes[(hsv[0] / 30f).toInt().coerceIn(0, 11)]
        v[0] += weight
        v[1] += weight * android.graphics.Color.red(px)
        v[2] += weight * android.graphics.Color.green(px)
        v[3] += weight * android.graphics.Color.blue(px)
    }
    val best = votes.maxByOrNull { it[0] } ?: return Slate
    if (best[0] < 8f) return Slate
    return Color((best[1] / best[0]).toInt(), (best[2] / best[0]).toInt(), (best[3] / best[0]).toInt())
}

/** What kind of result to keep. The mark slides from one to the other. */
@Composable
private fun Filters(groups: List<String>, picked: String?, onPick: (String?) -> Unit) {
    val ink = LocalGlassInk.current
    val spots = remember { mutableStateMapOf<String, Pair<Float, Float>>() }
    val all = "Todo"
    val current = spots[picked ?: all]
    // Only once it has a place, so it does not grow out of nothing the first time
    val left = current?.let { animateFloatAsState(it.first, IosMotion.lensSnap(), label = "filterLeft") }
    val width = current?.let { animateFloatAsState(it.second, IosMotion.lensSnap(), label = "filterWidth") }
    Row(
        modifier = Modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .drawBehind {
                val h = 34.dp.toPx()
                if (left != null && width != null) drawRoundRect(
                    ink.copy(alpha = 0.90f), Offset(left.value, (size.height - h) / 2f), Size(width.value, h), CornerRadius(h / 2f)
                )
            },
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        (listOf(all) + groups).forEach { name ->
            key(name) {
                val on = name == (picked ?: all)
                val text by animateColorAsState(
                    if (!on) ink else if (ink == Color.White) DarkGlassInk else Color.White, tween(160), label = "filterInk"
                )
                Box(
                    modifier = Modifier
                        .height(44.dp)
                        .onPlaced { spots[name] = it.positionInParent().x to it.size.width.toFloat() }
                        .clip(CircleShape)
                        .selectable(selected = on, role = Role.Tab) { onPick(name.takeIf { it != all }) }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) { Text(name, color = text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
            }
        }
    }
}

@Composable
internal fun GroupTitle(text: String, start: Dp = 12.dp) {
    Text(
        text = text,
        color = LocalGlassInk.current.copy(alpha = 0.70f),
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(start = start, end = 12.dp, top = 2.dp, bottom = 7.dp)
    )
}

@Composable
private fun GlassChip(text: String, glassIntensity: Float, icon: ImageVector? = null, onClick: () -> Unit) {
    LiquidGlassSurface(
        modifier = Modifier.liquidPress(onClick = onClick),
        shape = CircleShape,
        intensity = glassIntensity,
        elevation = 3.dp,
        kind = LiquidGlassKind.LENS
    ) { ChipLabel(text, icon) }
}

@Composable
private fun PlainChip(text: String, icon: ImageVector? = null, onClick: () -> Unit) {
    Box(
        Modifier.clip(CircleShape).background(LocalGlassInk.current.copy(alpha = 0.14f)).clickable(onClick = onClick)
    ) { ChipLabel(text, icon) }
}

@Composable
private fun ChipLabel(text: String, icon: ImageVector?) {
    val ink = LocalGlassInk.current
    Row(
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, null, tint = ink, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, color = ink, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun AppGrid(
    apps: List<AppInfo>,
    labelColor: Color?,
    iconCache: IconCache,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float,
    badgesByPackage: Map<String, Int>,
    enableBadges: Boolean,
    enableHaptics: Boolean,
    onLaunch: (AppInfo, Rect?) -> Unit,
    onLongPress: (AppInfo, Rect?) -> Unit
) {
    Column(
        modifier = Modifier.padding(bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        apps.chunked(4).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth()) {
                for (i in 0 until 4) {
                    val app = row.getOrNull(i)
                    if (app == null) Spacer(Modifier.weight(1f)) else key(app.key) {
                        IosAppIcon(
                            app = app,
                            iconCache = iconCache,
                            iconStyle = iconStyle,
                            tintColor = tintColor,
                            glassIntensity = glassIntensity,
                            iconSize = 54.dp,
                            showLabel = true,
                            labelColor = labelColor,
                            badgeCount = if (enableBadges) badgesByPackage[app.packageName] ?: 0 else 0,
                            enableHaptics = enableHaptics,
                            onClick = { rect -> onLaunch(app, rect) },
                            onLongClick = { rect -> onLongPress(app, rect) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TopApp(
    app: AppInfo,
    note: String?,
    shortcuts: List<AppShortcutItem>,
    iconCache: IconCache,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float,
    onOpen: () -> Unit,
    onLongPress: (Rect?) -> Unit,
    onShortcut: (AppShortcutItem) -> Unit
) {
    // Registered like any icon, so the app grows out of this one and not out of the middle of the screen
    val place = remember(app.key) { CoordinatesHolder() }
    RegisterIconPlace(app.key, place)
    Column {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onOpen, onLongClick = { onLongPress(place.rootRect()) })
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.onGloballyPositioned { place.coordinates = it }) {
            AppTile(app, 56.dp, iconCache, iconStyle, tintColor, glassIntensity)
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                app.label, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(note ?: app.category.displayName, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, maxLines = 1)
        }
    }
    if (shortcuts.isNotEmpty()) Row(
        modifier = Modifier
            .horizontalScroll(rememberScrollState())
            .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        shortcuts.forEach { s -> PlainChip(s.label) { onShortcut(s) } }
    }
    }
}

@Composable
internal fun AppTile(
    app: AppInfo, size: Dp, iconCache: IconCache, iconStyle: IconStyle, tintColor: Color, glassIntensity: Float
) {
    val live = if (LocalIconPackPackage.current == null) Ios26IconPack.liveIconTypeFor(app) else null
    IosIconTile(
        bitmap = if (live == null) rememberAppIconBitmap(app, iconCache) else null,
        fallbackLetter = app.label.firstOrNull()?.uppercase() ?: "?",
        iconStyle = iconStyle,
        tintColor = tintColor,
        glassIntensity = glassIntensity,
        size = size,
        liveIconType = live
    )
}

private fun open(address: String) = HitAction.Open(Intent(Intent.ACTION_VIEW, Uri.parse(address)))

@Composable
private fun WeatherRow(w: WebWeather) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                w.place, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            Text(w.sky, color = Color.White.copy(alpha = 0.88f), fontSize = 14.sp)
            Text("Máx ${w.high}°  Mín ${w.low}°", color = Color.White.copy(alpha = 0.88f), fontSize = 13.sp)
        }
        Text("${w.now}°", color = Color.White, fontSize = 46.sp, fontWeight = FontWeight.Light)
    }
}

@Composable
private fun ArticleRow(a: WebArticle, onClick: () -> Unit) {
    val ink = LocalGlassInk.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(25.dp))
            .background(Color.White.copy(alpha = if (ink == Color.White) 0.09f else 0.46f))
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        a.image?.let {
            RemoteImage(it, Modifier.size(92.dp).clip(RoundedCornerShape(16.dp)))
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp, vertical = 2.dp)) {
            Text(
                a.title, color = ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text("Wikipedia", color = ink.copy(alpha = 0.70f), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text(
                a.summary, color = ink.copy(alpha = 0.92f), fontSize = 14.sp, lineHeight = 18.sp,
                maxLines = 3, overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun VideoCard(video: WebVideo, onClick: () -> Unit) {
    val ink = LocalGlassInk.current
    Column(modifier = Modifier.width(208.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick)) {
        RemoteImage(video.thumbnail, Modifier.fillMaxWidth().height(117.dp).clip(RoundedCornerShape(14.dp)))
        Spacer(Modifier.height(7.dp))
        Text(
            video.title, color = ink, fontSize = 13.5.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium,
            maxLines = 2, overflow = TextOverflow.Ellipsis
        )
        Text(
            video.channel, color = ink.copy(alpha = 0.70f), fontSize = 12.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

/** A few pictures kept in memory, so typing one more letter does not download them again. */
private val pictures = LruCache<String, ImageBitmap>(24)

@Composable
private fun RemoteImage(address: String, modifier: Modifier) {
    val picture by produceState(pictures.get(address), address) {
        if (value == null) value = withContext(Dispatchers.IO) {
            runCatching {
                val c = URL(address).openConnection().apply {
                    connectTimeout = 5_000
                    readTimeout = 6_000
                    setRequestProperty("User-Agent", "GlassOS26 (https://github.com/marriohndz-creator/glassos-26-launcher)")
                }
                c.getInputStream().use { BitmapFactory.decodeStream(it) }?.asImageBitmap()
            }.getOrNull()
        }?.also { pictures.put(address, it) }
    }
    Box(modifier.background(LocalGlassInk.current.copy(alpha = 0.10f))) {
        picture?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    }
}

/** Resolves package names into the apps the launcher already knows. */
val LocalSpotlightApps = androidx.compose.runtime.staticCompositionLocalOf<Map<String, AppInfo>> { emptyMap() }

@Composable
internal fun HitRow(
    hit: SearchHit,
    iconCache: IconCache,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float,
    onRun: (HitAction) -> Unit,
    large: Boolean = false
) {
    val ink = LocalGlassInk.current
    val tile = if (large) 50.dp else 40.dp
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(if (large) 25.dp else 18.dp))
            .clickable { onRun(hit.action) }
            .padding(start = 12.dp, end = 8.dp, top = if (large) 14.dp else 7.dp, bottom = if (large) 14.dp else 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        when (val icon = hit.icon) {
            is HitIcon.App -> {
                val app = LocalSpotlightApps.current[icon.packageName]
                if (app != null) AppTile(app, tile, iconCache, iconStyle, tintColor, glassIntensity)
                else SymbolTile(HitSymbol.MUSIC, tile, large)
            }
            is HitIcon.Symbol -> SymbolTile(icon.symbol, tile, large)
            is HitIcon.Person -> PersonTile(icon, tile, large)
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                hit.title, color = ink, fontSize = if (large) 19.sp else 16.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            if (hit.subtitle.isNotEmpty()) Text(
                hit.subtitle, color = ink.copy(alpha = if (large) 0.88f else 0.70f), fontSize = 13.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        hit.buttons.forEach { button ->
            val (icon, tint, name) = when (button.kind) {
                HitButtonKind.CALL -> Triple(Icons.Rounded.Call, Color(0xFF1E8E3E), "Llamar")
                HitButtonKind.MESSAGE -> Triple(Icons.Rounded.Sms, GlassPalette.AccentBlue, "Mensaje")
                HitButtonKind.WHATSAPP -> Triple(Icons.AutoMirrored.Rounded.Chat, Color(0xFF128C4A), "WhatsApp")
            }
            Box(
                modifier = Modifier.size(44.dp).clip(CircleShape).clickable { onRun(button.action) },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier.size(if (large) 40.dp else 34.dp).background(ink.copy(alpha = if (large) 0.24f else 0.09f), CircleShape),
                    contentAlignment = Alignment.Center
                ) { Icon(icon, name, tint = if (ink == Color.White) Color.White else tint, modifier = Modifier.size(if (large) 21.dp else 18.dp)) }
            }
        }
    }
}

private fun HitSymbol.look(): Pair<ImageVector, Color> = when (this) {
    HitSymbol.ALARM -> Icons.Rounded.Alarm to Color(0xFFFF9F0A)
    HitSymbol.TIMER -> Icons.Rounded.Timer to Color(0xFFFF9F0A)
    HitSymbol.TORCH -> Icons.Rounded.FlashlightOn to Color(0xFF5E5CE6)
    HitSymbol.PHONE -> Icons.Rounded.Call to Color(0xFF30B350)
    HitSymbol.EVENT -> Icons.Rounded.Event to Color(0xFFFF453A)
    HitSymbol.SETTING -> Icons.Rounded.Settings to Color(0xFF7C7C84)
    HitSymbol.TRANSLATE -> Icons.Rounded.Translate to Color(0xFF2F7CF6)
    HitSymbol.MUSIC -> Icons.Rounded.MusicNote to Color(0xFFFF375F)
}

/** On a card of its own colour ([onColour]) the tile is only a lighter patch. */
@Composable
private fun SymbolTile(symbol: HitSymbol, size: Dp, onColour: Boolean) {
    val (icon, color) = symbol.look()
    Box(
        modifier = Modifier.size(size)
            .background(if (onColour) Color.White.copy(alpha = 0.24f) else color, RoundedCornerShape(size * 0.25f)),
        contentAlignment = Alignment.Center
    ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(size * 0.55f)) }
}

@Composable
private fun PersonTile(person: HitIcon.Person, size: Dp, onColour: Boolean) {
    val context = LocalContext.current
    val photo by produceState<ImageBitmap?>(null, person.photoUri) {
        value = person.photoUri?.let { uri ->
            withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(Uri.parse(uri))
                        ?.use { BitmapFactory.decodeStream(it) }?.asImageBitmap()
                }.getOrNull()
            }
        }
    }
    val shown = photo
    if (shown != null) {
        Image(shown, null, contentScale = ContentScale.Crop, modifier = Modifier.size(size).clip(CircleShape))
    } else {
        Box(
            modifier = Modifier.size(size).background(if (onColour) Color.White.copy(alpha = 0.26f) else Color(0xFF6B7B9C), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                person.name.split(' ').filter { it.isNotEmpty() }.take(2).joinToString("") { it.take(1).uppercase() },
                color = Color.White, fontSize = if (onColour) 18.sp else 15.sp, fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun PlaceButton(
    place: SearchPlace, iconCache: IconCache, iconStyle: IconStyle, tintColor: Color, glassIntensity: Float, onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(60.dp, 56.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClickLabel = "Buscar en ${place.name}", onClick = onClick)
            .semantics { contentDescription = place.name },
        contentAlignment = Alignment.Center
    ) {
        val app = place.packageName?.let { LocalSpotlightApps.current[it] }
        if (app != null) AppTile(app, 46.dp, iconCache, iconStyle, tintColor, glassIntensity) else Box(
            modifier = Modifier.size(46.dp).background(GlassPalette.AccentBlue, RoundedCornerShape(11.5.dp)),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Rounded.Public, null, tint = Color.White, modifier = Modifier.size(25.dp)) }
    }
}
