package com.glassos.launcher.ui.components

import android.graphics.Rect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.glassos.launcher.ui.theme.DefaultSquircleShape
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * True Frame-0 iOS 26 origin-to-center pop-up & return-to-icon morph container
 * used for Folders, Haptic Touch Menus, and App Library Category Pods.
 *
 * Uses [BoxWithConstraints] so container width/height are 100% known on Frame 0
 * (zero IntSize.Zero skipped frames or jump glitches).
 */
@Composable
fun <T> IosOriginPopContainer(
    target: T?,
    sourceBounds: Rect?,
    scrimMaxAlpha: Float = 0.40f,
    onProgressChanged: (Float) -> Unit = {},
    onDismiss: () -> Unit,
    content: @Composable BoxScope.(T, Float) -> Unit
) {
    var renderedTarget by remember { mutableStateOf(target) }
    var activeBounds by remember { mutableStateOf(sourceBounds) }
    val progress = remember { Animatable(0f) }

    // Capture incoming target/bounds synchronously during composition so Frame 0 already renders at the icon!
    if (target != null && renderedTarget != target) {
        renderedTarget = target
        activeBounds = sourceBounds
    }

    LaunchedEffect(target) {
        if (target != null) {
            renderedTarget = target
            activeBounds = sourceBounds
            progress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.76f,
                    stiffness = 260f
                )
            ) {
                onProgressChanged(value)
            }
            onProgressChanged(1f)
        } else if (renderedTarget != null) {
            progress.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 0.84f,
                    stiffness = 300f
                )
            ) {
                onProgressChanged(value)
            }
            onProgressChanged(0f)
            renderedTarget = null
            activeBounds = null
        }
    }

    val current = renderedTarget ?: return
    val p = progress.value

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = (scrimMaxAlpha * p).coerceIn(0f, 1f)))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    if (target != null) onDismiss()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        val w = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val h = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        Box(
            modifier = Modifier.graphicsLayer {
                val b = activeBounds
                val inv = 1f - p
                if (b != null && b.width() > 0 && b.height() > 0) {
                    val originCx = b.exactCenterX()
                    val originCy = b.exactCenterY()
                    translationX = (originCx - w / 2f) * inv
                    translationY = (originCy - h / 2f) * inv
                    val startScale = (b.width().toFloat() / (w * 0.76f)).coerceIn(0.16f, 0.36f)
                    val s = startScale + (1f - startScale) * p
                    scaleX = s
                    scaleY = s
                } else {
                    val s = 0.72f + 0.28f * p
                    scaleX = s
                    scaleY = s
                }
                alpha = (p * 5f).coerceIn(0f, 1f)
            },
            contentAlignment = Alignment.Center
        ) {
            content(current, p)
        }
    }
}

/**
 * Option A — Natural iOS SpringBoard Landing Halo:
 * Plays a crisp, luminous Liquid Glass specular catch ripple right on top of the
 * exact icon of the app you just returned from, calibrated after Pixel's system close
 * so it feels cohesive and organic without any fake second-window flicker.
 */
@Composable
fun IconLandingHaloOverlay(
    targetBounds: Rect?,
    triggerId: Int
) {
    if (targetBounds == null || triggerId == 0 || targetBounds.width() <= 0) return

    val density = LocalDensity.current
    val pulse = remember(triggerId) { Animatable(0f) }
    var visible by remember(triggerId) { mutableStateOf(false) }

    LaunchedEffect(triggerId) {
        // Brief handoff wait so Pixel's system close reveals GlassOS 26 right as the catch begins
        delay(110)
        visible = true
        pulse.snapTo(0f)
        pulse.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = 0.72f,
                stiffness = 220f
            )
        )
        visible = false
    }

    if (!visible) return
    val p = pulse.value
    val widthDp = with(density) { targetBounds.width().toDp() }
    val heightDp = with(density) { targetBounds.height().toDp() }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .offset { IntOffset(targetBounds.left, targetBounds.top) }
                .size(widthDp, heightDp)
                .graphicsLayer {
                    // Gently expands outward as the icon catches the landing, then dissolves cleanly
                    val s = 1.24f - (0.20f * p)
                    scaleX = s
                    scaleY = s
                    alpha = ((1f - p) * 0.85f).coerceIn(0f, 0.85f)
                }
                .border(
                    width = 2.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = 0.95f),
                            Color(0xFF64D2FF).copy(alpha = 0.70f),
                            Color.White.copy(alpha = 0.85f)
                        )
                    ),
                    shape = DefaultSquircleShape
                )
        )
    }
}
