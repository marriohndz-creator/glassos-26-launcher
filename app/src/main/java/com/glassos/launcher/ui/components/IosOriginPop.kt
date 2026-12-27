package com.glassos.launcher.ui.components

import androidx.compose.ui.draw.drawBehind
import android.graphics.Rect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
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

/**
 * True Frame-0 iOS 26 origin-to-center pop-up & return-to-icon morph container
 * used exclusively for 100%-native in-launcher overlays:
 * Folders, Haptic Touch Menus, Folder Menus, and App Library Category Pods.
 */
@Composable
fun <T> IosOriginPopContainer(
    target: T?,
    sourceBounds: Rect?,
    scrimMaxAlpha: Float = 0.40f,
    onProgressChanged: (Float) -> Unit = {},
    onDismiss: () -> Unit,
    content: @Composable BoxScope.(T) -> Unit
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
                    dampingRatio = 0.80f,
                    stiffness = 300f
                )
            ) {
                onProgressChanged(value)
            }
            onProgressChanged(1f)
        } else if (renderedTarget != null) {
            progress.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 0.86f,
                    stiffness = 340f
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

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind { drawRect(Color.Black, alpha = (scrimMaxAlpha * progress.value).coerceIn(0f, 1f)) }
            .then(
                // Once closing, let taps through instead of swallowing them until the spring settles
                if (target != null) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
                } else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        val w = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val h = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        Box(
            modifier = Modifier.graphicsLayer {
                val p = progress.value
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
                    val s = 0.78f + 0.22f * p
                    scaleX = s
                    scaleY = s
                }
                alpha = (p * 5f).coerceIn(0f, 1f)
            },
            contentAlignment = Alignment.Center
        ) {
            content(current)
        }
    }
}
