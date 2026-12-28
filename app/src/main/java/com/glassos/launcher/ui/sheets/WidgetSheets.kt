package com.glassos.launcher.ui.sheets

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetProviderInfo
import android.graphics.drawable.Drawable
import android.os.Build
import android.widget.RemoteViews
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.glassos.launcher.ui.spotlight.KeyboardMakesRoom
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import com.glassos.launcher.data.BuiltInWidgetType
import com.glassos.launcher.data.HomeWidgetItem
import com.glassos.launcher.data.WeatherPlace
import com.glassos.launcher.data.WidgetSize
import com.glassos.launcher.system.AndroidWidgetHostManager
import com.glassos.launcher.system.LocalAppWidgetHostManager
import com.glassos.launcher.system.WeatherCacheStore
import com.glassos.launcher.ui.components.LiquidGlassSlider
import com.glassos.launcher.ui.theme.DarkGlassInk
import com.glassos.launcher.ui.theme.GlassPalette
import com.glassos.launcher.ui.theme.IosMotion
import com.glassos.launcher.ui.theme.LiquidGlassSurface
import com.glassos.launcher.ui.theme.liquidPress
import com.glassos.launcher.ui.widgets.WALLPAPER_TINT
import com.glassos.launcher.ui.widgets.ownClear
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The light glass sheet that comes up from below. */
@Composable
internal fun BottomSheet(visible: Boolean, maxHeight: Dp, dim: Float, onDismiss: () -> Unit, content: @Composable BoxScope.() -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(IosMotion.snappy()) + slideInVertically(initialOffsetY = { it / 2 }, animationSpec = IosMotion.fluid()),
        exit = fadeOut(tween(150)) + slideOutVertically(targetOffsetY = { it / 2 }, animationSpec = tween(150))
    ) {
        Box(
            modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim))
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.BottomCenter
        ) {
            LiquidGlassSurface(
                modifier = Modifier.fillMaxWidth().imePadding().navigationBarsPadding().heightIn(max = maxHeight)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .clickable(remember { MutableInteractionSource() }, indication = null) {},
                shape = RoundedCornerShape(34.dp), intensity = 0.85f, lightBackdrop = true, elevation = 24.dp, content = content
            )
        }
    }
}

@Composable
internal fun SheetTitle(text: String, onDismiss: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = DarkGlassInk, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Box(
            modifier = Modifier.size(30.dp).background(DarkGlassInk.copy(alpha = 0.16f), CircleShape).clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Rounded.Close, "Cerrar", tint = DarkGlassInk, modifier = Modifier.size(16.dp)) }
    }
}

@Composable
private fun Label(text: String) = Text(text, color = DarkGlassInk.copy(alpha = 0.66f), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)

@Composable
internal fun Chip(text: String, chosen: Boolean = false, ink: Color = DarkGlassInk, onClick: () -> Unit) {
    val shape = RoundedCornerShape(15.dp)
    Box(
        modifier = Modifier.liquidPress(shape = shape, onClick = onClick).clip(shape)
            .background(if (chosen) GlassPalette.AccentBlue.copy(alpha = 0.16f) else DarkGlassInk.copy(alpha = 0.09f))
            .border(if (chosen) 1.2.dp else 0.7.dp, if (chosen) GlassPalette.AccentBlue else DarkGlassInk.copy(alpha = 0.16f), shape)
            .padding(horizontal = 15.dp, vertical = 10.dp)
    ) { Text(text, color = ink, fontSize = 13.5.sp, fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1) }
}

internal val WidgetTints = listOf(0xFF0A6CFF, 0xFF1FA2C8, 0xFF1E9E5A, 0xFFE08A00, 0xFFE0413A, 0xFFD9468C, 0xFF7A4FE0, 0xFF20242E)
private val Sizes = listOf(2 to 1, 2 to 2, 4 to 1, 4 to 2, 4 to 4)

