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

/**
 * True iOS 26 origin-to-center pop-up & return-to-icon morph container.
 *
 * Opens by springing directly OUT of [sourceBounds] (exact icon/folder window rect)
 * into full size, and when [target] becomes null it retains the content while springing
 * smoothly BACK into that exact icon's (x, y) coordinates at 120Hz purely on the RenderThread.
 */
@Composable
fun <T> IosOriginPopContainer(
    target: T?,
    sourceBounds: Rect?,
    scrimMaxAlpha: Float = 0.40f,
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
                    dampingRatio = 0.80f,
                    stiffness = 380f
                )
            )
        } else if (renderedTarget != null) {
            progress.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 0.90f,
                    stiffness = 460f
                )
            )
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
                    // Start near the actual icon size (~0.24x) and expand cleanly to 1.0x
                    val startScale = (b.width().toFloat() / (w * 0.78f)).coerceIn(0.20f, 0.42f)
                    val s = startScale + (1f - startScale) * p
                    scaleX = s
                    scaleY = s
                } else {
                    val s = 0.78f + 0.22f * p
                    scaleX = s
                    scaleY = s
                }
                // Crisp fade-in/out near the icon so there's zero pop-in glitch
                alpha = (p * 1.35f).coerceIn(0f, 1f)
            },
            contentAlignment = Alignment.Center
        ) {
            content(current, p)
        }
    }
}
