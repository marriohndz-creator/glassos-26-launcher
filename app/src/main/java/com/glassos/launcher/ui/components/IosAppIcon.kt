package com.glassos.launcher.ui.components

import android.graphics.Rect
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassos.launcher.data.AppInfo
import com.glassos.launcher.data.IconCache
import com.glassos.launcher.data.IconStyle
import com.glassos.launcher.ui.theme.DefaultSquircleShape
import com.glassos.launcher.ui.theme.GlassPalette
import com.glassos.launcher.ui.theme.IosMotion
import kotlin.math.abs

@Composable
fun rememberAppIconBitmap(app: AppInfo, iconCache: IconCache): ImageBitmap? {
    var bitmap by remember(app.key) { mutableStateOf(iconCache.getCached(app.key)) }
    LaunchedEffect(app.key) {
        if (bitmap == null) {
            bitmap = iconCache.loadIcon(app)
        }
    }
    return bitmap
}

/**
 * Authentic iOS 26 app icon with Liquid Glass / Classic / Dark / Tinted rendering,
 * spring press physics, red notification badge, and zero-idle-cost Jiggle Mode.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun IosAppIcon(
    app: AppInfo,
    iconCache: IconCache,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float,
    iconSize: Dp = 60.dp,
    showLabel: Boolean = true,
    badgeCount: Int = 0,
    isJiggleMode: Boolean = false,
    enableHaptics: Boolean = true,
    onClick: (Rect?) -> Unit,
    onLongClick: () -> Unit,
    onRemoveInJiggle: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.88f else 1f,
        animationSpec = IosMotion.tapBounce(),
        label = "iconPressScale"
    )

    var windowRect by remember { mutableStateOf<Rect?>(null) }

    // Jiggle animation ONLY runs while isJiggleMode is true — 0% idle cost!
    val jiggleRotation = if (isJiggleMode) {
        val phaseOffset = remember(app.key) { (abs(app.key.hashCode()) % 7) * 28 }
        val duration = remember(app.key) { 125 + (abs(app.key.hashCode()) % 3) * 14 }
        val infinite = rememberInfiniteTransition(label = "jiggle")
        val angle by infinite.animateFloat(
            initialValue = -2.1f,
            targetValue = 2.1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = duration, delayMillis = 0, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
                initialStartOffset = androidx.compose.animation.core.StartOffset(phaseOffset)
            ),
            label = "jiggleAngle"
        )
        angle
    } else {
        0f
    }

    val bitmap = rememberAppIconBitmap(app, iconCache)

    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                rotationZ = jiggleRotation
            }
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    if (enableHaptics) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    onClick(windowRect)
                },
                onLongClick = {
                    if (enableHaptics) {
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    }
                    onLongClick()
                }
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top
    ) {
        Box(
            modifier = Modifier.size(iconSize + 8.dp),
            contentAlignment = Alignment.Center
        ) {
            IosIconTile(
                bitmap = bitmap,
                fallbackLetter = app.label.firstOrNull()?.uppercase() ?: "?",
                iconStyle = iconStyle,
                tintColor = tintColor,
                glassIntensity = glassIntensity,
                size = iconSize,
                modifier = Modifier.onGloballyPositioned { coords ->
                    val b = coords.boundsInWindow()
                    windowRect = Rect(b.left.toInt(), b.top.toInt(), b.right.toInt(), b.bottom.toInt())
                }
            )

            // Red iOS notification badge (hidden during jiggle mode)
            if (badgeCount > 0 && !isJiggleMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = (-1).dp, y = 0.dp)
                        .shadow(4.dp, CircleShape)
                        .background(GlassPalette.BadgeRed, CircleShape)
                        .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                        .widthIn(min = 20.dp)
                        .height(20.dp)
                        .padding(horizontal = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }

            // Frosted Liquid Glass "-" remove button during Jiggle Mode
            if (isJiggleMode && onRemoveInJiggle != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset(x = 0.dp, y = 0.dp)
                        .size(22.dp)
                        .shadow(3.dp, CircleShape)
                        .clip(CircleShape)
                        .background(Color(0xD8D8DCE6))
                        .border(0.8.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                        .combinedClickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onRemoveInJiggle
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Remove,
                        contentDescription = "Quitar",
                        tint = Color(0xFF1C1C1E),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }

        if (showLabel) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = app.label,
                color = Color.White,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                style = TextStyle(
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.65f),
                        offset = Offset(0f, 1.5f),
                        blurRadius = 4f
                    )
                ),
                modifier = Modifier
                    .widthIn(max = iconSize + 14.dp)
                    .padding(horizontal = 2.dp)
            )
        }
    }
}

/**
 * Pure squircle icon tile usable on Home Screen, Dock, Folders, Spotlight, and App Library.
 */
