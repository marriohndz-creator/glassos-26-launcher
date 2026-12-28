package com.glassos.launcher.ui.home

import android.app.Activity
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.HapticFeedbackConstants
import android.view.PixelCopy
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassos.launcher.data.AppCategory
import com.glassos.launcher.data.AppInfo
import com.glassos.launcher.ui.widgets.needsPicture
import com.glassos.launcher.data.Held
import com.glassos.launcher.data.HomeGrid
import com.glassos.launcher.data.HomeItem
import com.glassos.launcher.data.HomeWidgetItem
import com.glassos.launcher.data.PersistedLayout
import com.glassos.launcher.data.Spot
import com.glassos.launcher.ui.components.DOCK_ICON
import com.glassos.launcher.ui.theme.GlassPalette
import com.glassos.launcher.ui.theme.IosMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

/** The grid in pixels, inside its page. */
class CellSizes(
    private val pageWidth: Float, pageHeight: Float,
    private val grid: HomeGrid, density: Density, iconSize: Dp
) {
    val width = pageWidth / grid.cols
    val height: Float
    val icon: Float
    private val gap: Float

    init {
        with(density) {
            height = minOf(pageHeight / grid.rows, 160.dp.toPx())
            icon = iconSize.toPx()
            gap = 6.dp.toPx()
        }
    }

    fun icon(spot: Spot): Rect =
        Rect(Offset(spot.col * width + (width - icon) / 2f, spot.row * height), androidx.compose.ui.geometry.Size(icon, icon))

    fun widget(widget: HomeWidgetItem): Rect? = widget.spot?.let { s ->
        Rect(
            s.col * width + gap, s.row * height,
            (s.col + grid.widthOf(widget)) * width - gap, (s.row + grid.heightOf(widget)) * height - gap * 2.4f
        )
    }

    fun cellAt(p: Offset) = Spot(
        (p.x / width).toInt().coerceIn(0, grid.cols - 1), (p.y / height).toInt().coerceIn(0, grid.rows - 1)
    )

    /** Top left cell for a widget whose top left corner is at [p]. */
    fun cornerAt(p: Offset) = Spot((p.x / width).roundToInt(), (p.y / height).roundToInt())
}

/**
 * Carries apps, folders and widgets over Home. One finger, one piece in the air; what is underneath makes way
 * after a short pause, so passing over things does not stir them. All places are in the coordinates of the
 * Home layer, and the finger is only read while drawing or once per frame, never in composition.
 */
@Stable
class HomeDrag {
    /** What was picked up and from where. */
    class Carried(
        val cargo: Held,
        val rect: Rect,
        val grab: Offset,
        val cameFrom: Pair<Int, Spot>?,
        /** From outside editing the picture can be taken at once; otherwise the minus button has to go first. */
        val wasEditing: Boolean
    ) {
        val ids = cargo.items.mapTo(HashSet()) { it.id }.apply { cargo.widget?.let { add(it.id) } }
        val keys = cargo.appKeys.orEmpty().toSet()
    }

    var held by mutableStateOf<Carried?>(null)
        private set

    /** Home as it would be if the finger let go now. */
    var shown by mutableStateOf<PersistedLayout?>(null)
        private set
    var mergeInto by mutableStateOf<String?>(null)
        private set
    var isLanding by mutableStateOf(false)
        private set

    /** Apps tapped while editing, to be moved together. */
    var chosen by mutableStateOf<Set<String>>(emptySet())

    /** An Android widget cannot be drawn twice, so a picture of it travels. */
    var picture by mutableStateOf<ImageBitmap?>(null)
        private set
    val isCarryShown: Boolean get() = held?.cargo?.widget?.needsPicture() != true || picture != null

    val finger = mutableStateOf(Offset.Zero)
    val landing = Animatable(0f)
    var landingAt: Rect? = null
        private set

    var layer: LayoutCoordinates? = null
    var dock: LayoutCoordinates? = null
    val grids = HashMap<Int, LayoutCoordinates>()

