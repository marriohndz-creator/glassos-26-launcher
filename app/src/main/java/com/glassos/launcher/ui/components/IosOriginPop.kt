package com.glassos.launcher.ui.components

import android.graphics.Rect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.glassos.launcher.data.AnimFeelPreset
import com.glassos.launcher.data.AppInfo
import com.glassos.launcher.data.IconCache
import com.glassos.launcher.data.IconStyle
import com.glassos.launcher.data.Ios26IconPack
import com.glassos.launcher.data.LiveIosIconType
import kotlinx.coroutines.delay

/**
 * Smooth, deliberate ease-out cubic curves:
 * responsive right on tap/release, yet clearly visible and fluid across the entire
 * icon <-> window travel at 120Hz (never teleporting in 3 frames!).
 */
private val IosOpenEasing = CubicBezierEasing(0.22f, 0.61f, 0.36f, 1.0f)
private val IosCloseEasing = CubicBezierEasing(0.20f, 0.72f, 0.30f, 1.0f)

/**
 * Zero-recomposition state holder read exclusively inside GraphicsLayer / Canvas Draw phases
 * so Home Screen spatial zoom and morph rendering run at a locked 120fps with zero flicker.
 */
@Stable
class AppMorphProgressState {
    var openProgress by mutableFloatStateOf(0f)
    var returnProgress by mutableFloatStateOf(0f)

    val activeProgress: Float
        get() = maxOf(openProgress, returnProgress)
}

/**
 * Samples the dominant outer-perimeter background color of an app's icon in ~0.1ms
 * so the expanding & returning Liquid Glass card blends softly with the app's identity
 * without ever flashing black or blazing white.
 */
