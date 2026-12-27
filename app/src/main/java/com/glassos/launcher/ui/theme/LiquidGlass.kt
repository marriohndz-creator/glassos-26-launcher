package com.glassos.launcher.ui.theme

import android.graphics.RuntimeShader
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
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
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.glassos.launcher.system.LocalWallpaperEnv
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sqrt

/**
 * Tuned spring curves matching authentic iOS 26 Liquid Glass physics (calibrated for 120Hz Pixel):
 * Converts Apple (response, dampingFraction) -> Compose (stiffness = (2pi/response)^2, dampingRatio).
 */
object IosMotion {
    private fun <T> fromApple(response: Float, dampingFraction: Float): SpringSpec<T> {
        val omega = (2.0 * PI / response).toFloat()
        return spring(
            dampingRatio = dampingFraction,
            stiffness = omega * omega
        )
    }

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

    /** Finger down: quick swell with virtually no overshoot (0.22s, 0.86). */
    fun <T> liquidPress(): SpringSpec<T> = fromApple(0.22f, 0.86f)

    /** Finger up: organic Liquid Glass jelly wobble settle (0.42s, 0.50). */
    fun <T> liquidRelease(): SpringSpec<T> = fromApple(0.42f, 0.50f)

    /** Following finger during drag with surface tension (0.20s, 0.82). */
    fun <T> liquidFollow(): SpringSpec<T> = fromApple(0.20f, 0.82f)

    /** Lens inflating out of a selection pill / switch knob (0.26s, 0.78). */
    fun <T> lensLift(): SpringSpec<T> = fromApple(0.26f, 0.78f)

    /** Lens deflating back into resting pill with visible liquid wobble (0.45s, 0.46). */
    fun <T> lensSettle(): SpringSpec<T> = fromApple(0.45f, 0.46f)

    /** Sliding into a snapped slot after drag release (0.36s, 0.72). */
    fun <T> lensSnap(): SpringSpec<T> = fromApple(0.36f, 0.72f)

    /** Velocity-driven elastic droplet stretch (0.30s, 0.34). */
    fun <T> liquidJelly(): SpringSpec<T> = fromApple(0.30f, 0.34f)

