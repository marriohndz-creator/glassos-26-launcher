package com.glassos.launcher.ui.components

import com.glassos.launcher.ui.theme.LocalGlassInk
import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassos.launcher.ui.theme.GlassPalette
import com.glassos.launcher.ui.theme.IosMotion
import com.glassos.launcher.ui.theme.liquidGlass
import com.glassos.launcher.ui.theme.scrolledAway
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.tanh

/**
 * Authentic iOS 26 Liquid Glass Segmented Control (`GlassSegmented` port):
 * - Tapping or dragging lifts the active pill into a luminous refracting crystal lens.
 * - Dragging across options stretches the droplet along travel velocity (`jelly`) with haptic ticks.
 * - Releasing snaps into place with `IosMotion.lensSnap()` and settles with jelly wobble.
 */
@Composable
fun LiquidGlassSegmented(
    options: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 38.dp,
    accentHighlight: Color = Color.White
) {
    if (options.isEmpty()) return
    val ink = LocalGlassInk.current
    val safeIndex = selectedIndex.coerceIn(0, options.lastIndex)
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val density = LocalDensity.current
    val latestOnSelected by rememberUpdatedState(onSelected)
    val latestIndex by rememberUpdatedState(safeIndex)

    val trackShape = RoundedCornerShape(height / 2)
    val pillInset = 3.dp
    val pillShape = RoundedCornerShape((height - pillInset * 2) / 2)

    val lensPos = remember { Animatable(safeIndex.toFloat()) }
    val lensLift = remember { Animatable(0f) } // 0 = resting pill, 1 = lifted clear crystal lens
    val jellyStretch = remember { Animatable(0f) }
    val barSwell = remember { Animatable(1f) }
    var isDragging by remember { mutableStateOf(false) }
    var lastHapticIndex by remember { mutableIntStateOf(safeIndex) }

    LaunchedEffect(safeIndex, isDragging) {
        if (!isDragging) {
            lensPos.animateTo(safeIndex.toFloat(), IosMotion.lensSnap())
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .graphicsLayer {
                scaleX = barSwell.value
                scaleY = barSwell.value
            }
            .clip(trackShape)
            .background(ink.copy(alpha = 0.09f))
            .border(
                width = 0.6.dp,
                brush = Brush.linearGradient(
                    0f to ink.copy(alpha = 0.10f),
                    0.5f to ink.copy(alpha = 0.05f),
                    1f to ink.copy(alpha = 0.08f)
                ),
                shape = trackShape
            )
            .pointerInput(options.size) {
                val insetPx = with(density) { pillInset.toPx() }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val usableW = (size.width - insetPx * 2f).coerceAtLeast(1f)
                    val segW = usableW / options.size

                    isDragging = true
                    scope.launch { barSwell.animateTo(1.022f, IosMotion.liquidPress()) }
                    scope.launch { lensLift.animateTo(1f, IosMotion.lensLift()) }

                    fun posFromX(x: Float): Float {
                        val raw = ((x - insetPx) / segW) - 0.5f
                        return when {
                            raw < 0f -> IosMotion.rubberband(raw, 0.35f, 0.55f)
                            raw > options.lastIndex -> options.lastIndex + IosMotion.rubberband(raw - options.lastIndex, 0.35f, 0.55f)
                            else -> raw
                        }
                    }

                    var lastX = down.position.x
                    val initialTarget = posFromX(down.position.x)
                    var fingerPos = initialTarget
                    val startIdx = initialTarget.roundToInt().coerceIn(0, options.lastIndex)
                    lastHapticIndex = startIdx
                    scope.launch { lensPos.animateTo(initialTarget, IosMotion.liquidFollow()) }

                    var claimed = false
                    var yielded = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        if (!claimed) {
                            // A sideways drag is ours; an up-down one belongs to the list we are in
                            val mx = abs(change.position.x - down.position.x)
                            val my = abs(change.position.y - down.position.y)
                            claimed = mx > my && mx > viewConfiguration.touchSlop * 0.7f
                            if (!claimed) {
                                if (scrolledAway(change)) {
                                    yielded = true
                                    break
                                }
                                continue
                            }
                        }
                        change.consume()

                        val curX = change.position.x
                        val vx = (curX - lastX) / segW
                        lastX = curX

                        val p = posFromX(curX)
                        fingerPos = p
                        val hoveredIdx = p.roundToInt().coerceIn(0, options.lastIndex)
                        if (hoveredIdx != lastHapticIndex) {
                            lastHapticIndex = hoveredIdx
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            latestOnSelected(hoveredIdx)
                        }

                        // Elastic droplet stretch proportional to horizontal drag speed
                        val stretchTarget = (0.14f * tanh(abs(vx) * 2.8f)).coerceIn(0f, 0.14f)
                        scope.launch { lensPos.snapTo(p) }
                        scope.launch { jellyStretch.animateTo(stretchTarget, IosMotion.liquidJelly()) }
                    }

                    // Where the finger is, not where the lens is: on a quick tap the lens has barely started
                    // moving, so reading it re-selected the old option and the tap did nothing
                    val finalIndex = if (yielded) latestIndex else fingerPos.roundToInt().coerceIn(0, options.lastIndex)
                    isDragging = false
                    if (finalIndex != latestIndex) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        latestOnSelected(finalIndex)
                    }
                    scope.launch { lensPos.animateTo(finalIndex.toFloat(), IosMotion.lensSnap()) }
                    scope.launch { lensLift.animateTo(0f, IosMotion.lensSettle()) }
                    scope.launch { jellyStretch.animateTo(0f, IosMotion.liquidJelly()) }
                    scope.launch { barSwell.animateTo(1f, IosMotion.liquidRelease()) }
                }
            }
            .padding(pillInset)
    ) {
        val segWidthDp = maxWidth / options.size
        val segWidthPx = with(density) { segWidthDp.toPx() }
        val lift = lensLift.value.coerceIn(0f, 1.3f)
        val stretch = jellyStretch.value

        // Floating Liquid Glass Selection Lens (real GPU AGSL magnifying droplet while resting & lifted!)
        Box(
            modifier = Modifier
                .width(segWidthDp)
                .fillMaxHeight()
                .offset { IntOffset((lensPos.value * segWidthPx).roundToInt(), 0) }
                .graphicsLayer {
                    val baseScale = 1f + lift * 0.085f
                    scaleX = baseScale * (1f + stretch)
                    scaleY = baseScale * (1f - stretch * 0.42f)
                }
                .then(
                    Modifier.liquidGlass(
                        shape = pillShape,
                        intensity = (0.48f - lift * 0.20f).coerceIn(0.20f, 0.60f),
                        tint = accentHighlight,
                        elevation = (3f + lift * 9f).dp,
                        bezelScale = 1.15f + lift * 0.25f,
                        kind = com.glassos.launcher.ui.theme.LiquidGlassKind.LENS
                    )
                )
        )

        // Segment labels
        Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            options.forEachIndexed { idx, label ->
                val proximity = (1f - abs(lensPos.value - idx)).coerceIn(0f, 1f)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = ink.copy(alpha = 0.62f + proximity * 0.38f),
                        fontSize = 12.5.sp,
                        fontWeight = if (proximity > 0.5f) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }
        }
    }
}

