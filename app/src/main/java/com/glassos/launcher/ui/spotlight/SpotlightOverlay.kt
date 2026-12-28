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
import androidx.compose.animation.animateContentSize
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
import androidx.compose.material3.HorizontalDivider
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Private things Spotlight may look into once the user turns them on. */
enum class SearchSource(val title: String) { CONTACTS("Contactos"), CALENDAR("Agenda"), MUSIC("Música que escuchas"), WEB("Internet") }

private val BarHeight = 50.dp

/**
 * Spotlight. The search pill above the Dock stretches into the search bar, next to the keyboard, and the
 * results come in above it. [progress] is 0..1 and follows the finger while pulling down; it is read only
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

    // Before Android 11 the keyboard's height is only reported to windows that resize for it
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
        val window = remember(context) {
            generateSequence(context) { (it as? ContextWrapper)?.baseContext }
                .filterIsInstance<Activity>().firstOrNull()?.window
        }
        DisposableEffect(isOpen, window) {
            @Suppress("DEPRECATION")
            if (isOpen) window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            onDispose { window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING) }
        }
    }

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
    val shownWeb = if (web.query == query) web else WebResults()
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
    val sections = remember(hits) { hits.groupBy { it.kind }.toList() }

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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind { drawRect(Color(0xFF0A0F1A), alpha = 0.34f * progress().coerceIn(0f, 1f)) }
            .then(
                if (isOpen) Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                ) else Modifier
            )
    ) {
        // ---- Results ----
        val list = rememberLazyListState()
        var browsing by remember { mutableStateOf(false) }
        LaunchedEffect(query) { browsing = false }
        LaunchedEffect(list) {
            list.interactionSource.interactions.collect { if (it is DragInteraction.Start) browsing = true }
        }
        // Results that arrive later go above the ones on screen, and the list would keep them out of sight
        LaunchedEffect(query, hits, web) { if (!browsing) list.scrollToItem(0) }
        LazyColumn(
            state = list,
            userScrollEnabled = isOpen,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .statusBarsPadding()
                .windowInsetsPadding(ime.union(navigation))
                .padding(bottom = BarHeight + 20.dp)
                .graphicsLayer {
                    val p = ((progress() - 0.50f) / 0.50f).coerceIn(0f, 1.05f)
                    alpha = p.coerceAtMost(1f)
                    translationY = (1f - p) * 46.dp.toPx()
                    scaleX = 0.94f + 0.06f * p
                    scaleY = 0.94f + 0.06f * p
                },
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val move = IosMotion.standard<androidx.compose.ui.unit.IntOffset>()

            if (query.isBlank()) {
                item(key = "suggestions") {
                    Pane(glassIntensity, Modifier.animateItem(placementSpec = move)) {
                        PaneTitle("Sugerencias")
                        AppGrid(
                            suggestions, iconCache, iconStyle, tintColor, glassIntensity, badgesByPackage,
                            enableBadges, enableHaptics, ::launch, onLongPressApp
                        )
                    }
                }
                if (recentSearches.isNotEmpty()) item(key = "recents") {
                    Pane(glassIntensity, Modifier.animateItem(placementSpec = move)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PaneTitle("Recientes", Modifier.weight(1f))
                            Text(
                                text = "Borrar",
                                color = GlassPalette.AccentCyan,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(onClick = onClearRecents)
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                            )
                        }
                        FlowRow(
                            modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            recentSearches.forEach { term -> Chip(term) { onQueryChange(term) } }
                        }
                    }
                }
                if (sourcesOff.isNotEmpty()) item(key = "sources") {
                    Pane(glassIntensity, Modifier.animateItem(placementSpec = move)) {
                        PaneTitle("Buscar también en")
                        FlowRow(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            sourcesOff.forEach { source ->
                                Chip(source.title, icon = Icons.Rounded.Add) { onTurnOnSource(source) }
                            }
                        }
                        Text(
                            text = if (SearchSource.WEB in sourcesOff) "Contactos, agenda y música se buscan solo dentro de tu teléfono. Con Internet, lo que escribes se envía a Wikipedia, YouTube y otros servicios, salvo si coincide con un contacto o una cita."
                            else "Contactos, agenda y música se buscan solo dentro de tu teléfono.",
                            color = Color.White.copy(alpha = 0.62f),
                            fontSize = 12.sp,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 14.dp)
                        )
                    }
                }
            } else {
                if (answer != null) item(key = "answer") {
                    Pane(
                        glassIntensity,
                        Modifier.animateItem(placementSpec = move).clickable { copy(answer.second) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(answer.first, color = Color.White.copy(alpha = 0.70f), fontSize = 14.sp, maxLines = 1)
                                Text(
                                    text = answer.second,
                                    color = Color.White,
                                    fontSize = if (answer.second.length > 14) 21.sp else 32.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                Icons.Rounded.ContentCopy, "Copiar",
                                tint = Color.White.copy(alpha = 0.75f), modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                if (needsWeb) item(key = "needsWeb") {
                    Pane(glassIntensity, Modifier.animateItem(placementSpec = move)) {
                        PaneTitle("Para responder esto hace falta internet")
                        Row(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp)) {
                            Chip("Activar", icon = Icons.Rounded.Add) { onTurnOnSource(SearchSource.WEB) }
                        }
                    }
                }

                shownWeb.weather?.let { w ->
                    item(key = "weather") {
                        Pane(glassIntensity, Modifier.animateItem(placementSpec = move)) { WeatherRow(w) }
                    }
                }

                val hitSection: (Pair<HitKind, List<SearchHit>>) -> Unit = { (kind, found) ->
                    item(key = kind.name) {
                        Pane(glassIntensity, Modifier.animateItem(placementSpec = move)) {
                            PaneTitle(kind.title)
                            found.forEachIndexed { i, hit ->
                                key(hit.id) {
                                    if (i > 0) RowDivider()
                                    HitRow(hit, iconCache, iconStyle, tintColor, glassIntensity, ::run)
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                        }
                    }
                }

                if (leading != null) sections.filter { it.first == leading.kind }.forEach(hitSection)

                if (topApp != null) item(key = "apps") {
                    Pane(glassIntensity, Modifier.animateItem(placementSpec = move)) {
                        TopApp(
                            topApp.first, topShortcuts, iconCache, iconStyle, tintColor, glassIntensity,
                            onOpen = { launch(topApp.first, null) },
                            onLongPress = { onLongPressApp(topApp.first, it) },
                            onShortcut = { run(HitAction.Shortcut(it)) }
                        )
                        val others = apps.drop(1).take(4).map { it.first }
                        if (others.isNotEmpty()) {
                            RowDivider(start = 16.dp)
                            Spacer(Modifier.height(12.dp))
                            AppGrid(
                                others, iconCache, iconStyle, tintColor, glassIntensity, badgesByPackage,
                                enableBadges, enableHaptics, ::launch, onLongPressApp
                            )
                        }
                    }
                }

                sections.filter { it.first != leading?.kind }.forEach(hitSection)

                if (shownWeb.videos.isNotEmpty()) item(key = "videos") {
                    Pane(glassIntensity, Modifier.animateItem(placementSpec = move)) {
                        PaneTitle("YouTube")
                        Row(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            shownWeb.videos.forEach { video ->
                                key(video.id) {
                                    VideoCard(video) { run(open("https://www.youtube.com/watch?v=" + video.id)) }
                                }
                            }
                        }
                    }
                }

                shownWeb.article?.let { a ->
                    item(key = "article") {
                        Pane(
                            glassIntensity,
                            Modifier.animateItem(placementSpec = move).clickable { run(open(a.url)) }
                        ) { ArticleRow(a) }
                    }
                }

                shownWeb.notice?.let { text ->
                    item(key = "notice") {
                        Text(
                            text, color = Color.White.copy(alpha = 0.7f), fontSize = 12.5.sp,
                            modifier = Modifier.animateItem(placementSpec = move).padding(horizontal = 16.dp)
                        )
                    }
                }

                item(key = "places") {
                    Pane(glassIntensity, Modifier.animateItem(placementSpec = move)) {
                        PaneTitle("Buscar «${query.trim()}» en")
                        Row(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(start = 8.dp, end = 8.dp, bottom = 12.dp)
                        ) {
                            places.forEach { place ->
                                PlaceButton(place, iconCache, iconStyle, tintColor, glassIntensity) {
                                    run(HitAction.Open(place.open))
                                }
                            }
                        }
                    }
                }
            }
        }

        // ---- The pill that becomes the bar ----
        LiquidGlassSurface(
            modifier = Modifier.layout { measurable, constraints ->
                val p = progress().coerceIn(0f, 1.04f)
                val margin = 16.dp.toPx()
                val closeRoom = (BarHeight + 10.dp).toPx()
                val barHeight = BarHeight.toPx()
                val bottom = maxOf(ime.getBottom(this), navigation.getBottom(this)) + 10.dp.toPx()
                val wide = minOf(constraints.maxWidth - margin * 2, 560.dp.toPx())
                val endLeft = (constraints.maxWidth - wide) / 2f
                val endTop = constraints.maxHeight - bottom - barHeight
                val pill = pillRect()
                val startWidth = pill?.width ?: 84.dp.toPx()
                val startHeight = pill?.height ?: 28.dp.toPx()
                val startLeft = pill?.left ?: ((constraints.maxWidth - startWidth) / 2f)
                val startTop = pill?.top ?: (constraints.maxHeight - 146.dp.toPx())
                val w = lerp(startWidth, wide - closeRoom, p).roundToInt().coerceAtLeast(1)
                val h = lerp(startHeight, barHeight, p).roundToInt().coerceAtLeast(1)
                val placeable = measurable.measure(Constraints.fixed(w, h))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    placeable.place(
                        lerp(startLeft, endLeft, p).roundToInt(),
                        lerp(startTop, endTop, p).roundToInt()
                    )
                }
            },
            shape = CircleShape,
            intensity = (glassIntensity + 0.10f).coerceAtMost(1f),
            elevation = 10.dp,
            kind = LiquidGlassKind.LENS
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
                Icon(Icons.Rounded.Search, null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Text(
                        text = "Buscar en todo",
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 17.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (isOpen) BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        cursorBrush = SolidColor(GlassPalette.AccentCyan),
                        textStyle = TextStyle(color = Color.White, fontSize = 17.sp),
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
                        modifier = Modifier.size(20.dp).background(Color.White.copy(alpha = 0.28f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Close, "Limpiar", tint = Color.White, modifier = Modifier.size(13.dp))
                    }
                }
            }
        }

        // ---- Close ----
        LiquidGlassSurface(
            modifier = Modifier
                .layout { measurable, constraints ->
                    val size = BarHeight.roundToPx()
                    val wide = minOf(constraints.maxWidth - 32.dp.toPx(), 560.dp.toPx())
                    val bottom = maxOf(ime.getBottom(this), navigation.getBottom(this)) + 10.dp.toPx()
                    val placeable = measurable.measure(Constraints.fixed(size, size))
                    layout(size, size) {
                        placeable.place(
                            ((constraints.maxWidth + wide) / 2f - size).roundToInt(),
                            (constraints.maxHeight - bottom - size).roundToInt()
                        )
                    }
                }
                .graphicsLayer {
                    val p = ((progress() - 0.45f) / 0.55f).coerceIn(0f, 1.1f)
                    alpha = p.coerceAtMost(1f)
                    scaleX = 0.4f + 0.6f * p
                    scaleY = 0.4f + 0.6f * p
                }
                .liquidPress(shape = CircleShape, haptic = enableHaptics, onClick = onDismiss),
            shape = CircleShape,
            intensity = (glassIntensity + 0.10f).coerceAtMost(1f),
            elevation = 10.dp,
            kind = LiquidGlassKind.LENS
        ) {
            Icon(
                Icons.Rounded.Close, "Cerrar",
                tint = Color.White, modifier = Modifier.align(Alignment.Center).size(22.dp)
            )
        }
    }
}

// ---------------- Pieces ----------------

@Composable
private fun Pane(glassIntensity: Float, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    LiquidGlassSurface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        intensity = (glassIntensity + 0.16f).coerceAtMost(1f),
        darkBackdrop = true
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().animateContentSize(IosMotion.standard()),
            content = content
        )
    }
}

@Composable
private fun PaneTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = Color.White.copy(alpha = 0.72f),
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.padding(start = 16.dp, end = 16.dp, top = 13.dp, bottom = 9.dp)
    )
}

@Composable
private fun RowDivider(start: Dp = 70.dp) {
    HorizontalDivider(
        thickness = 0.5.dp,
        color = Color.White.copy(alpha = 0.14f),
        modifier = Modifier.padding(start = start, end = 16.dp)
    )
}

@Composable
private fun Chip(text: String, icon: ImageVector? = null, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.16f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun AppGrid(
    apps: List<AppInfo>,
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
        modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 14.dp),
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onOpen, onLongClick = { onLongPress(place.rootRect()) })
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.onGloballyPositioned { place.coordinates = it }) {
            AppTile(app, 64.dp, iconCache, iconStyle, tintColor, glassIntensity)
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                app.label, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(app.category.displayName, color = Color.White.copy(alpha = 0.66f), fontSize = 13.sp, maxLines = 1)
        }
    }
    if (shortcuts.isNotEmpty()) Row(
        modifier = Modifier
            .horizontalScroll(rememberScrollState())
            .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        shortcuts.forEach { s -> Chip(s.label) { onShortcut(s) } }
    }
}

@Composable
private fun AppTile(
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
            Text(w.sky, color = Color.White.copy(alpha = 0.75f), fontSize = 14.sp)
            Text("Máx ${w.high}°  Mín ${w.low}°", color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp)
        }
        Text("${w.now}°", color = Color.White, fontSize = 46.sp, fontWeight = FontWeight.Light)
    }
}

@Composable
private fun ArticleRow(a: WebArticle) {
    Row(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.Top) {
        Column(modifier = Modifier.weight(1f)) {
            Text("Wikipedia", color = Color.White.copy(alpha = 0.66f), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            Text(
                a.title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(
                a.summary, color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp, lineHeight = 19.sp,
                maxLines = 4, overflow = TextOverflow.Ellipsis
            )
        }
        a.image?.let {
            Spacer(Modifier.width(12.dp))
            RemoteImage(it, Modifier.size(76.dp).clip(RoundedCornerShape(14.dp)))
        }
    }
}

@Composable
private fun VideoCard(video: WebVideo, onClick: () -> Unit) {
    Column(modifier = Modifier.width(196.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick)) {
        RemoteImage(video.thumbnail, Modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(14.dp)))
        Spacer(Modifier.height(7.dp))
        Text(
            video.title, color = Color.White, fontSize = 13.5.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium,
            minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis
        )
        Text(
            video.channel, color = Color.White.copy(alpha = 0.66f), fontSize = 12.sp,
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
    Box(modifier.background(Color.White.copy(alpha = 0.12f))) {
        picture?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    }
}

/** Resolves package names into the apps the launcher already knows. */
val LocalSpotlightApps = androidx.compose.runtime.staticCompositionLocalOf<Map<String, AppInfo>> { emptyMap() }

