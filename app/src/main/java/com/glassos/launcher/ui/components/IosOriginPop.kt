package com.glassos.launcher.ui.components

import android.graphics.Rect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.glassos.launcher.data.AppInfo
import com.glassos.launcher.data.IconCache
import com.glassos.launcher.data.IconStyle
import com.glassos.launcher.data.Ios26IconPack
import com.glassos.launcher.ui.theme.DefaultSquircleShape
import com.glassos.launcher.ui.theme.LiquidGlassSurface
import kotlinx.coroutines.delay

private val IosLaunchEasing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)

/**
 * True Frame-0 iOS 26 origin-to-center pop-up & return-to-icon morph container
 * used for Folders, Haptic Touch Menus, and App Library Category Pods.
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
 * True Frame-0 iOS 26 Icon-to-Fullscreen App Launch Pop-Up Overlay.
 *
 * Uses [BoxWithConstraints] so screen dimensions are 100% known on Frame 0 (zero skipped frames!).
 * The tapped icon lifts directly off its exact [sourceBounds] pixel coordinates and expands
 * smoothly to full screen over 215ms before handing off cleanly to Android's Activity launch.
 * Works on Google Pixel without modifying Android Developer Options or requiring root!
 */
@Composable
fun AppLaunchPopOverlay(
    app: AppInfo?,
    sourceBounds: Rect?,
    triggerId: Int,
    iconCache: IconCache,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float,
    onProgressChanged: (Float) -> Unit,
    onLaunchActivityNow: () -> Unit,
    onFinished: () -> Unit
) {
    if (app == null || triggerId == 0) return

    val useIosPack = LocalIos26IconPackEnabled.current
    val liveType = remember(app.packageName, useIosPack) {
        if (useIosPack) Ios26IconPack.liveIconTypeFor(app) else null
    }
    val bmp = if (liveType == null) rememberAppIconBitmap(app, iconCache) else null
    val progress = remember(triggerId) { Animatable(0f) }

    LaunchedEffect(triggerId) {
        progress.snapTo(0f)
        onProgressChanged(0f)
        var launched = false

        // 215ms unmistakable iOS ease-out launch zoom directly from the exact tapped icon
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 215, easing = IosLaunchEasing)
        ) {
            onProgressChanged(value)
            if (!launched && value >= 0.86f) {
                launched = true
                onLaunchActivityNow()
            }
        }
        if (!launched) {
            onLaunchActivityNow()
        }
        // Hold briefly while Android's incoming app covers the screen (cleared immediately on ON_STOP)
        delay(360)
        onProgressChanged(0f)
        onFinished()
    }

    val p = progress.value
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        val w = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val h = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val inv = 1f - p

        val iconW = sourceBounds?.width()?.toFloat()?.coerceAtLeast(with(density) { 56.dp.toPx() })
            ?: with(density) { 62.dp.toPx() }
        val iconH = sourceBounds?.height()?.toFloat()?.coerceAtLeast(with(density) { 56.dp.toPx() })
            ?: with(density) { 62.dp.toPx() }

        val startScaleX = (iconW / w).coerceIn(0.10f, 0.35f)
        val startScaleY = (iconH / h).coerceIn(0.05f, 0.25f)
        val curScaleX = startScaleX + (1f - startScaleX) * p
        val curScaleY = startScaleY + (1f - startScaleY) * p

        val originCx = sourceBounds?.exactCenterX() ?: (w / 2f)
        val originCy = sourceBounds?.exactCenterY() ?: (h / 2f)
        val tx = (originCx - w / 2f) * inv
        val ty = (originCy - h / 2f) * inv

        // Layer 1: Expanding Liquid Glass rounded app window starting at exact icon coordinates
        LiquidGlassSurface(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = tx
                    translationY = ty
                    scaleX = curScaleX
                    scaleY = curScaleY
                    alpha = (0.55f + p * 0.45f).coerceIn(0f, 1f)
                },
            shape = RoundedCornerShape(40.dp),
            intensity = 0.88f,
            darkBackdrop = true,
            elevation = 20.dp
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(0xE81C2438),
                                Color(0xF00E1320)
                            )
                        )
                    )
            )
        }

        // Layer 2: Un-distorted crisp app icon lifting right off its Home slot into splash center
        val iconScale = 1f + (0.85f * p)
        IosIconTile(
            bitmap = bmp,
            fallbackLetter = app.label.firstOrNull()?.uppercase() ?: "?",
            iconStyle = iconStyle,
            tintColor = tintColor,
            glassIntensity = glassIntensity,
            size = with(density) { iconW.toDp() },
            liveIconType = liveType,
            modifier = Modifier.graphicsLayer {
                translationX = tx
                translationY = ty
                scaleX = iconScale
                scaleY = iconScale
                alpha = (1f - (p * 0.20f)).coerceIn(0.75f, 1f)
            }
        )
    }
}

/**
 * Option A — Natural iOS SpringBoard Landing Halo:
 * Plays a crisp, luminous Liquid Glass specular catch ripple right on top of the
 * exact icon of the app you just returned from.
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
