package com.glassos.launcher.ui.library

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassos.launcher.data.AppInfo
import com.glassos.launcher.ui.spotlight.AppTile
import com.glassos.launcher.ui.spotlight.floatingStyle
import com.glassos.launcher.ui.theme.DarkGlassInk
import com.glassos.launcher.ui.theme.IosMotion
import com.glassos.launcher.ui.theme.LiquidGlassSurface
import com.glassos.launcher.ui.theme.liquidPress
import kotlin.math.roundToInt

private const val NEW_GROUP = "#create"

/** Places on screen, kept only while each piece is there. Read by the finger, not by composition. */
private class Spots {
    val icons = HashMap<String, Pair<AppInfo, Rect>>()
    val groups = mutableStateMapOf<String, Rect>()
}

/** The squares while they are being arranged: up to nine icons each, to hold down and drop in another one. */
@Composable
internal fun OrganiseLibrary(
    groups: List<LibraryGroup>, look: IconLook, ink: Color,
    onMove: (AppInfo, String) -> Unit, onPick: (AppInfo) -> Unit,
    onEdit: (String) -> Unit, onCreate: (AppInfo?) -> Unit,
    tools: @Composable () -> Unit
) {
    val view = LocalView.current
    val grid = rememberLazyGridState()
    val spots = remember { Spots() }
    var origin by remember { mutableStateOf(Offset.Zero) }
    var height by remember { mutableStateOf(0f) }
    var held by remember { mutableStateOf<AppInfo?>(null) }
    // In root coordinates, read only while drawing or from the gesture
    val finger = remember { mutableStateOf(Offset.Zero) }
    val over by remember {
        derivedStateOf { if (held == null) null else spots.groups.entries.firstOrNull { finger.value in it.value }?.key }
    }
    val move by rememberUpdatedState(onMove)
    val create by rememberUpdatedState(onCreate)
    val latest by rememberUpdatedState(groups)

    // Near the top or bottom the squares scroll by themselves
    LaunchedEffect(held != null) {
        if (held == null) return@LaunchedEffect
        val edge = 90f * view.resources.displayMetrics.density
        var before = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val y = finger.value.y - origin.y
            val push = when {
                y < edge -> -(edge - y) / edge
                y > height - edge -> (y - height + edge) / edge
                else -> 0f
            }.coerceIn(-1f, 1f)
            if (push != 0f) grid.scrollBy(push * edge * 7f * ((now - before) / 1e9f).coerceAtMost(0.05f))
            before = now
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned {
                origin = it.positionInRoot()
                height = it.size.height.toFloat()
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val start = down.position + origin
                    val (app, _) = spots.icons.values.firstOrNull { start in it.second } ?: return@awaitEachGesture
                    // Held still long enough; anything else is a tap or a scroll and stays with the icon or the grid
                    val gaveUp = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        while (true) {
                            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed ||
                                (change.position - down.position).getDistance() > viewConfiguration.touchSlop
                            ) break
                        }
                        true
                    }
                    if (gaveUp == true) return@awaitEachGesture
                    finger.value = start
                    held = app
                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    var dropped = false
                    try {
                        while (true) {
                            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            if (!change.pressed) {
                                dropped = true
                                break
                            }
                            finger.value = change.position + origin
                        }
                    } finally {
                        val target = over
                        held = null
                        if (dropped && target != null) {
                            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                            if (target == NEW_GROUP) create(app)
                            else if (latest.firstOrNull { it.id == target }?.apps?.none { it.key == app.key } == true) move(app, target)
                        }
                    }
                }
            }
    ) {
        LazyVerticalGrid(
            state = grid,
            columns = GridCells.Fixed(2),
            userScrollEnabled = held == null,
            contentPadding = PaddingValues(
                bottom = 28.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            ),
            horizontalArrangement = Arrangement.spacedBy(15.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize().meltsAtTop { grid.canScrollBackward }
        ) {
            item(key = "how", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    "Mantén presionada una app y arrástrala a otro cuadro, o tócala para elegir su categoría.",
                    color = ink, fontSize = 13.5.sp, lineHeight = 18.sp, style = floatingStyle(ink),
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }
            items(groups, key = { it.id }) { group ->
                OrganisePod(group, look, ink, spots, over == group.id, held?.key, onPick) { onEdit(group.id) }
            }
            item(key = NEW_GROUP) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    LiquidGlassSurface(
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f).dropSpot(NEW_GROUP, spots, over == NEW_GROUP)
                            .clickable(remember { MutableInteractionSource() }, indication = null) { onCreate(null) },
                        shape = RoundedCornerShape(30.dp), intensity = look.glass, elevation = 3.dp
                    ) {
                        Column(
                            Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Rounded.Add, null, tint = ink, modifier = Modifier.size(34.dp))
                            Text("Nueva categoría", color = ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, style = floatingStyle(ink))
                        }
                    }
                    PodTitle(" ", ink)
                }
            }
            item(key = "tools", span = { GridItemSpan(maxLineSpan) }) { tools() }
        }

        held?.let { app ->
            Box(
                modifier = Modifier
                    .offset {
                        val p = finger.value - origin
                        val half = 36.dp.toPx()
                        IntOffset((p.x - half).roundToInt(), (p.y - half - 14.dp.toPx()).roundToInt())
                    }
                    .graphicsLayer {
                        rotationZ = -5f
                        shadowElevation = 16.dp.toPx()
                        shape = RoundedCornerShape(17.dp)
                    }
            ) { AppTile(app, 72.dp, look.cache, look.style, look.tint, look.glass) }
        }
    }
}