@Composable
private fun rememberIconEdgeGlassTint(
    appKey: String,
    bitmap: ImageBitmap?,
    liveType: LiveIosIconType?
): Color {
    return remember(appKey, bitmap, liveType) {
        when (liveType) {
            LiveIosIconType.CALENDAR -> Color(0xFFE6ECF5)
            LiveIosIconType.CLOCK -> Color(0xFFD2DFF2)
            null -> {
                if (bitmap == null) {
                    Color(0xFFDCE7F6)
                } else {
                    runCatching {
                        val bmp = bitmap.asAndroidBitmap()
                        val w = bmp.width
                        val h = bmp.height
                        var rSum = 0L
                        var gSum = 0L
                        var bSum = 0L
                        var count = 0L

                        val steps = 8
                        for (i in 1 until steps) {
                            val t = i.toFloat() / steps.toFloat()
                            val coords = arrayOf(
                                (w * t).toInt() to (h * 0.16f).toInt(),
                                (w * t).toInt() to (h * 0.84f).toInt(),
                                (w * 0.16f).toInt() to (h * t).toInt(),
                                (w * 0.84f).toInt() to (h * t).toInt()
                            )
                            for ((px, py) in coords) {
                                val c = bmp.getPixel(px.coerceIn(0, w - 1), py.coerceIn(0, h - 1))
                                val a = (c ushr 24) and 0xFF
                                if (a > 140) {
                                    rSum += (c ushr 16) and 0xFF
                                    gSum += (c ushr 8) and 0xFF
                                    bSum += c and 0xFF
                                    count++
                                }
                            }
                        }

                        if (count == 0L) {
                            Color(0xFFDCE7F6)
                        } else {
                            val r = (rSum / count).toInt().coerceIn(0, 255)
                            val g = (gSum / count).toInt().coerceIn(0, 255)
                            val b = (bSum / count).toInt().coerceIn(0, 255)
                            val sampled = Color(red = r, green = g, blue = b)
                            val luminance = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
                            // Keep tone soft and balanced (never dark black, never harsh bright strobe)
                            val liftFraction = when {
                                luminance < 0.22f -> 0.44f
                                luminance < 0.45f -> 0.28f
                                else -> 0.16f
                            }
                            lerp(sampled, Color(0xFFDDE8F7), liftFraction)
                        }
                    }.getOrDefault(Color(0xFFDCE7F6))
                }
            }
        }
    }
}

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
                    dampingRatio = 0.78f,
                    stiffness = 280f
                )
            ) {
                onProgressChanged(value)
            }
            onProgressChanged(1f)
        } else if (renderedTarget != null) {
            progress.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 0.85f,
                    stiffness = 320f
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
 * Flicker-Free Pure-GPU iOS 26 Squircle-to-Fullscreen App Launch Morph:
 * - Expands smoothly out of [sourceBounds] using [IosOpenEasing] over [AnimFeelPreset.openDurationMs]
 *   so the eye clearly follows the icon morphing into the window without rushing.
 * - Launches Android's Activity in parallel around ~55-60% elapsed time (~200ms in iOS 26 preset)
 *   so the real app fades in smoothly over the frosted glass without black flashes or cutoffs.
 * - Uses pure Canvas + GraphicsLayer (ZERO per-frame relayout, ZERO clip-surface flicker!).
 */
@Composable
fun AppLaunchPopOverlay(
    app: AppInfo?,
    sourceBounds: Rect?,
    triggerId: Int,
    feelPreset: AnimFeelPreset,
    morphState: AppMorphProgressState,
    iconCache: IconCache,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float,
    onLaunchActivityNow: () -> Unit,
    onFinished: () -> Unit
) {
    if (app == null || triggerId == 0) return

    val useIosPack = LocalIos26IconPackEnabled.current
    val liveType = remember(app.packageName, useIosPack) {
        if (useIosPack) Ios26IconPack.liveIconTypeFor(app) else null
    }
    val bmp = if (liveType == null) rememberAppIconBitmap(app, iconCache) else null
    val glassTint = rememberIconEdgeGlassTint(app.key, bmp, liveType)
    val progress = remember(triggerId) { Animatable(0f) }

    LaunchedEffect(triggerId) {
        progress.snapTo(0f)
        morphState.openProgress = 0f
        var launched = false

        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = feelPreset.openDurationMs,
                easing = IosOpenEasing
            )
        ) {
            morphState.openProgress = value
            if (!launched && value >= feelPreset.launchTriggerProgress) {
                launched = true
                onLaunchActivityNow()
            }
        }
        if (!launched) {
            onLaunchActivityNow()
        }
        // Keep translucent frosted card steady until ON_STOP clears it once the incoming app is fully opaque
        delay(500)
        morphState.openProgress = 0f
        onFinished()
    }

    PureGpuSquircleMorph(
        app = app,
        bitmap = bmp,
        liveType = liveType,
        glassTint = glassTint,
        anchorBounds = sourceBounds,
        spatialProgressProvider = { progress.value },
        entryEnvelopeProvider = { 1f },
        isClosing = false,
        iconStyle = iconStyle,
        tintColor = tintColor,
        glassIntensity = glassIntensity
    )
}

/**
 * Flicker-Free Exact Inverse Squircle App Close Morph:
 * - Softly fades in over ~50ms at a comfortable mid-screen scale (0.68) so there is NEVER
 *   a sudden bright strobe flash when Pixel finishes revealing GlassOS 26.
 * - Glides deliberately over [AnimFeelPreset.returnDurationMs] using [IosCloseEasing] straight
 *   back into [targetBounds], dissolving the frosted card back into the crisp app icon.
 * - Calls [onDocked] at arrival for a subtle elastic dock micro-settle.
 */
