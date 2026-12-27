package com.glassos.launcher.ui.theme

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.glassos.launcher.system.LocalWallpaperEnv
import kotlin.math.roundToInt

/**
 * Tuned spring curves matching iOS 26 system animations for 120Hz Pixel displays.
 */
object IosMotion {
    fun <T> snappy(): SpringSpec<T> = spring(
        dampingRatio = 0.84f,
        stiffness = 460f
    )

    fun <T> fluid(): SpringSpec<T> = spring(
        dampingRatio = 0.82f,
        stiffness = 340f
    )

    fun <T> tapBounce(): SpringSpec<T> = spring(
        dampingRatio = 0.66f,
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
    val DarkTileBg = Color(0xFF1C1C1E)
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
 * Continuous-curvature Apple squircle shape (superellipse cubic Bezier).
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

val DefaultSquircleShape = IosSquircleShape(0.225f)
val FolderSquircleShape = IosSquircleShape(0.245f)

/**
 * Android 13+ (Pixel) AGSL Optical Liquid Glass Shader:
 * - Harmonizes organically with live WallpaperColors (primary / secondary / tertiary).
 * - Renders curved-lens Fresnel rim refraction + subtle top meniscus highlight.
 * - Adds ultra-fine procedural optical frost grain to eliminate flat 8-bit gradient banding.
 */
private const val LIQUID_GLASS_AGSL = """
uniform float2 uSize;
uniform half4 uPrimary;
uniform half4 uSecondary;
uniform half4 uTint;
uniform float uIntensity;
uniform float uDarkMode;
uniform float uHasRealBlur;

float hash12(float2 p) {
    float3 p3 = fract(float3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uSize, float2(1.0));

    // Smooth ambient environmental light refraction from user's live wallpaper palette
    float wave = 0.5 + 0.5 * sin(uv.x * 3.14159 - 0.6 + uv.y * 1.4);
    half3 ambient = mix(uPrimary.rgb, uSecondary.rgb, half(wave));
    half3 neutralDark = half3(0.085, 0.098, 0.135);
    half3 neutralLight = half3(0.92, 0.94, 0.98);

    // Base frosted crystal tint
    half3 baseCol = mix(
        mix(neutralDark, ambient, half(0.42)),
        mix(neutralLight, ambient, half(0.22)),
        half(1.0 - uDarkMode)
    );
    baseCol = mix(baseCol, uTint.rgb, half(0.10 * uIntensity));

    // Curved optical lens top specular & subtle bottom bounce refraction
    float topFresnel = pow(clamp(1.0 - uv.y * 1.75, 0.0, 1.0), 2.4);
    float sideEdge = pow(clamp(abs(uv.x - 0.5) * 2.0, 0.0, 1.0), 3.6);
    float bottomBounce = pow(clamp((uv.y - 0.65) / 0.35, 0.0, 1.0), 2.2) * 0.18;
    float sheen = topFresnel * 0.24 + sideEdge * 0.06 + bottomBounce;

    // Fine frosted crystal micro-grain (kills cheap flat Android gradient banding!)
    float grain = (hash12(floor(fragCoord)) - 0.5) * 0.028;

    half3 finalRgb = clamp(baseCol + half3(sheen + grain), half3(0.0), half3(1.0));

    // When real blurred wallpaper is already painted behind, stay crystal-translucent over it;
    // otherwise provide rich frosted density harmonized with WallpaperColors.
    float baseAlpha = uHasRealBlur > 0.5
        ? mix(0.22, 0.44, uIntensity) + uDarkMode * 0.18
        : mix(0.32, 0.56, uIntensity) + uDarkMode * 0.22;
    float alpha = clamp(baseAlpha + topFresnel * 0.10, 0.16, 0.88);
    return half4(finalRgb * alpha, alpha);
}
"""

/**
 * Studio-grade iOS 26 Liquid Glass surface modifier:
 * - Draws REAL cropped pre-blurred vibrant wallpaper directly behind its exact screen rect when available.
 * - Layers Android 13+ AGSL Optical Liquid Glass shader (WallpaperColors vibrancy + Fresnel lens + frost grain).
 * - Finishes with a razor-thin 0.65dp multi-stop optical specular rim (never a thick cartoonish border!).
 */
fun Modifier.liquidGlass(
    shape: Shape = RoundedCornerShape(28.dp),
    intensity: Float = 0.55f,
    tint: Color = Color.White,
    darkBackdrop: Boolean = false,
    elevation: Dp = 0.dp
): Modifier = composed {
    val env = LocalWallpaperEnv.current
    val density = LocalDensity.current
    val config = LocalConfiguration.current
    val screenW = with(density) { config.screenWidthDp.dp.toPx() }.coerceAtLeast(1f)
    val screenH = with(density) { config.screenHeightDp.dp.toPx() }.coerceAtLeast(1f)
    var rootBounds by remember { mutableStateOf<Rect?>(null) }

    val clamped = intensity.coerceIn(0.15f, 1.0f)
    val isDarkMaterial = darkBackdrop || !env.isLightWallpaper
    val hasRealBlur = env.blurredBackdrop != null

    val agslShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(LIQUID_GLASS_AGSL) }.getOrNull()
        } else null
    }

    val rimTopAlpha = if (isDarkMaterial) 0.44f + clamped * 0.18f else 0.72f
    val rimMidAlpha = 0.08f
    val rimBottomAlpha = if (isDarkMaterial) 0.18f + clamped * 0.10f else 0.34f

    this
        .onGloballyPositioned { coords ->
            if (hasRealBlur) {
                rootBounds = coords.boundsInRoot()
            }
        }
        .then(
            if (elevation > 0.dp) {
                Modifier.shadow(
                    elevation = elevation,
                    shape = shape,
                    ambientColor = Color.Black.copy(alpha = 0.24f),
                    spotColor = Color.Black.copy(alpha = 0.32f)
                )
            } else Modifier
        )
        .clip(shape)
        .drawWithCache {
            val shaderBrush = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && agslShader != null) {
                agslShader.setFloatUniform("uSize", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
                agslShader.setFloatUniform(
                    "uPrimary",
                    env.primary.red, env.primary.green, env.primary.blue, 1f
                )
                agslShader.setFloatUniform(
                    "uSecondary",
                    env.secondary.red, env.secondary.green, env.secondary.blue, 1f
                )
                agslShader.setFloatUniform("uTint", tint.red, tint.green, tint.blue, 1f)
                agslShader.setFloatUniform("uIntensity", clamped)
                agslShader.setFloatUniform("uDarkMode", if (isDarkMaterial) 1f else 0f)
                agslShader.setFloatUniform("uHasRealBlur", if (hasRealBlur) 1f else 0f)
                ShaderBrush(agslShader)
            } else null

            val fallbackBrush = if (shaderBrush == null) {
                val baseFillAlpha = if (darkBackdrop) 0.50f + (clamped * 0.22f) else 0.22f + (clamped * 0.16f)
                val baseColor = if (isDarkMaterial) Color(0xFF141824) else Color(0xFFEAF0FA)
                Brush.verticalGradient(
                    0.0f to tint.copy(alpha = 0.22f + clamped * 0.14f),
                    0.4f to baseColor.copy(alpha = baseFillAlpha),
                    1.0f to baseColor.copy(alpha = (baseFillAlpha + 0.08f).coerceAtMost(0.86f))
                )
            } else null

            onDrawBehind {
                // 1. Real cropped blurred vibrant wallpaper behind this exact card on screen!
                val backdrop = env.blurredBackdrop
                val b = rootBounds
                if (backdrop != null && b != null && b.width > 1f && b.height > 1f) {
                    val bmpW = backdrop.width.toFloat()
                    val bmpH = backdrop.height.toFloat()
                    val srcL = ((b.left / screenW).coerceIn(0f, 0.99f) * bmpW).roundToInt()
                    val srcT = ((b.top / screenH).coerceIn(0f, 0.99f) * bmpH).roundToInt()
                    val srcR = ((b.right / screenW).coerceIn(0.01f, 1f) * bmpW).roundToInt().coerceAtLeast(srcL + 1)
                    val srcB = ((b.bottom / screenH).coerceIn(0.01f, 1f) * bmpH).roundToInt().coerceAtLeast(srcT + 1)
                    drawImage(
                        image = backdrop,
                        srcOffset = IntOffset(srcL, srcT),
                        srcSize = IntSize((srcR - srcL).coerceAtMost(backdrop.width - srcL), (srcB - srcT).coerceAtMost(backdrop.height - srcT)),
                        dstOffset = IntOffset.Zero,
                        dstSize = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1)),
                        alpha = 0.92f
                    )
                }

                // 2. Optical AGSL Liquid Glass refraction + frost micro-grain
                if (shaderBrush != null) {
                    drawRect(brush = shaderBrush)
                } else if (fallbackBrush != null) {
                    drawRect(brush = fallbackBrush)
                }
            }
        }
        .border(
            width = 0.65.dp,
            brush = Brush.linearGradient(
                0.0f to Color.White.copy(alpha = rimTopAlpha),
                0.38f to Color.White.copy(alpha = rimMidAlpha),
                0.76f to tint.copy(alpha = rimMidAlpha * 1.4f),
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