@Composable
private fun Modifier.dropSpot(id: String, spots: Spots, over: Boolean): Modifier {
    DisposableEffect(id) { onDispose { spots.groups.remove(id) } }
    val swell = animateFloatAsState(if (over) 1f else 0f, IosMotion.quick(), label = "dropSpot")
    return graphicsLayer {
        scaleX = 1f + 0.05f * swell.value
        scaleY = scaleX
    }
        .onGloballyPositioned { c: LayoutCoordinates -> c.boundsInRoot().let { if (spots.groups[id] != it) spots.groups[id] = it } }
        .then(if (over) Modifier.border(2.5.dp, Color.White.copy(alpha = 0.95f), RoundedCornerShape(30.dp)) else Modifier)
}

@Composable
private fun OrganisePod(
    group: LibraryGroup, look: IconLook, ink: Color, spots: Spots, over: Boolean, heldKey: String?,
    onPick: (AppInfo) -> Unit, onEdit: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            LiquidGlassSurface(
                modifier = Modifier.fillMaxWidth().aspectRatio(1f).dropSpot(group.id, spots, over),
                shape = RoundedCornerShape(30.dp), intensity = look.glass, elevation = 6.dp
            ) {
                val more = group.apps.size - 9
                Column(Modifier.fillMaxSize().padding(11.dp)) {
                    for (row in 0..2) Row(Modifier.weight(1f).fillMaxWidth()) {
                        for (column in 0..2) Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                            val slot = row * 3 + column
                            val app = group.apps.getOrNull(slot)
                            if (slot == 8 && more > 0) Text(
                                "+${more + 1}", color = ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, style = floatingStyle(ink)
                            ) else if (app != null) key(app.key) {
                                DisposableEffect(app.key) { onDispose { spots.icons.remove(app.key) } }
                                Box(
                                    Modifier
                                        .onGloballyPositioned { spots.icons[app.key] = app to it.boundsInRoot() }
                                        .graphicsLayer { alpha = if (heldKey == app.key) 0.25f else 1f }
                                        .liquidPress { onPick(app) }
                                ) { AppTile(app, 43.dp, look.cache, look.style, look.tint, look.glass) }
                            }
                        }
                    }
                }
                if (group.apps.isEmpty()) Text(
                    "Vacía", color = ink, fontSize = 14.sp, style = floatingStyle(ink), modifier = Modifier.align(Alignment.Center)
                )
            }
            Box(
                modifier = Modifier.align(Alignment.TopEnd).offset(x = 11.dp, y = (-11).dp).size(40.dp).liquidPress(onClick = onEdit),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier.size(28.dp).graphicsLayer {
                        shadowElevation = 4.dp.toPx()
                        shape = CircleShape
                    }.background(Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Rounded.Edit, "Editar ${group.title}", tint = DarkGlassInk, modifier = Modifier.size(16.dp)) }
            }
        }
        PodTitle(group.title, ink)
    }
}

/** What scrolls away under the search bar fades instead of being cut. */
internal fun Modifier.meltsAtTop(scrolled: () -> Boolean): Modifier = this
    .graphicsLayer {
        compositingStrategy = if (scrolled()) CompositingStrategy.Offscreen else CompositingStrategy.Auto
    }
    .drawWithContent {
        drawContent()
        val fade = 26.dp.toPx()
        if (scrolled()) drawRect(
            Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black, endY = fade),
            size = Size(size.width, fade), blendMode = BlendMode.DstIn
        )
    }

@Composable
internal fun PodTitle(text: String, ink: Color, modifier: Modifier = Modifier) {
    Text(
        text = text, color = ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
        overflow = TextOverflow.Ellipsis, style = floatingStyle(ink),
        modifier = modifier.padding(horizontal = 8.dp, vertical = 6.dp)
    )
}