    /** iOS-style rubber-banding resistance curve for overscroll & droplet stretch. */
    fun rubberband(offset: Float, dimension: Float, constant: Float = 0.55f): Float {
        if (dimension <= 0.001f) return 0f
        val x = abs(offset)
        return sign(offset) * (1f - 1f / ((x * constant) / dimension + 1f)) * dimension
    }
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
class IosSquircleShape(val cornerFraction: Float = 0.225f) : Shape {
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
 * Authentic iOS 26 GPU Optical Refraction Shader (Android 13+ AGSL):
 * - Ray-traces Snell's law (IOR = 1.5) through a convex squircle bevel h(t) = (1 - (1 - t)^4)^(1/4).
 * - Physically bends the live wallpaper pixels (uRefract) inward along the curved rim.
 * - Splits R / G / B channels along the bevel for genuine optical chromatic aberration.
 * - Blends refracted rim with frosted interior (uFrosted), contrast evening (0.8),
 *   and renders a calibrated 45-degree dual-corner specular hairline (direct + internal bounce).
 */
private const val LIQUID_GLASS_REFRACT_AGSL = """
uniform shader uRefract;
uniform shader uFrosted;
uniform float2 uSize;
uniform float4 uRect;
uniform float2 uScreen;
uniform float2 uRefractDim;
uniform float2 uFrostedDim;
uniform float uRadius;
uniform float uBezel;
uniform float uThickness;
uniform float uDispersion;
uniform float uSmoked;
uniform float uIsLightBg;
uniform float uIntensity;
uniform half4 uTint;

float hash12(float2 p) {
    float3 p3 = fract(float3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

half4 main(float2 fragCoord) {
    float2 halfSize = uSize * 0.5;
    float2 p = fragCoord - halfSize;
    float r = clamp(uRadius, 1.0, min(halfSize.x, halfSize.y));

    // Signed distance to rounded rect (d > 0 inside, measured inward from edge)
    float2 q = abs(p) - (halfSize - float2(r));
    float2 o = max(q, float2(0.0));
    float oLen = length(o);
    float d = r - (oLen + min(max(q.x, q.y), 0.0));

    // Outward unit normal n
    float sx = p.x < 0.0 ? -1.0 : 1.0;
    float sy = p.y < 0.0 ? -1.0 : 1.0;
    float2 n;
    if (oLen > 0.0001) {
        n = (o / oLen) * float2(sx, sy);
    } else if (q.x > q.y) {
        n = float2(sx, 0.0);
    } else {
        n = float2(0.0, sy);
    }

    // Snell's-law refraction through convex squircle bevel: h(t) = (1 - (1 - t)^4)^(1/4)
    float shiftPx = 0.0;
    float rimFactor = 0.0;
    if (d >= 0.0 && d < uBezel) {
        float t = clamp(d / max(uBezel, 1.0), 0.005, 0.998);
        float inv = 1.0 - t;
        float inv3 = inv * inv * inv;
        float base = max(1.0 - inv3 * inv, 0.0002);
        float height = pow(base, 0.25);
        float slope = inv3 / max(pow(base, 0.75), 0.0002);
        float incident = atan(slope);
        float refracted = asin(clamp(sin(incident) / 1.5, -0.985, 0.985));
        shiftPx = tan(incident - refracted) * uThickness * (0.35 + 0.65 * height);
        rimFactor = 1.0 - t;
    }

    float2 screenPos = uRect.xy + fragCoord;
    float2 toRefract = uRefractDim / max(uScreen, float2(1.0));
    float2 toFrosted = uFrostedDim / max(uScreen, float2(1.0));

    // Sample R, G, B at slightly different refracted offsets along the bevel (real optical dispersion!)
    float chrom = uDispersion * 0.16;
    float2 posR = clamp((screenPos - n * (shiftPx * (1.0 + chrom))) * toRefract, float2(0.5), uRefractDim - float2(0.5));
    float2 posG = clamp((screenPos - n * shiftPx) * toRefract, float2(0.5), uRefractDim - float2(0.5));
    float2 posB = clamp((screenPos - n * (shiftPx * (1.0 - chrom))) * toRefract, float2(0.5), uRefractDim - float2(0.5));

    half3 refCol = half3(
        uRefract.eval(posR).r,
        uRefract.eval(posG).g,
        uRefract.eval(posB).b
    );

    float2 frostPos = clamp((screenPos - n * (shiftPx * 0.35)) * toFrosted, float2(0.5), uFrostedDim - float2(0.5));
    half3 frostCol = uFrosted.eval(frostPos).rgb;

    // Clear crystal keeps crisp Snell bending at the rim & airy vibrancy in center;
    // smoked sheets lean more into deep frosted diffusion for crisp text legibility.
    float frostWeight = mix(
        mix(0.32, 0.64, uIntensity) * (1.0 - rimFactor * 0.72),
        mix(0.72, 0.90, uIntensity) * (1.0 - rimFactor * 0.40),
        uSmoked
    );
    half3 bg = mix(refCol, frostCol, half(clamp(frostWeight, 0.0, 1.0)));

    // Optical contrast evening (--lg-even: 0.80) so bright highlights soften and blacks lift gracefully
    bg = mix(half3(0.5), bg, half(0.84));
    // Brightness calibration (luminous lift on clear crystal, controlled depth on smoked sheets)
    bg = bg * half(mix(1.08, 0.72, uSmoked));

    // Glass body wash + subtle user tint
    half3 clearWash = mix(half3(0.95, 0.97, 1.0), uTint.rgb, half(0.14));
    half3 smokedWash = mix(half3(0.10, 0.12, 0.17), uTint.rgb, half(0.08));
    float clearFillAmt = mix(0.14, 0.30, uIntensity) * mix(1.0, 1.32, uIsLightBg);
    float smokedFillAmt = mix(0.46, 0.64, uIntensity);
    half3 body = mix(bg, mix(clearWash, smokedWash, half(uSmoked)), half(mix(clearFillAmt, smokedFillAmt, uSmoked)));

    // Calibrated 45-degree dual-corner specular hairline (upper-left direct + lower-right internal reflection)
    float facing = -(n.x + n.y) * 0.70710678;
    float rimLight = 0.22 + 0.78 * pow(abs(facing), 2.2) * (facing > 0.0 ? 1.0 : 0.64);
    float hair = max(1.35, min(uSize.x, uSize.y) * 0.011);
    float rimLine = exp(-pow((d - hair) / hair, 2.0));
    float innerSheen = exp(-pow(d / max(uBezel * 0.55, 1.0), 2.0)) * 0.18;
    float rimOpacity = mix(0.92, 0.56, uSmoked);
    float spec = clamp((rimLine * 0.88 + innerSheen) * rimLight * rimOpacity, 0.0, 1.0);

    // Subtle micro-grain for physical optical glass tactility
    float grain = (hash12(floor(fragCoord)) - 0.5) * 0.016;
    half3 finalRgb = clamp(body + half3(spec * 0.72 + grain), half3(0.0), half3(1.0));
    return half4(finalRgb, 1.0);
}
"""

/**
 * Fallback AGSL Optical Shader when running over a restricted Android system wallpaper
 * (still computes true Snell convex squircle bevel + RGB dispersion + 45-degree dual-corner specular rim
 * over a live 3-color wallpaper ambient wave field).
 */
private const val LIQUID_GLASS_AMBIENT_AGSL = """
uniform float2 uSize;
uniform float uRadius;
uniform float uBezel;
uniform float uThickness;
uniform half4 uPrimary;
uniform half4 uSecondary;
uniform half4 uTertiary;
uniform half4 uTint;
uniform float uIntensity;
uniform float uSmoked;

float hash12(float2 p) {
    float3 p3 = fract(float3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

half3 ambientField(float2 uv) {
    float w1 = 0.5 + 0.5 * sin(uv.x * 3.14159 - 0.4 + uv.y * 1.35);
    float w2 = 0.5 + 0.5 * cos(uv.y * 2.6 - uv.x * 1.1);
    half3 c = mix(uPrimary.rgb, uSecondary.rgb, half(w1));
    return mix(c, uTertiary.rgb, half(w2 * 0.35));
}

half4 main(float2 fragCoord) {
    float2 halfSize = uSize * 0.5;
    float2 p = fragCoord - halfSize;
    float r = clamp(uRadius, 1.0, min(halfSize.x, halfSize.y));

    float2 q = abs(p) - (halfSize - float2(r));
    float2 o = max(q, float2(0.0));
    float oLen = length(o);
    float d = r - (oLen + min(max(q.x, q.y), 0.0));

    float sx = p.x < 0.0 ? -1.0 : 1.0;
    float sy = p.y < 0.0 ? -1.0 : 1.0;
    float2 n;
    if (oLen > 0.0001) {
        n = (o / oLen) * float2(sx, sy);
    } else if (q.x > q.y) {
        n = float2(sx, 0.0);
    } else {
        n = float2(0.0, sy);
    }

    float shiftPx = 0.0;
    if (d >= 0.0 && d < uBezel) {
        float t = clamp(d / max(uBezel, 1.0), 0.005, 0.998);
        float inv = 1.0 - t;
        float inv3 = inv * inv * inv;
        float base = max(1.0 - inv3 * inv, 0.0002);
        float height = pow(base, 0.25);
        float slope = inv3 / max(pow(base, 0.75), 0.0002);
        float incident = atan(slope);
        float refracted = asin(clamp(sin(incident) / 1.5, -0.985, 0.985));
        shiftPx = tan(incident - refracted) * uThickness * (0.35 + 0.65 * height);
    }

    float2 invSize = 1.0 / max(uSize, float2(1.0));
    float2 uvG = (fragCoord - n * shiftPx) * invSize;
    float2 uvR = (fragCoord - n * (shiftPx * 1.18)) * invSize;
    float2 uvB = (fragCoord - n * (shiftPx * 0.82)) * invSize;
    half3 envCol = half3(ambientField(uvR).r, ambientField(uvG).g, ambientField(uvB).b);

    half3 crystalBase = mix(half3(0.95, 0.97, 1.0), envCol, half(0.28));
    half3 smokedBase = mix(half3(0.11, 0.13, 0.18), envCol, half(0.26));
    half3 baseCol = mix(crystalBase, smokedBase, half(uSmoked));
    baseCol = mix(baseCol, uTint.rgb, half(0.09 * uIntensity));

    // Exact 45-degree dual-corner specular hairline
    float facing = -(n.x + n.y) * 0.70710678;
    float rimLight = 0.22 + 0.78 * pow(abs(facing), 2.2) * (facing > 0.0 ? 1.0 : 0.64);
    float hair = max(1.35, min(uSize.x, uSize.y) * 0.011);
    float rimLine = exp(-pow((d - hair) / hair, 2.0));
    float innerSheen = exp(-pow(d / max(uBezel * 0.55, 1.0), 2.0)) * 0.18;
    float spec = clamp((rimLine * 0.86 + innerSheen) * rimLight * mix(0.95, 0.55, uSmoked), 0.0, 1.0);

    float grain = (hash12(floor(fragCoord)) - 0.5) * 0.020;
    half3 finalRgb = clamp(baseCol + half3(spec * 0.68 + grain), half3(0.0), half3(1.0));

    float clearAlpha = mix(0.22, 0.40, uIntensity);
    float sheetAlpha = mix(0.66, 0.82, uIntensity);
    float alpha = clamp(mix(clearAlpha, sheetAlpha, uSmoked) + spec * 0.24, 0.20, 0.88);
    return half4(finalRgb * alpha, alpha);
}
"""

private fun resolveCornerRadiusPx(shape: Shape, size: Size, density: Density): Float {
    val maxR = minOf(size.width, size.height) * 0.5f
    return when (shape) {
        is CornerBasedShape -> shape.topStart.toPx(size, density).coerceIn(1f, maxR)
        is IosSquircleShape -> (minOf(size.width, size.height) * shape.cornerFraction * 1.15f).coerceIn(1f, maxR)
        else -> (24f * density.density).coerceIn(1f, maxR)
    }
}

/**
 * Authentic 2026 Liquid Glass surface powered by real-time Snell's-law AGSL refraction:
 * - Bends the live wallpaper pixels through a convex squircle bevel (IOR 1.5) with real RGB chromatic split.
 * - Renders calibrated 45-degree dual-corner specular rim + dual microscopic 0.5dp contour + soft contact shadow.
 * - Uses airy luminous crystal for Dock, Folders, Widgets, Search Pill & controls (`darkBackdrop = false`)
 *   and refined smoked obsidian glass for text-heavy menus & sheets (`darkBackdrop = true`).
 */
fun Modifier.liquidGlass(
    shape: Shape = RoundedCornerShape(28.dp),
    intensity: Float = 0.58f,
    tint: Color = Color.White,
    darkBackdrop: Boolean = false,
    elevation: Dp = 0.dp,
    bezelScale: Float = 1f
): Modifier = composed {
    val env = LocalWallpaperEnv.current
    val density = LocalDensity.current
    val config = LocalConfiguration.current
    val screenW = with(density) { config.screenWidthDp.dp.toPx() }.coerceAtLeast(1f)
    val screenH = with(density) { config.screenHeightDp.dp.toPx() }.coerceAtLeast(1f)
    var rootBounds by remember { mutableStateOf<Rect?>(null) }

    val clamped = intensity.coerceIn(0.15f, 1.0f)
    val pack = env.shaderPack

    val refractAgsl = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(LIQUID_GLASS_REFRACT_AGSL) }.getOrNull()
        } else null
    }
    val ambientAgsl = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(LIQUID_GLASS_AMBIENT_AGSL) }.getOrNull()
        } else null
    }

    val outerContourColor = if (darkBackdrop) {
        Color.Black.copy(alpha = 0.22f)
    } else {
        Color(0xFF141E32).copy(alpha = 0.10f)
    }
    val innerEdgeTop = if (darkBackdrop) 0.34f else 0.72f
    val innerEdgeBot = if (darkBackdrop) 0.16f else 0.42f

    this
        .onGloballyPositioned { coords ->
            if (pack != null || env.blurredBackdrop != null) {
                val next = coords.boundsInRoot()
                val prev = rootBounds
                if (prev == null ||
                    abs(prev.left - next.left) > 0.5f ||
                    abs(prev.top - next.top) > 0.5f ||
                    abs(prev.width - next.width) > 0.5f ||
                    abs(prev.height - next.height) > 0.5f
                ) {
                    rootBounds = next
                }
            }
        }
        .then(
            if (elevation > 0.dp) {
                Modifier.shadow(
                    elevation = elevation,
                    shape = shape,
                    ambientColor = Color.Black.copy(alpha = if (darkBackdrop) 0.22f else 0.12f),
                    spotColor = Color.Black.copy(alpha = if (darkBackdrop) 0.28f else 0.16f)
                )
            } else Modifier
        )
        .border(width = 0.5.dp, color = outerContourColor, shape = shape)
        .clip(shape)
        .drawWithCache {
            val w = size.width.coerceAtLeast(1f)
            val h = size.height.coerceAtLeast(1f)
            val cornerPx = resolveCornerRadiusPx(shape, size, density)
            val minDim = minOf(w, h)
            val bezelPx = (minDim * 0.22f * bezelScale).coerceIn(10f * density.density, 34f * density.density)
            val thicknessPx = (bezelPx * (0.42f + clamped * 0.45f)).coerceIn(8f, 38f)
            val b = rootBounds

            val shaderBrush: ShaderBrush? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (pack != null && b != null && refractAgsl != null) {
                    refractAgsl.setInputShader("uRefract", pack.refractShader)
                    refractAgsl.setInputShader("uFrosted", pack.frostedShader)
                    refractAgsl.setFloatUniform("uSize", w, h)
                    refractAgsl.setFloatUniform("uRect", b.left, b.top, b.right, b.bottom)
                    refractAgsl.setFloatUniform("uScreen", screenW, screenH)
                    refractAgsl.setFloatUniform("uRefractDim", pack.refractWidth, pack.refractHeight)
                    refractAgsl.setFloatUniform("uFrostedDim", pack.frostedWidth, pack.frostedHeight)
                    refractAgsl.setFloatUniform("uRadius", cornerPx)
                    refractAgsl.setFloatUniform("uBezel", bezelPx)
                    refractAgsl.setFloatUniform("uThickness", thicknessPx)
                    refractAgsl.setFloatUniform("uDispersion", if (darkBackdrop) 0.35f else 0.92f)
                    refractAgsl.setFloatUniform("uSmoked", if (darkBackdrop) 1f else 0f)
                    refractAgsl.setFloatUniform("uIsLightBg", if (env.isLightWallpaper) 1f else 0f)
                    refractAgsl.setFloatUniform("uIntensity", clamped)
                    refractAgsl.setFloatUniform("uTint", tint.red, tint.green, tint.blue, 1f)
                    ShaderBrush(refractAgsl)
                } else if (ambientAgsl != null) {
                    ambientAgsl.setFloatUniform("uSize", w, h)
                    ambientAgsl.setFloatUniform("uRadius", cornerPx)
                    ambientAgsl.setFloatUniform("uBezel", bezelPx)
                    ambientAgsl.setFloatUniform("uThickness", thicknessPx)
                    ambientAgsl.setFloatUniform("uPrimary", env.primary.red, env.primary.green, env.primary.blue, 1f)
                    ambientAgsl.setFloatUniform("uSecondary", env.secondary.red, env.secondary.green, env.secondary.blue, 1f)
                    ambientAgsl.setFloatUniform("uTertiary", env.tertiary.red, env.tertiary.green, env.tertiary.blue, 1f)
                    ambientAgsl.setFloatUniform("uTint", tint.red, tint.green, tint.blue, 1f)
                    ambientAgsl.setFloatUniform("uIntensity", clamped)
                    ambientAgsl.setFloatUniform("uSmoked", if (darkBackdrop) 1f else 0f)
                    ShaderBrush(ambientAgsl)
                } else null
            } else null

            val fallbackBrush = if (shaderBrush == null) {
                if (darkBackdrop) {
                    Brush.verticalGradient(
                        0.0f to Color(0xCC222836),
                        1.0f to Color(0xD8141822)
                    )
                } else {
                    Brush.verticalGradient(
                        0.0f to Color.White.copy(alpha = 0.36f + clamped * 0.12f),
                        0.5f to Color.White.copy(alpha = 0.22f + clamped * 0.10f),
                        1.0f to Color.White.copy(alpha = 0.30f + clamped * 0.10f)
                    )
                }
            } else null

            val drawFallbackImage = shaderBrush == null || pack == null || b == null

            onDrawBehind {
                if (drawFallbackImage) {
                    val backdrop = env.blurredBackdrop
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
                }

                if (shaderBrush != null) {
                    drawRect(brush = shaderBrush)
                } else if (fallbackBrush != null) {
                    drawRect(brush = fallbackBrush)
                }
            }
        }
        // Subtle 45-degree diagonal inner optical bevel hairline
        .border(
            width = 0.65.dp,
            brush = Brush.linearGradient(
                0.0f to Color.White.copy(alpha = innerEdgeTop),
                0.42f to Color.White.copy(alpha = 0.08f),
                0.68f to Color.White.copy(alpha = 0.10f),
                1.0f to Color.White.copy(alpha = innerEdgeBot)
            ),
            shape = shape
        )
}