@Composable
private fun HitRow(
    hit: SearchHit,
    iconCache: IconCache,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float,
    onRun: (HitAction) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onRun(hit.action) }
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        when (val icon = hit.icon) {
            is HitIcon.App -> {
                val app = LocalSpotlightApps.current[icon.packageName]
                if (app != null) AppTile(app, 40.dp, iconCache, iconStyle, tintColor, glassIntensity)
                else SymbolTile(HitSymbol.MUSIC)
            }
            is HitIcon.Symbol -> SymbolTile(icon.symbol)
            is HitIcon.Person -> PersonTile(icon)
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                hit.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            if (hit.subtitle.isNotEmpty()) Text(
                hit.subtitle, color = Color.White.copy(alpha = 0.66f), fontSize = 13.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        hit.buttons.forEach { button ->
            val (icon, tint, name) = when (button.kind) {
                HitButtonKind.CALL -> Triple(Icons.Rounded.Call, Color(0xFF30D158), "Llamar")
                HitButtonKind.MESSAGE -> Triple(Icons.Rounded.Sms, GlassPalette.AccentCyan, "Mensaje")
                HitButtonKind.WHATSAPP -> Triple(Icons.AutoMirrored.Rounded.Chat, Color(0xFF25D366), "WhatsApp")
            }
            Box(
                modifier = Modifier.size(44.dp).clip(CircleShape).clickable { onRun(button.action) },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier.size(34.dp).background(Color.White.copy(alpha = 0.15f), CircleShape),
                    contentAlignment = Alignment.Center
                ) { Icon(icon, name, tint = tint, modifier = Modifier.size(18.dp)) }
            }
        }
    }
}