/** What can be changed in one widget. The widget itself is the preview: it changes behind the sheet. */
@Composable
fun WidgetOptionsOverlay(
    widget: HomeWidgetItem?,
    cols: Int,
    rows: Int,
    gridCols: Int,
    isInPile: Boolean,
    onDismiss: () -> Unit,
    onChange: (tag: String?, (HomeWidgetItem) -> HomeWidgetItem) -> Unit,
    onResize: (Int, Int) -> Unit,
    onTakeOut: () -> Unit,
    onRemove: () -> Unit
) {
    // Still filled while it goes down
    val last = remember { arrayOfNulls<HomeWidgetItem>(1) }
    if (widget != null) last[0] = widget
    val shown = last[0] ?: return
    val isOwn = shown.type != BuiltInWidgetType.ANDROID_WIDGET
    KeyboardMakesRoom(widget?.type == BuiltInWidgetType.SMART_STACK)
    // Low enough to see the widget change behind it
    val half = (LocalConfiguration.current.screenHeightDp * 0.55f).dp
    BottomSheet(visible = widget != null, maxHeight = minOf(470.dp, half), dim = 0f, onDismiss = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            SheetTitle(shown.type.displayName, onDismiss)
            Label("Tamaño")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Sizes.map { (w, h) -> (if (w == 4) gridCols else w) to h }.forEach { (w, h) ->
                    Chip("$w×$h", chosen = w == cols && h == rows) { onResize(w, h) }
                }
            }
            if (isOwn) {
                Label("Color")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Chip("Original", chosen = shown.tint == null) { onChange(null) { it.copy(tint = null, clear = null) } }
                    Chip("De tu fondo", chosen = shown.tint == WALLPAPER_TINT) { onChange(null) { it.copy(tint = WALLPAPER_TINT) } }
                    WidgetTints.forEach { c ->
                        Box(
                            Modifier.size(34.dp).background(Color(c), CircleShape)
                                .border(if (shown.tint == c) 3.dp else 1.dp, if (shown.tint == c) DarkGlassInk else Color.White.copy(alpha = 0.8f), CircleShape)
                                .clickable { onChange(null) { it.copy(tint = c) } }
                        )
                    }
                }
                Label("Transparencia")
                LiquidGlassSlider(
                    value = shown.clear ?: ownClear(shown.type, shown.tint != null),
                    onValueChange = { v -> onChange("clear") { it.copy(clear = v) } },
                    activeColor = GlassPalette.AccentBlue
                )
            }
            if (shown.type == BuiltInWidgetType.SMART_STACK) CityPicker(shown.place) { place -> onChange(null) { it.copy(place = place) } }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isInPile) Chip("Sacar de la pila", onClick = onTakeOut)
                Chip("Quitar", ink = Color(0xFFC81E2B), onClick = onRemove)
            }
            if (!isInPile) Text(
                "Para hacer una pila, arrastra un widget justo encima de otro.",
                color = DarkGlassInk.copy(alpha = 0.62f), fontSize = 12.5.sp, lineHeight = 16.sp
            )
        }
    }
}

@Composable
private fun CityPicker(chosen: WeatherPlace?, onPick: (WeatherPlace?) -> Unit) {
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<WeatherPlace>?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    fun look() {
        if (text.isBlank()) return
        note = "Buscando…"
        scope.launch {
            val places = runCatching { WeatherCacheStore.findPlaces(text) }.getOrNull()
            found = places
            note = when {
                places == null -> "No se pudo buscar. Revisa tu conexión."
                places.isEmpty() -> "No encontré esa ciudad."
                else -> null
            }
        }
    }
    Label("Ciudad")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip("Donde estoy", chosen = chosen == null) { onPick(null) }
        if (chosen != null) Chip(chosen.name.substringBefore(','), chosen = true) {}
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f).clip(RoundedCornerShape(15.dp)).background(DarkGlassInk.copy(alpha = 0.09f)).padding(horizontal = 14.dp, vertical = 11.dp)) {
            if (text.isEmpty()) Text("Otra ciudad", color = DarkGlassInk.copy(alpha = 0.5f), fontSize = 14.5.sp)
            BasicTextField(
                value = text, onValueChange = { text = it.take(60) }, singleLine = true, cursorBrush = SolidColor(GlassPalette.AccentBlue),
                textStyle = TextStyle(color = DarkGlassInk, fontSize = 14.5.sp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { look() }),
                modifier = Modifier.fillMaxWidth()
            )
        }
        Chip("Buscar", onClick = ::look)
    }
    note?.let { Text(it, color = DarkGlassInk.copy(alpha = 0.7f), fontSize = 13.sp) }
    found?.forEach { place ->
        Text(
            place.name, color = DarkGlassInk, fontSize = 14.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                onPick(place)
                found = null
                text = ""
            }.padding(horizontal = 6.dp, vertical = 9.dp)
        )
    }
}