    // Kept up to date by the screen
    lateinit var pager: PagerState
    lateinit var grid: HomeGrid
    lateinit var density: Density
    var iconSize: Dp = 60.dp
    var home: PersistedLayout = PersistedLayout()
    var appsByKey: Map<String, AppInfo> = emptyMap()

    private var rest = PersistedLayout()
    private var waiting: Any? = null
    private var waitingSince = 0L
    private var waitingAt = Offset.Zero
    private var applied: Any? = null
    private var edgeSide = 0
    private var edgeSince = 0L
    private var hasTurned = false

    fun choose(key: String) {
        chosen = if (key in chosen) chosen - key else chosen + key
    }

    private fun boundsOf(c: LayoutCoordinates?): Rect? {
        val l = layer?.takeIf { it.isAttached } ?: return null
        return c?.takeIf { it.isAttached }?.let { l.localBoundingBoxOf(it, clipBounds = false) }
    }

    private fun cells(area: Rect) = CellSizes(area.width, area.height, grid, density, iconSize)

    private fun dockSlot(area: Rect, count: Int, i: Int): Rect {
        val icon = with(density) { DOCK_ICON.toPx() }
        val gap = (area.width - count * icon) / (count + 1)
        return Rect(Offset(area.left + gap + (icon + gap) * i, area.top), androidx.compose.ui.geometry.Size(icon, icon))
    }

    /** What is under the finger, ready to be carried. */
    fun find(p: Offset, editing: Boolean): Carried? {
        if (pager.isScrollInProgress) return null
        val margin = with(density) { 7.dp.toPx() }
        val dockArea = boundsOf(dock)
        if (dockArea != null && pager.currentPage < home.pages.size && p.y >= dockArea.top - margin && p.y <= dockArea.bottom + margin) {
            val keys = home.dockAppKeys.filter { it in appsByKey }.take(HomeGrid.DOCK_SIZE)
            keys.forEachIndexed { i, key ->
                val r = dockSlot(dockArea, keys.size, i)
                if (r.inflate(margin).contains(p)) {
                    return carry(HomeItem.AppSlot(UUID.randomUUID().toString(), key), r, p, null, editing)
                }
            }
            return null
        }
        val page = pager.currentPage
        val area = boundsOf(grids[page]) ?: return null
        val cells = cells(area)
        for (w in home.widgets) if (w.pageIndex == page) {
            val r = cells.widget(w)?.translate(area.topLeft) ?: continue
            // The corner that changes the size is not for carrying
            val corner = with(density) { 24.dp.toPx() }
            if (editing && abs(p.x - r.right) < corner && abs(p.y - r.bottom) < corner) return null
            if (r.contains(p)) return Carried(Held(widget = w), r, p - r.topLeft, w.spot?.let { page to it }, editing)
        }
        for (item in home.pages.getOrElse(page) { emptyList() }) {
            val r = item.spot?.let(cells::icon)?.translate(area.topLeft) ?: continue
            if (Rect(r.left - margin, r.top - margin, r.right + margin, r.bottom + margin * 3).contains(p)) {
                return carry(item, r, p, page to item.spot!!, editing)
            }
        }
        return null
    }

    private fun carry(lead: HomeItem, rect: Rect, p: Offset, from: Pair<Int, Spot>?, editing: Boolean): Carried {
        val others = if (lead is HomeItem.AppSlot && lead.appKey in chosen) {
            home.pages.flatten().filter { it is HomeItem.AppSlot && it.appKey in chosen && it.appKey != lead.appKey } +
                home.dockAppKeys.filter { it in chosen && it != lead.appKey }
                    .map { HomeItem.AppSlot(UUID.randomUUID().toString(), it) }
        } else emptyList()
        return Carried(Held(listOf(lead) + others), rect, p - rect.topLeft, from, editing)
    }

    fun lift(piece: Carried, at: Offset) {
        finger.value = at
        rest = grid.without(home, piece.cargo)
        shown = home
        mergeInto = null
        waiting = null
        applied = null
        edgeSide = 0
        picture = null
        isLanding = false
        landingAt = null
        held = piece
    }