@Composable
fun AppReturnPopOverlay(
    app: AppInfo?,
    targetBounds: Rect?,
    triggerId: Int,
    feelPreset: AnimFeelPreset,
    morphState: AppMorphProgressState,
    iconCache: IconCache,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float,
    onDocked: () -> Unit,
    onFinished: () -> Unit
) {
    if (app == null || triggerId == 0) return

    val useIosPack = LocalIos26IconPackEnabled.current
    val liveType = remember(app.packageName, useIosPack) {
        if (useIosPack) Ios26IconPack.liveIconTypeFor(app) else null
    }
    val bmp = if (liveType == null) rememberAppIconBitmap(app, iconCache) else null
    val glassTint = rememberIconEdgeGlassTint(app.key, bmp, liveType)

    var active by remember(triggerId) { mutableStateOf(true) }
    // t goes cleanly from 0f (start of return) -> 1f (docked in icon slot)
    val returnT = remember(triggerId) { Animatable(0f) }

    LaunchedEffect(triggerId) {
        active = true
        returnT.snapTo(0f)
        morphState.returnProgress = 0f

        returnT.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = feelPreset.returnDurationMs,
                easing = IosCloseEasing
            )
        ) {
            val t = value
            val entryFade = (t / 0.14f).coerceIn(0f, 1f)
            val spatialP = (1f - t) * 0.68f
            morphState.returnProgress = entryFade * spatialP
        }
        morphState.returnProgress = 0f
        active = false
        onDocked()
        onFinished()
    }

    if (!active) return

    PureGpuSquircleMorph(
        app = app,
        bitmap = bmp,
        liveType = liveType,
        glassTint = glassTint,
        anchorBounds = targetBounds,
        spatialProgressProvider = { (1f - returnT.value) * 0.68f },
        entryEnvelopeProvider = { (returnT.value / 0.14f).coerceIn(0f, 1f) },
        isClosing = true,
        iconStyle = iconStyle,
        tintColor = tintColor,
        glassIntensity = glassIntensity
    )
}

/**
 * Pure GPU-Only Squircle <-> Window Morph (Zero Relayout, Zero Clip Reallocation, Zero Flicker!):
 * - Layer 1: Full-screen [Canvas] drawing a single hardware-accelerated rounded rectangle with
 *   real interpolated width, height, center, and corner radius (`iconSquircle -> 44dp screen`).
 * - Layer 2: Single [IosIconTile] positioned exclusively via `graphicsLayer` matrix transform
 *   locked mathematically to the exact same interpolated center `(curCx, curCy)`.
 */