/**
 * Authentic iOS 26 Liquid Glass Toggle Switch (`GlassSwitch` port):
 * - On touch, the white pill knob lifts into a translucent refracting crystal lens over the track.
 * - Supports both tap and horizontal drag with iOS rubberbanding at both ends.
 * - Settles back into a crisp pill with `IosMotion.lensSettle()` jelly wobble.
 */
@Composable
fun LiquidGlassSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = GlassPalette.BatteryGreen
) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val density = LocalDensity.current
    val latestOnChange by rememberUpdatedState(onCheckedChange)
    val latestChecked by rememberUpdatedState(checked)

    val trackW = 58.dp
    val trackH = 31.dp
    val knobW = 31.dp
    val knobH = 25.dp
    val pad = 3.dp
    val travelPx = with(density) { (trackW - knobW - pad * 2).toPx() }

    val progress = remember { Animatable(if (checked) 1f else 0f) }
    val lift = remember { Animatable(0f) }
    var dragging by remember { mutableStateOf(false) }

    LaunchedEffect(checked, dragging) {
        if (!dragging) {
            progress.animateTo(if (checked) 1f else 0f, IosMotion.lensSnap())
        }
    }

    val trackColor by animateColorAsState(
        targetValue = if (progress.value > 0.5f) tint else LocalGlassInk.current.copy(alpha = 0.18f),
        animationSpec = tween(180),
        label = "glassSwitchTrack"
    )

    Box(
        modifier = modifier
            .size(width = trackW, height = trackH)
            .clip(CircleShape)
            .background(trackColor)
            .border(
                width = 0.6.dp,
                color = Color.White.copy(alpha = if (checked) 0.30f else 0.16f),
                shape = CircleShape
            )
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    dragging = true
                    scope.launch { lift.animateTo(1f, IosMotion.lensLift()) }

                    val startX = down.position.x
                    val startProgress = progress.value
                    var moved = false

                    var claimed = false
                    var yielded = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        if (!claimed) {
                            // A sideways drag is ours; an up-down one belongs to the list we are in
                            val mx = abs(change.position.x - down.position.x)
                            val my = abs(change.position.y - down.position.y)
                            claimed = mx > my && mx > viewConfiguration.touchSlop * 0.7f
                            if (!claimed) {
                                if (scrolledAway(change)) {
                                    yielded = true
                                    break
                                }
                                continue
                            }
                        }
                        change.consume()

                        val dx = change.position.x - startX
                        if (abs(dx) > 6f) moved = true
                        val raw = startProgress + (dx / travelPx.coerceAtLeast(1f))
                        val banded = when {
                            raw < 0f -> IosMotion.rubberband(raw, 0.22f, 0.55f)
                            raw > 1f -> 1f + IosMotion.rubberband(raw - 1f, 0.22f, 0.55f)
                            else -> raw
                        }
                        scope.launch { progress.snapTo(banded) }
                    }

                    val next = when {
                        yielded -> latestChecked
                        moved -> progress.value >= 0.5f
                        else -> !latestChecked
                    }
                    dragging = false
                    if (next != latestChecked) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        latestOnChange(next)
                    }
                    scope.launch { progress.animateTo(if (next) 1f else 0f, IosMotion.lensSnap()) }
                    scope.launch { lift.animateTo(0f, IosMotion.lensSettle()) }
                }
            }
            .padding(pad),
        contentAlignment = Alignment.CenterStart
    ) {
        val l = lift.value.coerceIn(0f, 1.3f)
        // Knob: solid white oval at rest -> translucent refracting crystal lens while lifted!
        val knobAlpha = (0.98f - l * 0.62f).coerceIn(0.24f, 1f)
        Box(
            modifier = Modifier
                .offset { IntOffset((progress.value * travelPx).roundToInt(), 0) }
                .size(width = knobW, height = knobH)
                .graphicsLayer {
                    scaleX = 1f + l * 0.24f
                    scaleY = 1f + l * 0.24f
                }
                .shadow(
                    elevation = (3f + l * 8f).dp,
                    shape = CircleShape,
                    ambientColor = Color.Black.copy(alpha = 0.24f),
                    spotColor = Color.Black.copy(alpha = 0.32f)
                )
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        0f to Color.White.copy(alpha = knobAlpha),
                        1f to Color(0xFFEAF2FF).copy(alpha = (knobAlpha - 0.08f).coerceAtLeast(0.18f))
                    )
                )
                .border(
                    width = (0.6f + l * 0.7f).dp,
                    brush = Brush.linearGradient(
                        0f to Color.White.copy(alpha = 0.92f),
                        0.45f to Color(0xFFA8E6FF).copy(alpha = 0.25f + l * 0.35f),
                        1f to Color.White.copy(alpha = 0.65f)
                    ),
                    shape = CircleShape
                )
        )
    }
}

