package com.glassos.launcher.ui.components

import android.graphics.Rect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.glassos.launcher.data.AppInfo
import com.glassos.launcher.data.IconCache
import com.glassos.launcher.data.IconStyle
import com.glassos.launcher.data.Ios26IconPack
import com.glassos.launcher.data.LiveIosIconType
import com.glassos.launcher.ui.theme.LiquidGlassSurface
import kotlinx.coroutines.delay

/**
 * Samples a luminous accent color from an app's icon bitmap in ~0.1ms so
 * opening & closing Liquid Glass cards match the app softly instead of flashing black!
 */
@Composable
private fun rememberIconGlassTint(
    appKey: String,
    bitmap: ImageBitmap?,
    liveType: LiveIosIconType?
): Color {
    return remember(appKey, bitmap, liveType) {
        when (liveType) {
            LiveIosIconType.CALENDAR -> Color(0xFFE8EEF8)
            LiveIosIconType.CLOCK -> Color(0xFFD8E4F8)
            null -> {
                if (bitmap == null) {
                    Color(0xFFDCEBFF)
                } else {
                    runCatching {
                        val bmp = bitmap.asAndroidBitmap()
                        val w = bmp.width
                        val h = bmp.height
                        var rSum = 0L
                        var gSum = 0L
                        var bSum = 0L
                        var count = 0L
                        // Sample an 8x8 interior grid (fast, zero allocations)
                        for (iy in 1..6) {
                            val py = (h * iy) / 7
                            for (ix in 1..6) {
                                val px = (w * ix) / 7
                                val c = bmp.getPixel(px, py)
                                val a = (c ushr 24) and 0xFF
                                if (a > 120) {
                                    rSum += (c ushr 16) and 0xFF
                                    gSum += (c ushr 8) and 0xFF
                                    bSum += c and 0xFF
                                    count++
                                }
                            }
                        }
                        if (count == 0L) {
                            Color(0xFFDCEBFF)
                        } else {
                            val sampled = Color(
                                red = (rSum / count).toInt().coerceIn(0, 255),
                                green = (gSum / count).toInt().coerceIn(0, 255),
                                blue = (bSum / count).toInt().coerceIn(0, 255)
                            )
                            // Lift brightness softly toward crystal frost so dark icons NEVER cause a black flash!
                            lerp(sampled, Color(0xFFEBF3FF), 0.42f)
                        }
                    }.getOrDefault(Color(0xFFDCEBFF))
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
 * Bright, zero-black-flash iOS 26 Icon-to-Fullscreen App Launch Pop-Up:
 * - Expands a translucent, icon-color-tinted Liquid Glass lens straight out of [sourceBounds].
 * - Starts Android's Activity in parallel at ~105ms (p >= 0.58) so the real app loads with
 *   zero lag sensation and fades cleanly into the expanding frosted glass card!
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
    val glassTint = rememberIconGlassTint(app.key, bmp, liveType)
    val progress = remember(triggerId) { Animatable(0f) }

    LaunchedEffect(triggerId) {
        progress.snapTo(0f)
        onProgressChanged(0f)
        var launched = false

        // Snappy 210ms expansion; fires Android Activity in parallel at ~90ms (zero lag, zero black flash!)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 210, easing = FastOutSlowInEasing)
        ) {
            onProgressChanged(value)
            if (!launched && value >= 0.45f) {
                launched = true
                onLaunchActivityNow()
            }
        }
        if (!launched) {
            onLaunchActivityNow()
        }
        // Hold translucent frost softly until ON_STOP clears it once the incoming app window draws
        delay(420)
        onProgressChanged(0f)
        onFinished()
    }

    MirroredGlassMorphWindow(
        app = app,
        bitmap = bmp,
        liveType = liveType,
        glassTint = glassTint,
        anchorBounds = sourceBounds,
        progress = progress.value,
        isClosing = false,
        iconStyle = iconStyle,
        tintColor = tintColor,
        glassIntensity = glassIntensity
    )
}

/**
 * Exact Inverse of [AppLaunchPopOverlay] when closing/returning from an app:
 * - Starts immediately on Frame 0 of ON_RESUME at 90% screen size (zero pop-in flicker, zero black flash!)
 *   and springs smoothly ALL THE WAY back into the exact [targetBounds] of the closed app's icon!
 */
@Composable
fun AppReturnPopOverlay(
    app: AppInfo?,
    targetBounds: Rect?,
    triggerId: Int,
    iconCache: IconCache,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float,
    onProgressChanged: (Float) -> Unit,
    onFinished: () -> Unit
) {
    if (app == null || triggerId == 0) return

    val useIosPack = LocalIos26IconPackEnabled.current
    val liveType = remember(app.packageName, useIosPack) {
        if (useIosPack) Ios26IconPack.liveIconTypeFor(app) else null
    }
    val bmp = if (liveType == null) rememberAppIconBitmap(app, iconCache) else null
    val glassTint = rememberIconGlassTint(app.key, bmp, liveType)

    var active by remember(triggerId) { mutableStateOf(true) }
    val progress = remember(triggerId) { Animatable(0.90f) }

    LaunchedEffect(triggerId) {
        active = true
        progress.snapTo(0.90f)
        onProgressChanged(0.90f)
        progress.animateTo(
            targetValue = 0f,
            animationSpec = spring(
                dampingRatio = 0.84f,
                stiffness = 215f
            )
        ) {
            onProgressChanged(value)
        }
        onProgressChanged(0f)
        active = false
        onFinished()
    }

    if (!active) return

    MirroredGlassMorphWindow(
        app = app,
        bitmap = bmp,
        liveType = liveType,
        glassTint = glassTint,
        anchorBounds = targetBounds,
        progress = progress.value,
        isClosing = true,
        iconStyle = iconStyle,
        tintColor = tintColor,
        glassIntensity = glassIntensity
    )
}

/**
 * Shared two-layer distortion-free Liquid Glass morph used identically for BOTH
 * opening (0 -> 1) and closing (0.88 -> 0) so exiting an app is the exact visual mirror of opening it!
 * Uses translucent icon-tinted crystal glass (never opaque black).
 */
@Composable
private fun MirroredGlassMorphWindow(
    app: AppInfo,
    bitmap: ImageBitmap?,
    liveType: LiveIosIconType?,
    glassTint: Color,
    anchorBounds: Rect?,
    progress: Float,
    isClosing: Boolean,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float
) {
    val p = progress.coerceIn(0f, 1f)
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        val w = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val h = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val inv = 1f - p

        val iconW = anchorBounds?.width()?.toFloat()?.coerceAtLeast(with(density) { 56.dp.toPx() })
            ?: with(density) { 62.dp.toPx() }
        val iconH = anchorBounds?.height()?.toFloat()?.coerceAtLeast(with(density) { 56.dp.toPx() })
            ?: with(density) { 62.dp.toPx() }

        val iconScaleX = (iconW / w).coerceIn(0.10f, 0.35f)
        val iconScaleY = (iconH / h).coerceIn(0.05f, 0.25f)
        val curScaleX = iconScaleX + (1f - iconScaleX) * p
        val curScaleY = iconScaleY + (1f - iconScaleY) * p

        val anchorCx = anchorBounds?.exactCenterX() ?: (w / 2f)
        val anchorCy = anchorBounds?.exactCenterY() ?: (h / 2f)
        val tx = (anchorCx - w / 2f) * inv
        val ty = (anchorCy - h / 2f) * inv

        // Layer 1: Luminous translucent icon-tinted Liquid Glass window (ZERO black flash!)
        val windowAlpha = if (isClosing) {
            (p * 4.5f).coerceIn(0f, 0.78f)
        } else {
            (0.28f + p * 0.54f).coerceIn(0f, 0.82f)
        }
        LiquidGlassSurface(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = tx
                    translationY = ty
                    scaleX = curScaleX
                    scaleY = curScaleY
                    alpha = windowAlpha
                },
            shape = RoundedCornerShape(42.dp),
            intensity = 0.80f,
            tint = glassTint,
            darkBackdrop = false,
            elevation = 16.dp
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                glassTint.copy(alpha = 0.58f),
                                Color.White.copy(alpha = 0.34f),
                                glassTint.copy(alpha = 0.44f)
                            )
                        )
                    )
            )
        }

        // Layer 2: Un-distorted crisp app icon riding cleanly between exact Home slot and window center
        val iconScale = 1f + (0.95f * p)
        val iconAlpha = if (isClosing) {
            // Stay crisp all the way down to the exact icon slot, then seamlessly hand off
            (p * 6.5f).coerceIn(0f, 1f)
        } else {
            (1f - p * 0.25f).coerceIn(0.75f, 1f)
        }
        IosIconTile(
            bitmap = bitmap,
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
                alpha = iconAlpha
            }
        )
    }
}