@Composable
fun IosIconTile(
    bitmap: ImageBitmap?,
    fallbackLetter: String,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float,
    size: Dp,
    modifier: Modifier = Modifier
) {
    val tintFilter = remember(iconStyle, tintColor) {
        when (iconStyle) {
            IconStyle.TINTED -> {
                // Desaturate icon and blend with user's chosen Liquid Glass tint color
                val sat = ColorMatrix().apply { setToSaturation(0.15f) }
                val r = tintColor.red
                val g = tintColor.green
                val b = tintColor.blue
                val scale = ColorMatrix(
                    floatArrayOf(
                        r * 0.85f + 0.25f, 0f, 0f, 0f, 12f,
                        0f, g * 0.85f + 0.25f, 0f, 0f, 12f,
                        0f, 0f, b * 0.85f + 0.25f, 0f, 12f,
                        0f, 0f, 0f, 0.92f, 0f
                    )
                )
                sat.timesAssign(scale)
                ColorFilter.colorMatrix(sat)
            }
            IconStyle.DARK -> {
                val dim = ColorMatrix(
                    floatArrayOf(
                        0.88f, 0f, 0f, 0f, -8f,
                        0f, 0.88f, 0f, 0f, -8f,
                        0f, 0f, 0.88f, 0f, -8f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                ColorFilter.colorMatrix(dim)
            }
            IconStyle.LIQUID_GLASS -> {
                // Crisp luminous contrast boost inside crystalline glass
                val glassMatrix = ColorMatrix(
                    floatArrayOf(
                        1.04f, 0f, 0f, 0f, 6f,
                        0f, 1.04f, 0f, 0f, 6f,
                        0f, 0f, 1.04f, 0f, 6f,
                        0f, 0f, 0f, 0.86f, 0f
                    )
                )
                ColorFilter.colorMatrix(glassMatrix)
            }
            IconStyle.CLASSIC -> null
        }
    }

    val tileBackground = when (iconStyle) {
        IconStyle.LIQUID_GLASS -> Color(0xFF1A2030).copy(alpha = 0.22f + glassIntensity * 0.14f)
        IconStyle.DARK -> GlassPalette.DarkTileBg
        IconStyle.TINTED -> tintColor.copy(alpha = 0.28f)
        IconStyle.CLASSIC -> Color(0x33FFFFFF)
    }

    val borderBrush = remember(iconStyle, tintColor, glassIntensity) {
        when (iconStyle) {
            IconStyle.LIQUID_GLASS -> Brush.linearGradient(
                0.0f to Color.White.copy(alpha = 0.72f),
                0.45f to Color.White.copy(alpha = 0.16f),
                1.0f to Color.White.copy(alpha = 0.42f)
            )
            IconStyle.TINTED -> Brush.linearGradient(
                0.0f to tintColor.copy(alpha = 0.85f),
                0.5f to Color.White.copy(alpha = 0.22f),
                1.0f to tintColor.copy(alpha = 0.55f)
            )
            IconStyle.DARK -> Brush.linearGradient(
                0.0f to Color.White.copy(alpha = 0.26f),
                1.0f to Color.White.copy(alpha = 0.08f)
            )
            IconStyle.CLASSIC -> Brush.linearGradient(
                0.0f to Color.White.copy(alpha = 0.30f),
                1.0f to Color.Transparent
            )
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .shadow(
                elevation = if (iconStyle == IconStyle.LIQUID_GLASS) 8.dp else 5.dp,
                shape = DefaultSquircleShape,
                ambientColor = Color.Black.copy(alpha = 0.35f),
                spotColor = Color.Black.copy(alpha = 0.45f)
            )
            .clip(DefaultSquircleShape)
            .background(tileBackground)
            .drawWithCache {
                val gloss = Brush.verticalGradient(
                    0.0f to Color.White.copy(
                        alpha = when (iconStyle) {
                            IconStyle.LIQUID_GLASS -> 0.32f
                            IconStyle.TINTED -> 0.24f
                            IconStyle.DARK -> 0.10f
                            IconStyle.CLASSIC -> 0.14f
                        }
                    ),
                    0.46f to Color.White.copy(alpha = 0.02f),
                    1.0f to Color.Black.copy(alpha = 0.08f)
                )
                onDrawWithContent {
                    drawContent()
                    drawRect(brush = gloss)
                }
            }
            .border(
                width = if (iconStyle == IconStyle.LIQUID_GLASS) 1.15.dp else 0.75.dp,
                brush = borderBrush,
                shape = DefaultSquircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            val insetPadding = when (iconStyle) {
                IconStyle.DARK -> size * 0.09f
                IconStyle.LIQUID_GLASS -> size * 0.05f
                else -> 0.dp
            }
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                colorFilter = tintFilter,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(insetPadding)
                    .clip(DefaultSquircleShape)
            )
        } else {
            Text(
                text = fallbackLetter,
                color = Color.White,
                fontSize = (size.value * 0.36f).sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
