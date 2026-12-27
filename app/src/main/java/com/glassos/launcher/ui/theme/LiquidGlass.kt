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
 * Authentic 2026 High-Key Apple Liquid Glass AGSL Optical Shader (Android 13+ / Pixel):
 * - Luminously clear & airy crystal transmission (NO muddy dark-gray boxes!).
 * - Subtle prismatic edge dispersion (cyan-white-violet optical caustic along curved rim).
 * - Curved-lens top meniscus highlight + fine frosted micro-grain.
 */
private const val LIQUID_GLASS_26_AGSL = """
uniform float2 uSize;
uniform half4 uPrimary;
uniform half4 uSecondary;
uniform half4 uTint;
uniform float uIntensity;
uniform float uSmokedSheet;
uniform float uHasRealBlur;

float hash12(float2 p) {
    float3 p3 = fract(float3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uSize, float2(1.0));

    // Luminous environmental glow harmonized with user's live wallpaper colors
    float wave = 0.5 + 0.5 * sin(uv.x * 3.14159 - 0.5 + uv.y * 1.25);
    half3 envGlow = mix(uPrimary.rgb, uSecondary.rgb, half(wave));
    half3 crystalBase = mix(half3(0.95, 0.97, 1.0), envGlow, half(0.24));
    half3 smokedBase = mix(half3(0.11, 0.13, 0.18), envGlow, half(0.26));

    half3 baseCol = mix(crystalBase, smokedBase, half(uSmokedSheet));
    baseCol = mix(baseCol, uTint.rgb, half(0.08 * uIntensity));

    // Curved optical lens top specular meniscus + bottom caustic bounce
    float topLens = pow(clamp(1.0 - uv.y * 1.9, 0.0, 1.0), 2.5);
    float botLens = pow(clamp((uv.y - 0.72) / 0.28, 0.0, 1.0), 2.3);
    float edgeDist = min(min(uv.x, 1.0 - uv.x), min(uv.y, 1.0 - uv.y));
    float rimZone = smoothstep(0.14, 0.0, edgeDist);

    // Subtle iOS 26 prismatic dispersion along glass edges (very refined, never loud!)
    half3 prism = half3(
        0.55 + 0.45 * sin(uv.x * 5.0 + 0.4),
        0.72 + 0.28 * sin(uv.x * 5.0 + 2.1),
        0.85 + 0.15 * sin(uv.x * 5.0 + 4.0)
    ) * half(rimZone * 0.10 * (1.0 - uSmokedSheet * 0.5));

    float grain = (hash12(floor(fragCoord)) - 0.5) * 0.022;
    half3 finalRgb = clamp(baseCol + half3(topLens * 0.22 + botLens * 0.10 + grain) + prism, half3(0.0), half3(1.0));

    // High-key airy crystal translucency (NOT opaque dark boxes!)
    float clearAlpha = uHasRealBlur > 0.5
        ? mix(0.14, 0.28, uIntensity)
        : mix(0.22, 0.40, uIntensity);
    float sheetAlpha = uHasRealBlur > 0.5
        ? mix(0.56, 0.74, uIntensity)
        : mix(0.66, 0.82, uIntensity);

    float alpha = clamp(mix(clearAlpha, sheetAlpha, uSmokedSheet) + topLens * 0.08, 0.14, 0.86);
    return half4(finalRgb * alpha, alpha);
}
"""

/**
 * Authentic 2026 High-Key iOS 26 Liquid Glass surface:
 * - Renders REAL cropped pre-blurred vibrant wallpaper behind its exact screen rect when available.
 * - Layers Android 13+ AGSL Luminous Liquid Glass shader with prismatic edge refraction + micro-grain.
 * - Uses bright, airy crystal for Dock, Folders, Widgets, Search Pill & App Library (`darkBackdrop = false`)
 *   and refined smoked obsidian glass for floating text menus & sheets (`darkBackdrop = true`).
 */
fun Modifier.liquidGlass(
    shape: Shape = RoundedCornerShape(28.dp),
    intensity: Float = 0.58f,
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
    val hasRealBlur = env.blurredBackdrop != null

    val agslShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(LIQUID_GLASS_26_AGSL) }.getOrNull()
        } else null
    }

    val rimTopAlpha = if (darkBackdrop) 0.42f else 0.78f
    val rimMidAlpha = if (darkBackdrop) 0.10f else 0.18f
    val rimBottomAlpha = if (darkBackdrop) 0.22f else 0.48f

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
                    ambientColor = Color.Black.copy(alpha = 0.18f),
                    spotColor = Color.Black.copy(alpha = 0.26f)
                )
            } else Modifier
        )
        .clip(shape)
        .drawWithCache {
            val shaderBrush = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && agslShader != null) {
                agslShader.setFloatUniform("uSize", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
                agslShader.setFloatUniform("uPrimary", env.primary.red, env.primary.green, env.primary.blue, 1f)
                agslShader.setFloatUniform("uSecondary", env.secondary.red, env.secondary.green, env.secondary.blue, 1f)
                agslShader.setFloatUniform("uTint", tint.red, tint.green, tint.blue, 1f)
                agslShader.setFloatUniform("uIntensity", clamped)
                agslShader.setFloatUniform("uSmokedSheet", if (darkBackdrop) 1f else 0f)
                agslShader.setFloatUniform("uHasRealBlur", if (hasRealBlur) 1f else 0f)
                ShaderBrush(agslShader)
            } else null

            val fallbackBrush = if (shaderBrush == null) {
                if (darkBackdrop) {
                    Brush.verticalGradient(
                        0.0f to Color(0xCC222836),
                        1.0f to Color(0xD8141822)
                    )
                } else {
                    Brush.verticalGradient(
                        0.0f to Color.White.copy(alpha = 0.34f + clamped * 0.12f),
                        0.5f to Color.White.copy(alpha = 0.20f + clamped * 0.10f),
                        1.0f to Color.White.copy(alpha = 0.28f + clamped * 0.10f)
                    )
                }
            } else null

            onDrawBehind {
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
                        srcSize = IntSize(
                            (srcR - srcL).coerceAtMost(backdrop.width - srcL),
                            (srcB - srcT).coerceAtMost(backdrop.height - srcT)
                        ),
                        dstOffset = IntOffset.Zero,
                        dstSize = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1)),
                        alpha = 0.96f
                    )
                }

                if (shaderBrush != null) {
                    drawRect(brush = shaderBrush)
                } else if (fallbackBrush != null) {
                    drawRect(brush = fallbackBrush)
                }
            }
        }
        .border(
            width = 0.75.dp,
            brush = Brush.linearGradient(
                0.0f to Color.White.copy(alpha = rimTopAlpha),
                0.35f to Color(0xFFB8EAFF).copy(alpha = rimMidAlpha * 1.4f),
                0.70f to Color.White.copy(alpha = rimMidAlpha),
                1.0f to Color.White.copy(alpha = rimBottomAlpha)
            ),
            shape = shape
        )
}

@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(28.dp),
    intensity: Float = 0.58f,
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
