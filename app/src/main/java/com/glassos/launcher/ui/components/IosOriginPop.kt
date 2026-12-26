package com.glassos.launcher.ui.components

import android.graphics.Rect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.glassos.launcher.data.AppInfo
import com.glassos.launcher.data.IconCache
import com.glassos.launcher.data.IconStyle
import com.glassos.launcher.data.Ios26IconPack
import com.glassos.launcher.ui.theme.LiquidGlassSurface

/**
 * True iOS 26 origin-to-center pop-up & return-to-icon morph container.
 *
 * - Opens by springing visibly OUT of [sourceBounds] (exact icon/folder/pod coordinates).
 * - Closes by shrinking and gliding BACK all the way into [sourceBounds] before dissolving
 *   in the final 20% so the return-to-icon trajectory is crystal clear at 120Hz.
 * - Reports live [onProgressChanged] (0f..1f) so background blur stays perfectly synced.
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
                // Stay fully opaque during 80% of the flight back to the icon so the return motion is unmistakable!
                alpha = (p * 5f).coerceIn(0f, 1f)
            },
            contentAlignment = Alignment.Center
        ) {
            content(current, p)
        }
    }
}

/**
 * Silky iOS return-to-icon flyback overlay played when returning to GlassOS 26
 * after closing an app: a frosted Liquid Glass morph card shrinks directly back
 * into the exact (x, y) coordinates of the app icon that was launched.
 */
@Composable
fun AppReturnFlybackOverlay(
    app: AppInfo?,
    sourceBounds: Rect?,
    triggerId: Int,
    iconCache: IconCache,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float
) {
    if (app == null || sourceBounds == null || triggerId == 0) return

    val useIosPack = LocalIos26IconPackEnabled.current
    val liveType = remember(app.packageName, useIosPack) {
        if (useIosPack) Ios26IconPack.liveIconTypeFor(app) else null
    }
    val bmp = if (liveType == null) rememberAppIconBitmap(app, iconCache) else null

    var active by remember { mutableStateOf(false) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    val progress = remember { Animatable(1f) }

    LaunchedEffect(triggerId) {
        active = true
        progress.snapTo(1f)
        progress.animateTo(
            targetValue = 0f,
            animationSpec = spring(
                dampingRatio = 0.80f,
                stiffness = 240f
            )
        )
        active = false
    }

    if (!active) return
    val p = progress.value

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it },
        contentAlignment = Alignment.Center
    ) {
        LiquidGlassSurface(
            modifier = Modifier
                .size(220.dp)
                .graphicsLayer {
                    val w = containerSize.width.toFloat().coerceAtLeast(1f)
                    val h = containerSize.height.toFloat().coerceAtLeast(1f)
                    val inv = 1f - p
                    translationX = (sourceBounds.exactCenterX() - w / 2f) * inv
                    translationY = (sourceBounds.exactCenterY() - h / 2f) * inv
                    val iconScale = (sourceBounds.width().toFloat() / size.width.coerceAtLeast(1f)).coerceIn(0.24f, 0.42f)
                    val s = iconScale + (1.45f - iconScale) * p
                    scaleX = s
                    scaleY = s
                    alpha = (p * 4.5f).coerceIn(0f, 0.96f)
                },
            shape = RoundedCornerShape(46.dp),
            intensity = 0.78f,
            darkBackdrop = true,
            elevation = 18.dp
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                IosIconTile(
                    bitmap = bmp,
                    fallbackLetter = app.label.firstOrNull()?.uppercase() ?: "?",
                    iconStyle = iconStyle,
                    tintColor = tintColor,
                    glassIntensity = glassIntensity,
                    size = 112.dp,
                    liveIconType = liveType
                )
            }
        }
    }
}