/**
 * Authentic iOS 26 Liquid Glass Slider (`GlassSlider` port):
 * - Thin translucent rail with active luminous tint fill.
 * - Pressing or dragging lifts the oval thumb into a clear refracting lens that stretches with speed.
 */
@Composable
fun LiquidGlassSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    modifier: Modifier = Modifier,
    activeColor: Color = GlassPalette.AccentCyan
) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val density = LocalDensity.current
    val latestOnChange by rememberUpdatedState(onValueChange)

    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)

    val lift = remember { Animatable(0f) }
    val stretch = remember { Animatable(0f) }
    var lastHapticBucket by remember { mutableIntStateOf((fraction * 10f).roundToInt()) }
    var localFraction by remember(fraction) { mutableFloatStateOf(fraction) }

    val thumbW = 34.dp
    val thumbH = 22.dp

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .pointerInput(valueRange) {
                val thumbHalfPx = with(density) { (thumbW / 2).toPx() }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val trackUsable = (size.width - thumbHalfPx * 2f).coerceAtLeast(1f)

                    scope.launch { lift.animateTo(1f, IosMotion.lensLift()) }

                    fun updateFromX(x: Float) {
                        val f = ((x - thumbHalfPx) / trackUsable).coerceIn(0f, 1f)
                        localFraction = f
                        val bucket = (f * 10f).roundToInt()
                        if (bucket != lastHapticBucket) {
                            lastHapticBucket = bucket
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        }
                        latestOnChange(valueRange.start + f * span)
                    }

                    var lastX = down.position.x

                    var claimed = false
                    var yielded = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        if (!claimed) {
                            // A sideways drag is ours; an up-down one belongs to the list we are in
                            val mx = abs(change.position.x - down.position.x)
                            val my = abs(change.position.y - down.position.y)
                            claimed = mx > my && mx > viewConfiguration.touchSlop * 0.7f
                            if (!claimed) {
                                if (scrolledAway(change)) {
                                    yielded = true
                                    break
                                }
                                continue
                            }
                        }
                        change.consume()

                        val dx = change.position.x - lastX
                        lastX = change.position.x
                        updateFromX(change.position.x)

                        val s = (0.16f * tanh(abs(dx) / 14f)).coerceIn(0f, 0.16f)
                        scope.launch { stretch.animateTo(s, IosMotion.liquidJelly()) }
                    }

                    if (!claimed && !yielded) updateFromX(down.position.x)
                    scope.launch { lift.animateTo(0f, IosMotion.lensSettle()) }
                    scope.launch { stretch.animateTo(0f, IosMotion.liquidJelly()) }
                }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        val trackHeight = 6.dp
        val travelPx = with(density) { (maxWidth - thumbW).coerceAtLeast(1.dp).toPx() }
        val l = lift.value.coerceIn(0f, 1.3f)
        val s = stretch.value

        // Rail background
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeight)
                .clip(CircleShape)
                .background(LocalGlassInk.current.copy(alpha = 0.14f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(localFraction.coerceIn(0.02f, 1f))
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(
                        Brush.horizontalGradient(
                            listOf(GlassPalette.AccentBlue, activeColor)
                        )
                    )
            )
        }

        // Magnifying Crystal Lens Thumb
        val thumbAlpha = (0.96f - l * 0.62f).coerceIn(0.22f, 1f)
        Box(
            modifier = Modifier
                .offset { IntOffset((localFraction * travelPx).roundToInt(), 0) }
                .size(width = thumbW, height = thumbH)
                .graphicsLayer {
                    val base = 1f + l * 0.26f
                    scaleX = base * (1f + s)
                    scaleY = base * (1f - s * 0.38f)
                }
                .shadow(
                    elevation = (4f + l * 10f).dp,
                    shape = CircleShape,
                    ambientColor = Color.Black.copy(alpha = 0.24f),
                    spotColor = Color.Black.copy(alpha = 0.36f)
                )
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        0f to Color.White.copy(alpha = thumbAlpha),
                        1f to Color(0xFFE6F3FF).copy(alpha = (thumbAlpha - 0.10f).coerceAtLeast(0.16f))
                    )
                )
                .border(
                    width = (0.75f + l * 0.65f).dp,
                    brush = Brush.linearGradient(
                        0f to Color.White.copy(alpha = 0.96f),
                        0.42f to Color(0xFF9BE2FF).copy(alpha = 0.28f + l * 0.38f),
                        1f to Color.White.copy(alpha = 0.68f)
                    ),
                    shape = CircleShape
                )
        )
    }
}