/** Every widget as it looks: ours live, and those of each app. Touching one adds it. */
@Composable
fun WidgetGalleryOverlay(
    visible: Boolean,
    gridCols: Int,
    onDismiss: () -> Unit,
    onAdd: (BuiltInWidgetType, Int, Int) -> Unit,
    onAddAndroid: (AppWidgetProviderInfo) -> Unit,
    preview: @Composable (HomeWidgetItem) -> Unit
) {
    val host = LocalAppWidgetHostManager.current
    val fromApps by produceState<List<AndroidWidgetHostManager.AppWidgets>?>(null, visible, host) {
        if (visible && host != null) value = withContext(Dispatchers.IO) { host.widgetsByApp() }
    }
    BottomSheet(visible, maxHeight = 640.dp, dim = 0.18f, onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(top = 18.dp)) {
            Box(Modifier.padding(horizontal = 20.dp)) { SheetTitle("Widgets", onDismiss) }
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 12.dp, bottom = 22.dp)
            ) {
                items(BuiltInWidgetType.entries.filter { it != BuiltInWidgetType.ANDROID_WIDGET }, key = { it.name }) { type ->
                    Section(type.displayName, null) {
                        items(listOf(2 to 2, 4 to 2, 4 to 1, 4 to 4)) { (w, h) ->
                            val cols = if (w == 4) gridCols else w
                            Tile("$cols×$h", onClick = { onAdd(type, cols, h) }) {
                                Shrunk((w * 86).dp, (h * 88 - 12).dp) {
                                    preview(HomeWidgetItem("preview-${type.name}-$w-$h", type, WidgetSize.SMALL_2X2, cols = w, rows = h).let {
                                        // Clear glass over this light sheet would be white on white
                                        if (ownClear(type, false) == 1f) it.copy(tint = 0xFF3D74B4, clear = 0.08f) else it
                                    })
                                }
                            }
                        }
                    }
                }
                val apps = fromApps
                if (apps == null) item { Text("Cargando los de tus apps…", color = DarkGlassInk.copy(alpha = 0.66f), fontSize = 14.sp, modifier = Modifier.padding(horizontal = 20.dp)) }
                else items(apps, key = { it.packageName }) { app ->
                    Section(app.label, app.packageName) {
                        items(app.widgets, key = { it.info.provider.flattenToString() + it.info.profile.hashCode() }) { w ->
                            Tile("${w.label} · ${w.cols}×${w.rows}", onClick = { onAddAndroid(w.info) }) { ProviderPreview(w) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, packageName: String?, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            if (packageName != null) {
                val icon by rememberPicture(packageName, 96) { context.packageManager.getApplicationIcon(packageName) }
                icon?.let { Image(it, null, Modifier.size(24.dp).clip(RoundedCornerShape(6.dp))) }
                Spacer(Modifier.width(8.dp))
            }
            Text(title, color = DarkGlassInk, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp), content = content
        )
    }
}

@Composable
private fun Tile(name: String, onClick: () -> Unit, picture: @Composable () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Box {
            picture()
            // On top, so a preview is never used, only chosen
            Box(Modifier.matchParentSize().clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick))
        }
        Text(name, color = DarkGlassInk.copy(alpha = 0.72f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.heightIn(min = 16.dp))
    }
}

private const val PREVIEW_SCALE = 0.56f

/** Laid out at its real size and drawn smaller. */
@Composable
private fun Shrunk(width: Dp, height: Dp, content: @Composable () -> Unit) {
    Box(Modifier.size(width * PREVIEW_SCALE, height * PREVIEW_SCALE), contentAlignment = Alignment.Center) {
        Box(Modifier.requiredSize(width, height).graphicsLayer {
            scaleX = PREVIEW_SCALE
            scaleY = PREVIEW_SCALE
        }) { content() }
    }
}

@Composable
private fun ProviderPreview(widget: AndroidWidgetHostManager.Provider) {
    val context = LocalContext.current
    val info = widget.info
    val width = (widget.cols * 86).dp
    val height = (widget.rows * 88 - 12).dp
    // Since Android 12 many apps describe the preview as a layout instead of a picture
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && info.previewLayout != 0) {
        Shrunk(width, height) {
            AndroidView(
                factory = { c ->
                    AppWidgetHostView(c).apply {
                        runCatching {
                            setAppWidget(-1, info)
                            updateAppWidget(RemoteViews(info.provider.packageName, info.previewLayout))
                        }
                    }
                },
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(26.dp))
            )
        }
        return
    }
    val picture by rememberPicture(info.provider.flattenToString(), 420) {
        info.loadPreviewImage(context, 0) ?: info.loadIcon(context, 0)
    }
    Box(Modifier.size(width * PREVIEW_SCALE, height * PREVIEW_SCALE), contentAlignment = Alignment.Center) {
        picture?.let { Image(it, null, Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Fit) }
    }
}

@Composable
private fun rememberPicture(key: String, maxPx: Int, load: () -> Drawable?) = produceState<ImageBitmap?>(null, key) {
    value = withContext(Dispatchers.IO) {
        runCatching {
            load()?.let { d ->
                val w = d.intrinsicWidth.coerceAtLeast(1)
                val h = d.intrinsicHeight.coerceAtLeast(1)
                val k = minOf(1f, maxPx / maxOf(w, h).toFloat())
                d.toBitmap((w * k).toInt().coerceAtLeast(1), (h * k).toInt().coerceAtLeast(1)).asImageBitmap()
            }
        }.getOrNull()
    }
}
