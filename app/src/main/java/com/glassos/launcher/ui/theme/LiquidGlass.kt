package com.glassos.launcher.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * Tuned spring curves matching iOS 26 system animations for 120Hz Pixel displays.
 */
object IosMotion {
    fun <T> snappy(): SpringSpec<T> = spring(
        dampingRatio = 0.84f,
        stiffness = 460f
    )

    fun <T> fluid(): SpringSpec<T> = spring(
        dampingRatio = 0.80f,
        stiffness = 340f
    )

    fun <T> tapBounce(): SpringSpec<T> = spring(
        dampingRatio = 0.62f,
        stiffness = 620f
    )

    fun <T> gentle(): SpringSpec<T> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 280f
    )
}

object GlassPalette {
    val AccentBlue = Color(0xFF0A84FF)
    val AccentCyan = Color(0xFF64D2FF)
    val BadgeRed = Color(0xFFFF3B30)
    val BatteryGreen = Color(0xFF30D158)
    val BatteryYellow = Color(0xFFFFD60A)
    val DarkTileBg = Color(0xE61C1C1E)
    val TextPrimary = Color.White
    val TextSecondary = Color(0xCCFFFFFF)
    val TextMuted = Color(0x99FFFFFF)

    val TintPresets: List<Long> = listOf(
        0xFF64D2FF, // iOS Sky Glass
        0xFF0A84FF, // System Blue
        0xFF5E5CE6, // Indigo
        0xFFBF5AF2, // Purple
        0xFFFF375F, // Pink/Rose
        0xFFFF9F0A, // Amber
        0xFF30D158, // Emerald
        0xFFE5E5EA  // Silver Frost
    )
}

/**
 * Continuous-curvature iOS squircle shape (superellipse cubic Bezier approximation).
 * Hardware-accelerated Path with zero per-frame allocations when size is unchanged.
 */
class IosSquircleShape(private val cornerFraction: Float = 0.225f) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val w = size.width
        val h = size.height
        val minDim = minOf(w, h)
        val r = (minDim * cornerFraction).coerceAtMost(minDim / 2f)
        // Extended smooth handle gives Apple's signature continuous curvature
        val s = (r * 1.28f).coerceAtMost(minDim / 2f)
        val c = r * 0.45f

        val path = Path().apply {
            moveTo(s, 0f)
            lineTo(w - s, 0f)
            cubicTo(w - c, 0f, w, c, w, s)
            lineTo(w, h - s)
            cubicTo(w, h - c, w - c, h, w - s, h)
            lineTo(s, h)
            cubicTo(c, h, 0f, h - c, 0f, h - s)
            lineTo(0f, s)
            cubicTo(0f, c, c, 0f, s, 0f)
            close()
        }
        return Outline.Generic(path)
    }

    override fun equals(other: Any?): Boolean =
        other is IosSquircleShape && other.cornerFraction == cornerFraction

    override fun hashCode(): Int = cornerFraction.hashCode()
}

val DefaultSquircleShape = IosSquircleShape(0.23f)
val FolderSquircleShape = IosSquircleShape(0.25f)

/**
 * iOS 26 Liquid Glass surface modifier with optical specular rim highlight,
 * translucent frosted body, and cached gradient brushes for 120Hz performance.
 */
fun Modifier.liquidGlass(
    shape: Shape = RoundedCornerShape(28.dp),
    intensity: Float = 0.55f,
    tint: Color = Color.White,
    darkBackdrop: Boolean = false,
    elevation: Dp = 0.dp
): Modifier {
    val clamped = intensity.coerceIn(0.15f, 1.0f)
    val baseFillAlpha = if (darkBackdrop) 0.42f + (clamped * 0.24f) else 0.14f + (clamped * 0.16f)
    val topHighlightAlpha = 0.24f + (clamped * 0.22f)
    val rimBrightAlpha = 0.46f + (clamped * 0.26f)
    val rimMidAlpha = 0.10f + (clamped * 0.10f)
    val rimBottomAlpha = 0.22f + (clamped * 0.14f)

    return this
        .then(
            if (elevation > 0.dp) {
                Modifier.shadow(
                    elevation = elevation,
                    shape = shape,
                    ambientColor = Color.Black.copy(alpha = 0.35f),
                    spotColor = Color.Black.copy(alpha = 0.45f)
                )
            } else Modifier
        )
        .clip(shape)
        .drawWithCache {
            val baseColor = if (darkBackdrop) Color(0xFF10131C) else Color(0xFF161A26)
            val bodyBrush = Brush.verticalGradient(
                0.0f to tint.copy(alpha = topHighlightAlpha * 0.65f),
                0.35f to baseColor.copy(alpha = baseFillAlpha),
                1.0f to baseColor.copy(alpha = (baseFillAlpha + 0.10f).coerceAtMost(0.88f))
            )
            // Soft diagonal refractive specular sheen across top-left glass edge
            val specularSheen = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = topHighlightAlpha * 0.55f),
                    Color.White.copy(alpha = 0.04f),
                    Color.Transparent
                ),
                start = Offset(0f, 0f),
                end = Offset(size.width * 0.72f, size.height * 0.68f)
            )
            onDrawBehind {
                drawRect(brush = bodyBrush)
                drawRect(brush = specularSheen)
            }
        }
        .border(
            width = 1.dp,
            brush = Brush.linearGradient(
                0.0f to Color.White.copy(alpha = rimBrightAlpha),
                0.45f to Color.White.copy(alpha = rimMidAlpha),
                0.78f to tint.copy(alpha = rimMidAlpha * 1.4f),
                1.0f to Color.White.copy(alpha = rimBottomAlpha)
            ),
            shape = shape
        )
}

@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(28.dp),
    intensity: Float = 0.55f,
    tint: Color = Color.White,
    darkBackdrop: Boolean = false,
    elevation: Dp = 0.dp,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier.liquidGlass(
            shape = shape,
            intensity = intensity,
            tint = tint,
            darkBackdrop = darkBackdrop,
            elevation = elevation
        ),
        content = content
    )
}

private val GlassColorScheme = darkColorScheme(
    primary = GlassPalette.AccentBlue,
    secondary = GlassPalette.AccentCyan,
    background = Color.Transparent,
    surface = Color(0xCC181B24),
    onPrimary = Color.White,
    onBackground = Color.White,
    onSurface = Color.White
)

@Composable
fun GlassOSTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = GlassColorScheme,
        content = content
    )
}