@Composable
private fun SymbolTile(symbol: HitSymbol) {
    val (icon, color) = when (symbol) {
        HitSymbol.ALARM -> Icons.Rounded.Alarm to Color(0xFFFF9F0A)
        HitSymbol.TIMER -> Icons.Rounded.Timer to Color(0xFFFF9F0A)
        HitSymbol.TORCH -> Icons.Rounded.FlashlightOn to Color(0xFF5E5CE6)
        HitSymbol.PHONE -> Icons.Rounded.Call to Color(0xFF30B350)
        HitSymbol.EVENT -> Icons.Rounded.Event to Color(0xFFFF453A)
        HitSymbol.SETTING -> Icons.Rounded.Settings to Color(0xFF7C7C84)
        HitSymbol.TRANSLATE -> Icons.Rounded.Translate to Color(0xFF2F7CF6)
        HitSymbol.MUSIC -> Icons.Rounded.MusicNote to Color(0xFFFF375F)
    }
    Box(
        modifier = Modifier.size(40.dp).background(color, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center
    ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp)) }
}

@Composable
private fun PersonTile(person: HitIcon.Person) {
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
        Image(shown, null, contentScale = ContentScale.Crop, modifier = Modifier.size(40.dp).clip(CircleShape))
    } else {
        Box(
            modifier = Modifier.size(40.dp).background(Color(0xFF8494B4), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                person.name.split(' ').filter { it.isNotEmpty() }.take(2).joinToString("") { it.take(1).uppercase() },
                color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun PlaceButton(
    place: SearchPlace, iconCache: IconCache, iconStyle: IconStyle, tintColor: Color, glassIntensity: Float, onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(76.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val app = place.packageName?.let { LocalSpotlightApps.current[it] }
        if (app != null) AppTile(app, 44.dp, iconCache, iconStyle, tintColor, glassIntensity) else Box(
            modifier = Modifier.size(44.dp).background(GlassPalette.AccentBlue, RoundedCornerShape(11.dp)),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Rounded.Public, null, tint = Color.White, modifier = Modifier.size(24.dp)) }
        Spacer(Modifier.height(5.dp))
        Text(
            place.name, color = Color.White.copy(alpha = 0.9f), fontSize = 11.5.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}