    /** Takes the picture of a widget off the screen itself, exactly as it looks. */
    suspend fun photograph(view: View) {
        val piece = held ?: return
        if (piece.cargo.widget?.needsPicture() != true) return
        if (piece.wasEditing) repeat(3) { withFrameNanos { } }
        val window = (view.context as? Activity)?.window ?: return
        val l = layer?.takeIf { it.isAttached } ?: return
        val corner = l.localToWindow(piece.rect.topLeft)
        val source = android.graphics.Rect(
            corner.x.toInt(), corner.y.toInt(),
            (corner.x + piece.rect.width).toInt(), (corner.y + piece.rect.height).toInt()
        )
        if (!source.intersect(0, 0, view.rootView.width, view.rootView.height)) return
        runCatching {
            val bitmap = Bitmap.createBitmap(source.width(), source.height(), Bitmap.Config.ARGB_8888)
            PixelCopy.request(window, source, bitmap, { result ->
                if (result == PixelCopy.SUCCESS && held === piece) picture = bitmap.asImageBitmap()
            }, Handler(Looper.getMainLooper()))
        }
    }

    fun startResize() {
        if (held == null) shown = home
    }

    /** True when it has just taken another number of cells. */
    fun resize(widgetId: String, size: Offset): Boolean {
        val page = home.widgets.firstOrNull { it.id == widgetId } ?: return false
        val cells = cells(boundsOf(grids[page.pageIndex]) ?: return false)
        val spot = page.spot ?: return false
        val next = grid.resize(
            home, widgetId, (size.x / cells.width).roundToInt().coerceAtMost(grid.cols - spot.col),
            (size.y / cells.height).roundToInt().coerceAtMost(grid.rows - spot.row)
        )
        if (next == shown) return false
        shown = next
        return true
    }

    fun endResize(commit: ((PersistedLayout) -> Unit)?) {
        val final = shown ?: return
        if (commit != null && final.widgets != home.widgets) {
            commit(final)
            home = final
        }
        shown = null
    }

    /** Runs once per frame while something is in the air. */
    fun follow(now: Long, view: View, scope: CoroutineScope, haptics: Boolean) {
        if (held == null || isLanding) return
        turnPages(now, view, scope, haptics)
        if (!pager.isScrollInProgress) aim(now, force = false, view, haptics)
    }

    private fun turnPages(now: Long, view: View, scope: CoroutineScope, haptics: Boolean) {
        val width = layer?.size?.width?.toFloat() ?: return
        val edge = with(density) { 26.dp.toPx() }
        val x = finger.value.x
        val side = if (x < edge) -1 else if (x > width - edge) 1 else 0
        if (side != edgeSide) {
            edgeSide = side
            edgeSince = now
            hasTurned = false
            return
        }
        if (side == 0 || pager.isScrollInProgress || now - edgeSince < (if (hasTurned) 950 else 480)) return
        val next = pager.currentPage + side
        if (next < 0) return
        val isNew = next >= rest.pages.size
        if (isNew) {
            // A new page, unless this one would be left empty for it
            val page = pager.currentPage
            if (rest.pages.getOrNull(page).isNullOrEmpty() && rest.widgets.none { it.pageIndex == page }) return
            rest = rest.copy(pages = rest.pages + listOf(emptyList()))
            shown = shown?.let { if (it.pages.size < rest.pages.size) it.copy(pages = it.pages + listOf(emptyList())) else it }
        }
        edgeSince = now
        hasTurned = true
        waiting = null
        applied = null
        mergeInto = null
        if (haptics) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        scope.launch {
            if (isNew) repeat(2) { withFrameNanos { } }
            pager.animateScrollToPage(next, animationSpec = IosMotion.fluid())
        }
    }