@Composable
private fun PureGpuSquircleMorph(
    app: AppInfo,
    bitmap: ImageBitmap?,
    liveType: LiveIosIconType?,
    glassTint: Color,
    anchorBounds: Rect?,
    spatialProgressProvider: () -> Float,
    entryEnvelopeProvider: () -> Float,
    isClosing: Boolean,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float
) {
    val density = LocalDensity.current
    val screenCornerPx = with(density) { 44.dp.toPx() }
    val rimWidthPx = with(density) { 1.1.dp.toPx() }
    val defaultIconPx = with(density) { 62.dp.toPx() }

    val iconW = anchorBounds?.width()?.toFloat()?.coerceAtLeast(with(density) { 52.dp.toPx() })
        ?: defaultIconPx
    val iconH = anchorBounds?.height()?.toFloat()?.coerceAtLeast(with(density) { 52.dp.toPx() })
        ?: defaultIconPx
    val iconCornerPx = iconW * 0.23f

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        val screenW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val screenH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val anchorCx = anchorBounds?.exactCenterX() ?: (screenW / 2f)
        val anchorCy = anchorBounds?.exactCenterY() ?: (screenH / 2f)

        val startW = if (isClosing) iconW else iconW * 0.92f
        val startH = if (isClosing) iconH else iconH * 0.92f

        // Layer 1: Pure GPU Canvas morphing glass surface (ZERO relayout, ZERO flicker!)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val p = spatialProgressProvider().coerceIn(0f, 1f)
            val env = entryEnvelopeProvider().coerceIn(0f, 1f)

            val curW = startW + (screenW - startW) * p
            val curH = startH + (screenH - startH) * p
            val curCx = anchorCx + (screenW / 2f - anchorCx) * p
            val curCy = anchorCy + (screenH / 2f - anchorCy) * p
            val topLeft = Offset(curCx - curW / 2f, curCy - curH / 2f)
            val rectSize = Size(curW, curH)
            val r = (iconCornerPx + (screenCornerPx - iconCornerPx) * p)
                .coerceAtMost(minOf(curW, curH) / 2f)
            val cr = CornerRadius(r, r)

            // Smooth, translucent Liquid Glass surface (never opaque strobe, never black flash)
            val bgAlpha = if (isClosing) {
                env * ((p - 0.04f) / 0.34f).coerceIn(0f, 1f) * 0.64f
            } else {
                ((p - 0.04f) / 0.46f).coerceIn(0f, 1f) * 0.72f
            }

            if (bgAlpha > 0.004f) {
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        0.0f to lerp(glassTint, Color.White, 0.18f).copy(alpha = bgAlpha),
                        0.5f to glassTint.copy(alpha = bgAlpha * 0.95f),
                        1.0f to lerp(glassTint, Color(0xFFD2DFEE), 0.16f).copy(alpha = bgAlpha * 0.92f),
                        startY = topLeft.y,
                        endY = topLeft.y + curH
                    ),
                    topLeft = topLeft,
                    size = rectSize,
                    cornerRadius = cr
                )
                // Soft Liquid Glass top specular highlight
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = bgAlpha * 0.32f),
                            Color.White.copy(alpha = bgAlpha * 0.04f),
                            Color.Transparent
                        ),
                        start = topLeft,
                        end = Offset(topLeft.x + curW * 0.72f, topLeft.y + curH * 0.55f)
                    ),
                    topLeft = topLeft,
                    size = rectSize,
                    cornerRadius = cr
                )
            }

            // Crisp undistorted 1.1dp specular glass rim around the morphing silhouette
            val rimAlpha = env *
                ((p - 0.04f) * 3.6f).coerceIn(0f, 1f) *
                (1f - (p - 0.80f).coerceAtLeast(0f) * 4.0f).coerceIn(0f, 1f)
            if (rimAlpha > 0.01f) {
                drawRoundRect(
                    brush = Brush.linearGradient(
                        0.0f to Color.White.copy(alpha = 0.58f * rimAlpha),
                        0.5f to Color.White.copy(alpha = 0.14f * rimAlpha),
                        1.0f to glassTint.copy(alpha = 0.36f * rimAlpha),
                        start = topLeft,
                        end = Offset(topLeft.x + curW, topLeft.y + curH)
                    ),
                    topLeft = topLeft,
                    size = rectSize,
                    cornerRadius = cr,
                    style = Stroke(width = rimWidthPx)
                )
            }
        }

        // Layer 2: Crisp icon artwork riding in exact lockstep on pure GPU transform
        IosIconTile(
            bitmap = bitmap,
            fallbackLetter = app.label.firstOrNull()?.uppercase() ?: "?",
            iconStyle = iconStyle,
            tintColor = tintColor,
            glassIntensity = glassIntensity,
            size = with(density) { iconW.toDp() },
            liveIconType = liveType,
            modifier = Modifier.graphicsLayer {
                val p = spatialProgressProvider().coerceIn(0f, 1f)
                val env = entryEnvelopeProvider().coerceIn(0f, 1f)
                val curCx = anchorCx + (screenW / 2f - anchorCx) * p
                val curCy = anchorCy + (screenH / 2f - anchorCy) * p
                translationX = curCx - screenW / 2f
                translationY = curCy - screenH / 2f
                if (isClosing) {
                    val s = 1f + 0.36f * p
                    scaleX = s
                    scaleY = s
                    alpha = env * (1f - (p - 0.12f).coerceAtLeast(0f) * 0.55f).coerceIn(0.60f, 1f)
                } else {
                    val s = 0.92f + 0.36f * p
                    scaleX = s
                    scaleY = s
                    alpha = (1f - (p - 0.25f).coerceAtLeast(0f) * 0.60f).coerceIn(0.55f, 1f)
                }
            }
        )
    }
}