/**
 * Authentic iOS 26 Liquid Glass tactile jelly physics (`press.ts` port):
 * - Swells under the finger proportionally to size (small circles ~12%, wide pills ~5.5%).
 * - Leans & stretches anisotropically toward a drag like a liquid droplet held by surface tension.
 * - Lights up with a radial light bloom right under the finger (80ms in, 360ms out).
 * - Settles on release with the signature iOS 26 jelly wobble (`IosMotion.liquidRelease()`).
 */
fun Modifier.liquidPress(
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(20.dp),
    grow: Float? = null,
    leanPx: Float = 8f,
    stretch: Float = 0.16f,
    shimmer: Boolean = true,
    haptic: Boolean = true,
    onClick: (() -> Unit)? = null
): Modifier = composed {
    if (!enabled) return@composed this

    val scope = rememberCoroutineScope()
    val view = LocalView.current

    val sx = remember { Animatable(1f) }
    val sy = remember { Animatable(1f) }
    val tx = remember { Animatable(0f) }
    val ty = remember { Animatable(0f) }
    val glowAlpha = remember { Animatable(0f) }
    var touchCenter by remember { mutableStateOf(Offset.Unspecified) }

    this
        .graphicsLayer {
            scaleX = sx.value
            scaleY = sy.value
            translationX = tx.value
            translationY = ty.value
        }
        .drawWithContent {
            drawContent()
            val g = glowAlpha.value
            if (shimmer && g > 0.005f) {
                val center = if (touchCenter != Offset.Unspecified) touchCenter else Offset(size.width * 0.5f, size.height * 0.5f)
                val radius = maxOf(size.width, size.height) * 0.85f
                val outline = shape.createOutline(size, layoutDirection, this)
                val path = Path().apply {
                    when (outline) {
                        is Outline.Rectangle -> addRect(outline.rect)
                        is Outline.Rounded -> addRoundRect(outline.roundRect)
                        is Outline.Generic -> addPath(outline.path)
                    }
                }
                clipPath(path) {
                    drawRect(
                        brush = Brush.radialGradient(
                            0.0f to Color.White.copy(alpha = 0.34f * g),
                            0.65f to Color.White.copy(alpha = 0.09f * g),
                            1.0f to Color.Transparent,
                            center = center,
                            radius = radius.coerceAtLeast(1f)
                        )
                    )
                }
            }
        }
        .pointerInput(enabled, grow, leanPx, stretch, haptic, onClick) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val w = size.width.toFloat().coerceAtLeast(1f)
                val h = size.height.toFloat().coerceAtLeast(1f)
                val naturalGrow = (24f / sqrt(w * h)).coerceIn(0.045f, 0.14f)
                val base = 1f + (grow ?: naturalGrow)

                touchCenter = down.position
                scope.launch { sx.animateTo(base, IosMotion.liquidPress()) }
                scope.launch { sy.animateTo(base, IosMotion.liquidPress()) }
                scope.launch { glowAlpha.animateTo(1f, tween(80)) }

                val startPos = down.position
                var cancelled = false
                var movedFar = false

                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        if (change.isConsumed) cancelled = true
                        break
                    }
                    touchCenter = change.position
                    val dx = change.position.x - startPos.x
                    val dy = change.position.y - startPos.y
                    val dist = hypot(dx, dy)
                    if (dist > viewConfiguration.touchSlop * 2.2f) {
                        movedFar = true
                    }

                    // Surface-tension anisotropic droplet stretch (cos^2 / sin^2 blend)
                    val cx = if (dist > 0.5f) (dx / dist) * (dx / dist) else 0f
                    val cy = if (dist > 0.5f) (dy / dist) * (dy / dist) else 0f
                    val span = minOf(w * cx + h * cy, 160f)
                    val reach = IosMotion.rubberband(dist, span * stretch * 2f, 0.55f)
                    val ex = (reach * cx) / w
                    val ey = (reach * cy) / h
                    val targetTx = sign(dx) * (reach * cx * base) * 0.5f + IosMotion.rubberband(dx, leanPx, 0.4f)
                    val targetTy = sign(dy) * (reach * cy * base) * 0.5f + IosMotion.rubberband(dy, leanPx, 0.4f)

                    scope.launch { sx.animateTo(base * (1f + ex - ey * 0.35f), IosMotion.liquidFollow()) }
                    scope.launch { sy.animateTo(base * (1f + ey - ex * 0.35f), IosMotion.liquidFollow()) }
                    scope.launch { tx.animateTo(targetTx, IosMotion.liquidFollow()) }
                    scope.launch { ty.animateTo(targetTy, IosMotion.liquidFollow()) }
                }

                // Release with signature iOS 26 jelly wobble!
                scope.launch { sx.animateTo(1f, IosMotion.liquidRelease()) }
                scope.launch { sy.animateTo(1f, IosMotion.liquidRelease()) }
                scope.launch { tx.animateTo(0f, IosMotion.liquidRelease()) }
                scope.launch { ty.animateTo(0f, IosMotion.liquidRelease()) }
                scope.launch { glowAlpha.animateTo(0f, tween(360)) }

                if (!cancelled && !movedFar && onClick != null) {
                    if (haptic) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    onClick()
                }
            }
        }
}

@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(28.dp),
    intensity: Float = 0.58f,
    tint: Color = Color.White,
    darkBackdrop: Boolean = false,
    elevation: Dp = 0.dp,
    bezelScale: Float = 1f,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier.liquidGlass(
            shape = shape,
            intensity = intensity,
            tint = tint,
            darkBackdrop = darkBackdrop,
            elevation = elevation,
            bezelScale = bezelScale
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