    private fun aim(now: Long, force: Boolean, view: View, haptics: Boolean) {
        val piece = held ?: return
        val corner = finger.value - piece.grab
        val center = corner + Offset(piece.rect.width / 2f, piece.rect.height / 2f)
        val dockArea = boundsOf(dock)
        val overDock = piece.cargo.appKeys != null && dockArea != null &&
            center.y > dockArea.top - with(density) { 14.dp.toPx() }
        val page = pager.currentPage.coerceAtMost(rest.pages.lastIndex.coerceAtLeast(0))

        val target: Any
        var pushes = true
        var overWidget = false
        val result: () -> PersistedLayout?
        if (overDock) {
            val count = rest.dockAppKeys.size
            // Full: trade with the one underneath. With room: between two of them.
            val slot = if (count + piece.cargo.items.size > HomeGrid.DOCK_SIZE) {
                ((center.x - dockArea!!.left) / (dockArea.width / count.coerceAtLeast(1))).toInt()
            } else {
                ((center.x - dockArea!!.left) / (dockArea.width / (count + 1))).toInt()
            }.coerceIn(0, count)
            target = "dock$slot"
            result = { grid.intoDock(rest, piece.cargo, slot, piece.cameFrom) }
            mergeInto = null
        } else {
            val area = boundsOf(grids[page]) ?: return
            val cells = cells(area)
            val widget = piece.cargo.widget
            if (widget == null && piece.cargo.appKeys != null) {
                val under = shown?.pages?.getOrNull(page)?.firstOrNull { item ->
                    val s = item.spot
                    item.id !in piece.ids && s != null &&
                        (cells.icon(s).translate(area.topLeft).center - center).getDistance() < cells.icon * 0.36f
                }
                if (under?.id != mergeInto) {
                    mergeInto = under?.id
                    if (under != null && haptics) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
                if (under != null) {
                    waiting = null
                    return
                }
            }
            if (widget != null) {
                val under = shown?.widgets?.firstOrNull { w ->
                    w.pageIndex == page && w.id != widget.id && cells.widget(w)?.translate(area.topLeft)?.let {
                        (it.center - center).getDistance() < minOf(it.width, it.height) * 0.22f
                    } == true
                }
                if (under?.id != mergeInto) {
                    mergeInto = under?.id
                    if (under != null && haptics) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
                if (under != null) {
                    waiting = null
                    return
                }
            }
            val spot = if (widget != null) cells.cornerAt(corner - area.topLeft) else cells.cellAt(center - area.topLeft)
            target = page to spot
            pushes = widget != null || shown?.pages?.getOrNull(page)?.any { it.spot == spot && it.id !in piece.ids } == true
            result = { grid.put(rest, piece.cargo, page, spot) }
            // Another widget waits longer before moving away: it may be where this one is going to be piled
            overWidget = widget != null && shown?.widgets?.any { w ->
                w.pageIndex == page && w.id != widget.id && cells.widget(w)?.translate(area.topLeft)
                    ?.overlaps(Rect(corner, piece.rect.size)) == true
            } == true
        }
        if (target == applied) {
            waiting = null
            return
        }
        // Things only make way for a finger that has stopped; otherwise the app you are heading for, to make a
        // folder, would run away from a slow hand
        val still = with(density) { 7.dp.toPx() }
        if (target != waiting || (pushes && (finger.value - waitingAt).getDistance() > still)) {
            waiting = target
            waitingSince = now
            waitingAt = finger.value
        }
        if (!force && now - waitingSince < (if (overWidget) 650 else if (pushes) 240 else 130)) return
        applied = target
        waiting = null
        val next = result() ?: return
        if (next != shown) {
            shown = next
            if (haptics && !force) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    /** Lets go: settles where it is aimed and hands the new Home to [commit]. */
    fun drop(scope: CoroutineScope, view: View, haptics: Boolean, commit: (PersistedLayout) -> Unit) {
        val piece = held ?: return
        if (isLanding) return
        if (!pager.isScrollInProgress) aim(0L, force = true, view, haptics)
        val into = mergeInto
        val final = (if (into != null) shown?.let { now ->
            val target = now.pages.flatten().firstOrNull { it.id == into }
            val name = (target as? HomeItem.AppSlot)?.let { appsByKey[it.appKey]?.category }
                ?.takeIf { it != AppCategory.OTHER }?.displayName ?: "Carpeta"
            val others = grid.without(now, piece.cargo)
            if (piece.cargo.widget != null) grid.pile(others, piece.cargo, into)
            else grid.merge(others, piece.cargo, into, UUID.randomUUID().toString(), name)
        } else shown) ?: home
        landingAt = placeIn(final, piece, into)
        isLanding = true
        chosen = emptySet()
        // Dropping on a target keeps the old picture underneath until the folder is there
        if (into == null) shown = final
        if (final.pages != home.pages || final.widgets != home.widgets || final.dockAppKeys != home.dockAppKeys) commit(final)
        if (haptics) view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        scope.launch {
            landing.snapTo(0f)
            landing.animateTo(1f, IosMotion.quick())
            putAway(piece)
        }
    }

    /** The gesture was taken away (Home pressed, screen off): everything stays as it was. */
    fun cancel() {
        val piece = held ?: return
        if (isLanding) return
        if (pager.currentPage >= home.pages.size) pager.requestScrollToPage(home.pages.lastIndex.coerceAtLeast(0))
        putAway(piece)
    }

    private fun putAway(piece: Carried) {
        if (held !== piece) return
        held = null
        shown = null
        mergeInto = null
        picture = null
        isLanding = false
    }

    private fun placeIn(layout: PersistedLayout, piece: Carried, into: String?): Rect? {
        val page = pager.currentPage
        val area = boundsOf(grids[page])
        val cells = area?.let(::cells)
        if (into != null) {
            shown?.widgets?.firstOrNull { it.id == into }?.let { return cells?.widget(it)?.translate(area.topLeft) }
            val spot = shown?.pages?.getOrNull(page)?.firstOrNull { it.id == into }?.spot ?: return null
            return cells?.icon(spot)?.translate(area.topLeft)
        }
        val lead = piece.cargo.items.firstOrNull()
        if (lead is HomeItem.AppSlot) {
            val i = layout.dockAppKeys.indexOf(lead.appKey)
            if (i >= 0) return boundsOf(dock)?.let { dockSlot(it, layout.dockAppKeys.size, i) }
        }
        if (cells == null) return null
        piece.cargo.widget?.let { w ->
            return layout.widgets.firstOrNull { it.id == w.id && it.pageIndex == page }
                ?.let(cells::widget)?.translate(area.topLeft)
        }
        return layout.pages.getOrNull(page)?.firstOrNull { it.id == lead?.id }?.spot?.let(cells::icon)?.translate(area.topLeft)
    }
}

private enum class Hold { LEFT, LIFT }

/** Waits until the finger has moved more than [limit] or is gone. */
private suspend fun AwaitPointerEventScope.awaitHold(
    down: PointerInputChange, limit: Float, sidewaysLeaves: Boolean, onMove: (Offset) -> Unit
): Hold {
    while (true) {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        val change = event.changes.firstOrNull { it.id == down.id }
        if (change == null || !change.pressed || event.changes.count { it.pressed } > 1) return Hold.LEFT
        onMove(change.position)
        val moved = change.position - down.position
        if (moved.getDistance() > limit) {
            return if (sidewaysLeaves && abs(moved.x) >= abs(moved.y)) Hold.LEFT else Hold.LIFT
        }
    }
}

/**
 * Picks pieces up. While editing, a short hold or a vertical pull is enough and a quick sideways swipe still
 * changes page. Outside editing the long press opens the menu as always, and moving on from it lifts the app.
 */
fun Modifier.carriesHomePieces(
    drag: HomeDrag, enabled: Boolean, editing: Boolean, haptics: Boolean,
    onLift: () -> Unit, onDrop: () -> Unit
): Modifier = composed {
    val isEnabled by rememberUpdatedState(enabled)
    val isEditing by rememberUpdatedState(editing)
    val lifted by rememberUpdatedState(onLift)
    val dropped by rememberUpdatedState(onDrop)
    val view = LocalView.current
    pointerInput(drag) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (!isEnabled || drag.held != null) return@awaitEachGesture
            val wasEditing = isEditing
            val piece = drag.find(down.position, wasEditing) ?: return@awaitEachGesture
            val slop = viewConfiguration.touchSlop
            var at = down.position

            val hold = withTimeoutOrNull(if (wasEditing) 180L else viewConfiguration.longPressTimeoutMillis) {
                val moved = awaitHold(down, slop, sidewaysLeaves = true) { at = it }
                if (wasEditing) moved else Hold.LEFT
            }
            if (hold == Hold.LEFT) return@awaitEachGesture
            // The menu of an app or folder is opening now; it stays unless the finger moves on
            if (!wasEditing && piece.cargo.widget == null &&
                awaitHold(down, slop * 1.6f, sidewaysLeaves = false) { at = it } == Hold.LEFT
            ) return@awaitEachGesture

            if (haptics) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            drag.lift(piece, at)
            lifted()
            var letGo = false
            try {
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                    change.consume()
                    if (!change.pressed) {
                        letGo = true
                        break
                    }
                    drag.finger.value = change.position
                }
            } finally {
                if (letGo) dropped() else drag.cancel()
            }
        }
    }
}

/** The piece in the air, above the pages and the Dock. */
@Composable
fun CarriedPiece(drag: HomeDrag, haptics: Boolean, scope: CoroutineScope, content: @Composable (Held) -> Unit) {
    val piece = drag.held ?: return
    val view = LocalView.current
    val density = LocalDensity.current
    LaunchedEffect(piece) { drag.photograph(view) }
    LaunchedEffect(piece) {
        while (true) withFrameNanos { drag.follow(it / 1_000_000, view, scope, haptics) }
    }
    val isWidget = piece.cargo.widget != null
    val isPicture = androidx.compose.runtime.remember(piece) { piece.cargo.widget?.needsPicture() == true }
    val rise = androidx.compose.runtime.remember(piece) { Animatable(0f) }
    LaunchedEffect(piece) { rise.animateTo(1f, IosMotion.quick()) }
    // Shrinks over the app or folder that would take it in
    val tuck = animateFloatAsState(if (drag.mergeInto != null) 1f else 0f, IosMotion.quick(), label = "tuck")
    Box(
        modifier = Modifier
            .offset {
                val from = drag.finger.value - piece.grab
                val to = if (drag.isLanding) drag.landingAt?.topLeft ?: from else from
                val t = if (drag.isLanding) drag.landing.value else 0f
                IntOffset((from.x + (to.x - from.x) * t).roundToInt(), (from.y + (to.y - from.y) * t).roundToInt())
            }
            .size(with(density) { piece.rect.width.toDp() }, with(density) { piece.rect.height.toDp() })
            .graphicsLayer {
                val t = if (drag.isLanding) drag.landing.value else 0f
                val lifted = (1f + (if (isWidget) 0.04f else 0.14f) * rise.value) * (1f - 0.42f * tuck.value)
                val end = if (drag.mergeInto != null) 0.3f else 1f
                scaleX = lifted + (end - lifted) * t
                scaleY = scaleX
                alpha = if (drag.mergeInto != null) 1f - t else if (isWidget && !drag.isLanding) 0.94f else 1f
            }
    ) {
        // The rest of the group peeks out behind the first one
        val more = piece.cargo.items.drop(1)
        more.take(2).reversed().forEachIndexed { i, item ->
            val depth = minOf(more.size, 2) - i
            Box(Modifier.fillMaxSize().graphicsLayer {
                rotationZ = if (depth == 1) 9f else -10f
                translationX = (if (depth == 1) 5.dp else (-5).dp).toPx()
                alpha = 0.92f
            }) { content(Held(listOf(item))) }
        }
        if (isPicture) drag.picture?.let {
            Image(it, null, Modifier.fillMaxSize().clip(RoundedCornerShape(26.dp)), contentScale = ContentScale.FillBounds)
        } else content(Held(piece.cargo.items.take(1), piece.cargo.widget))
        if (more.isNotEmpty()) Box(
            modifier = Modifier.align(Alignment.TopEnd).offset(x = 9.dp, y = (-9).dp).size(26.dp)
                .background(GlassPalette.AccentBlue, CircleShape).border(1.5.dp, Color.White, CircleShape),
            contentAlignment = Alignment.Center
        ) { Text("${more.size + 1}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
    }
}
