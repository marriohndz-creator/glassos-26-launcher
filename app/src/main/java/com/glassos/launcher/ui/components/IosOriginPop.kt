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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.glassos.launcher.data.AppInfo
import com.glassos.launcher.data.IconCache
import com.glassos.launcher.data.IconStyle
import com.glassos.launcher.data.Ios26IconPack
import com.glassos.launcher.ui.theme.LiquidGlassSurface
import kotlinx.coroutines.delay

/**
 * True iOS 26 origin-to-center pop-up & return-to-icon morph container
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
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    val progress = remember { Animatable(0f) }

    LaunchedEffect(target) {
        if (target != null) {
            renderedTarget = target
            activeBounds = sourceBounds
            progress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.74f,
                    stiffness = 240f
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
                    stiffness = 290f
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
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
        Box(
            modifier = Modifier.graphicsLayer {
                val w = containerSize.width.toFloat().coerceAtLeast(1f)
                val h = containerSize.height.toFloat().coerceAtLeast(1f)
                val b = activeBounds

                val inv = 1f - p
                if (b != null) {
                    val originCx = b.exactCenterX()
                    val originCy = b.exactCenterY()
                    translationX = (originCx - w / 2f) * inv
                    translationY = (originCy - h / 2f) * inv
                    val startScale = (b.width().toFloat() / (w * 0.78f)).coerceIn(0.16f, 0.36f)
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
 * Full-screen iOS 26 App Launch Pop-Up Overlay:
 * The millisecond an app icon is tapped, a Liquid Glass app window springs out of
 * the exact (x, y, width, height) icon bounds to full screen, seamlessly handing off
 * to Android's activity launch at peak expansion with zero perceived lag.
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

    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    val progress = remember { Animatable(0f) }

    LaunchedEffect(triggerId) {
        progress.snapTo(0f)
        onProgressChanged(0f)
        var activityStarted = false

        // Fast, juicy 165ms iOS launch zoom from exact icon -> full screen
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 165, easing = FastOutSlowInEasing)
        ) {
            onProgressChanged(value)
            if (!activityStarted && value >= 0.72f) {
                activityStarted = true
                onLaunchActivityNow()
            }
        }
        if (!activityStarted) {
            onLaunchActivityNow()
        }
        // Hold full-screen morph briefly so Android's incoming app window fades directly over it
        delay(260)
        onProgressChanged(0f)
        onFinished()
    }

    val p = progress.value
    val density = LocalDensity.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it },
        contentAlignment = Alignment.Center
    ) {
        val w = containerSize.width.toFloat()
        val h = containerSize.height.toFloat()
        if (w > 0f && h > 0f) {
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

            // Layer 1: Full-screen Liquid Glass window expanding out of exact icon bounds
            LiquidGlassSurface(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationX = tx
                        translationY = ty
                        scaleX = curScaleX
                        scaleY = curScaleY
                        alpha = (0.45f + p * 0.55f).coerceIn(0f, 1f)
                    },
                shape = RoundedCornerShape(42.dp),
                intensity = 0.85f,
                darkBackdrop = true
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xD80C101A))
                )
            }

            // Layer 2: Un-distorted crisp app icon soaring from exact icon size -> splash center
            val iconScale = 1f + (1.15f * p)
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
                    alpha = (1f - p * 0.35f).coerceIn(0.60f, 1f)
                }
            )
        }
    }
}

/**
 * Full-screen iOS 26 Return-to-Icon Flyback Overlay:
 * Waits until the launcher window actually receives focus (so Pixel's system Home gesture
 * never eats our frames!), then smoothly shrinks a full-screen rounded Liquid Glass app card
 * ALL THE WAY back into the exact (x, y, 62.dp) coordinates of the closed app's icon!
 */
@Composable
fun AppReturnFlybackOverlay(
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

    val windowInfo = LocalWindowInfo.current
    val useIosPack = LocalIos26IconPackEnabled.current
    val liveType = remember(app.packageName, useIosPack) {
        if (useIosPack) Ios26IconPack.liveIconTypeFor(app) else null
    }
    val bmp = if (liveType == null) rememberAppIconBitmap(app, iconCache) else null

    var active by remember(triggerId) { mutableStateOf(true) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    val progress = remember(triggerId) { Animatable(1f) }

    LaunchedEffect(triggerId, windowInfo.isWindowFocused) {
        if (!active) return@LaunchedEffect
        // Wait until launcher window is truly focused and measured so every single frame is visible!
        if (!windowInfo.isWindowFocused) return@LaunchedEffect

        progress.snapTo(1f)
        onProgressChanged(1f)
        // Brief 1-frame settle so containerSize is guaranteed non-zero on Pixel
        delay(16)
        progress.animateTo(
            targetValue = 0f,
            animationSpec = spring(
                dampingRatio = 0.80f,
                stiffness = 195f
            )
        ) {
            onProgressChanged(value)
        }
        onProgressChanged(0f)
        active = false
        onFinished()
    }

    if (!active) return
    val p = progress.value
    val density = LocalDensity.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it },
        contentAlignment = Alignment.Center
    ) {
        val w = containerSize.width.toFloat()
        val h = containerSize.height.toFloat()
        if (w > 0f && h > 0f) {
            val inv = 1f - p
            val iconW = targetBounds?.width()?.toFloat()?.coerceAtLeast(with(density) { 56.dp.toPx() })
                ?: with(density) { 62.dp.toPx() }
            val iconH = targetBounds?.height()?.toFloat()?.coerceAtLeast(with(density) { 56.dp.toPx() })
                ?: with(density) { 62.dp.toPx() }

            val endScaleX = (iconW / w).coerceIn(0.10f, 0.35f)
            val endScaleY = (iconH / h).coerceIn(0.05f, 0.25f)
            val curScaleX = endScaleX + (1f - endScaleX) * p
            val curScaleY = endScaleY + (1f - endScaleY) * p

            val targetCx = targetBounds?.exactCenterX() ?: (w / 2f)
            val targetCy = targetBounds?.exactCenterY() ?: (h / 2f)
            val tx = (targetCx - w / 2f) * inv
            val ty = (targetCy - h / 2f) * inv

            // Layer 1: Full-screen rounded Liquid Glass window shrinking directly into the icon slot
            LiquidGlassSurface(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationX = tx
                        translationY = ty
                        scaleX = curScaleX
                        scaleY = curScaleY
                        // Stays crisp until the last 18% where it seamlessly hands off to the real icon!
                        alpha = (p * 5.5f).coerceIn(0f, 0.98f)
                    },
                shape = RoundedCornerShape(42.dp),
                intensity = 0.84f,
                darkBackdrop = true,
                elevation = 16.dp
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xCC0D121D))
                )
            }

            // Layer 2: Un-distorted crisp app icon flying along the exact same trajectory down to exact icon size!
            val iconStartScale = 2.15f
            val iconCurScale = 1f + (iconStartScale - 1f) * p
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
                    scaleX = iconCurScale
                    scaleY = iconCurScale
                    alpha = (p * 6f).coerceIn(0f, 1f)
                }
            )
        }
    }
}
