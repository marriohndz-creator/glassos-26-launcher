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
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import com.glassos.launcher.system.LocalOpticalMotion
import com.glassos.launcher.system.LocalWallpaperEnv
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sqrt

/**
 * Optical material archetype:
 * - [SURFACE]: Dock, Folders, Widgets, Sheets — inward Snell bevel refraction + velvety Bokeh center.
 * - [LENS]: Search Pill, Crystal 26 Icons, Draggable Lenses — convex magnifying droplet (1.16x zoom)
 *   with rim curl, grazing Fresnel, and vivid prismatic RGB dispersion.
 */
enum class LiquidGlassKind {
    SURFACE,
    LENS
}

/**
 * Zero-recomposition Draw-phase holder linking a finger press directly into the AGSL refraction shader
 * so pressing glass physically dents its optical normal & bends light around the fingertip.
 */
@Stable
class LiquidTouchOpticalState {
    val touchPos = mutableStateOf(Offset.Unspecified)
    val touchDepth = mutableFloatStateOf(0f)
}

@Composable
fun rememberLiquidTouchOpticalState(): LiquidTouchOpticalState = remember { LiquidTouchOpticalState() }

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
 * Authentic WWDC-Grade iOS 26 GPU Optical Physics Shader v3 (Android 13+ AGSL):
 * 1. Sub-pixel Live Parallax Mapping (`uParallaxX`, `uWallScale`) -> wallpaper flows through glass at 120Hz!
 * 2. Snell's-law convex squircle bevel (IOR = 1.5) + Convex Magnifying Lens mode (`uIsLens`).
 * 3. Schlick Fresnel grazing reflectance + Total Internal Reflection (TIR opposite-edge bounce).
 * 4. 5-Tap Optical Bokeh diffusion on `uFrosted` for silky Metal-grade gradients on QHD+ Pixel displays.
 * 5. Per-element Local Luminance Adaptation -> each widget/dock self-balances over bright sky vs dark areas!
 * 6. Dynamic Pixel-Tilt Specular & Prismatic Rim (`uLightDir`, `uTilt`) -> glints glide as you tilt the phone!
 * 7. Interactive Finger Touch-Dent Refraction (`uTouchPos`, `uTouchDepth`) -> pressing dents the liquid lens!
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
uniform float uIsLens;
uniform float uIntensity;
uniform half4 uTint;
uniform float uParallaxX;
uniform float uWallScale;
uniform float2 uLightDir;
uniform float2 uTilt;
uniform float2 uTouchPos;
uniform float uTouchDepth;

float hash12(float2 p) {
    float3 p3 = fract(float3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float2 screenToWall(float2 screenPos) {
    float2 halfScr = uScreen * 0.5;
    return (screenPos - halfScr - float2(uParallaxX, 0.0)) / max(uWallScale, 1.0) + halfScr;
}

half4 main(float2 fragCoord) {
    float2 halfSize = uSize * 0.5;
    float2 p = fragCoord - halfSize;
    float r = clamp(uRadius, 1.0, min(halfSize.x, halfSize.y));

    // Exact signed distance to rounded rect (d > 0 inside) + outward unit normal n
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

    // Snell's-law refraction through convex squircle bevel: h(t) = (1 - (1 - t)^4)^(1/4), IOR = 1.5
    float shiftPx = 0.0;
    float rimFactor = 0.0;
    float fresnel = 0.04;
    if (d >= 0.0 && d < uBezel) {
        float t = clamp(d / max(uBezel, 1.0), 0.006, 0.998);
        float inv = 1.0 - t;
        float inv3 = inv * inv * inv;
        float base = max(1.0 - inv3 * inv, 0.0002);
        float height = pow(base, 0.25);
        float slope = inv3 / max(pow(base, 0.75), 0.0002);
        float incident = atan(slope);
        float refracted = asin(clamp(sin(incident) / 1.5, -0.985, 0.985));
        shiftPx = tan(incident - refracted) * uThickness * (0.35 + 0.65 * height);
        rimFactor = 1.0 - t;
        // Schlick Fresnel grazing reflection
        float cosTheta = clamp(cos(incident), 0.06, 1.0);
        fresnel = 0.04 + 0.96 * pow(1.0 - cosTheta, 5.0);
    }

    // Lens mode adds convex interior magnification (1.16x) + rim stretch/curl
    float2 lensMagOffset = uIsLens > 0.5 ? (-p * 0.14) : float2(0.0);
    float2 bevelOffset = -n * shiftPx * mix(1.0, 1.32, uIsLens);

    // Interactive Finger Touch-Dent Optical Warp (pressing physically bends surface normal!)
    float2 dentOffset = float2(0.0);
    float touchBloom = 0.0;
    if (uTouchDepth > 0.005) {
        float2 td = fragCoord - uTouchPos;
        float dist = length(td);
        float sigma = max(min(uSize.x, uSize.y) * 0.44, 34.0);
        float gauss = exp(-(dist * dist) / (2.0 * sigma * sigma));
        dentOffset = (td / max(dist, 1.0)) * (dist / sigma) * gauss * uTouchDepth * 22.0;
        touchBloom = gauss * uTouchDepth;
    }

    float2 totalOffset = bevelOffset + lensMagOffset + dentOffset;
    float2 screenPos = uRect.xy + fragCoord;
    float2 toRefract = uRefractDim / max(uScreen, float2(1.0));
    float2 toFrosted = uFrostedDim / max(uScreen, float2(1.0));

    // Real optical chromatic dispersion (R/G/B bent at slightly different IOR + subtle tilt prism shift)
    float chrom = uDispersion * mix(0.18, 0.30, uIsLens);
    float2 tiltChrom = uTilt * (rimFactor * 2.2 * uDispersion);
    float2 posR = clamp(screenToWall(screenPos + totalOffset * (1.0 + chrom) + tiltChrom) * toRefract, float2(0.5), uRefractDim - float2(0.5));
    float2 posG = clamp(screenToWall(screenPos + totalOffset) * toRefract, float2(0.5), uRefractDim - float2(0.5));
    float2 posB = clamp(screenToWall(screenPos + totalOffset * (1.0 - chrom) - tiltChrom) * toRefract, float2(0.5), uRefractDim - float2(0.5));

    half3 refCol = half3(
        uRefract.eval(posR).r,
        uRefract.eval(posG).g,
        uRefract.eval(posB).b
    );

    // Total Internal Reflection (TIR): bounce opposite-side light inside the grazing bevel
    if (fresnel > 0.10) {
        float2 tirPos = clamp(screenToWall(screenPos + n * (shiftPx * 0.70)) * toRefract, float2(0.5), uRefractDim - float2(0.5));
        half3 tirCol = uRefract.eval(tirPos).rgb;
        refCol = mix(refCol, clamp(tirCol * half(1.16), half3(0.0), half3(1.0)), half(clamp(fresnel * 0.24, 0.0, 0.26)));
    }

    // 5-Tap Optical Bokeh around frosted backdrop (eliminates box-blur banding on QHD+ Pixel!)
    float2 frostPos = clamp(screenToWall(screenPos + totalOffset * 0.32) * toFrosted, float2(0.5), uFrostedDim - float2(0.5));
    float2 bk = float2(1.9, 1.9);
    half3 frostCol = (
        uFrosted.eval(frostPos).rgb * half(0.36) +
        uFrosted.eval(clamp(frostPos + float2(bk.x, bk.y), float2(0.5), uFrostedDim - float2(0.5))).rgb * half(0.16) +
        uFrosted.eval(clamp(frostPos + float2(-bk.x, bk.y), float2(0.5), uFrostedDim - float2(0.5))).rgb * half(0.16) +
        uFrosted.eval(clamp(frostPos + float2(bk.x, -bk.y), float2(0.5), uFrostedDim - float2(0.5))).rgb * half(0.16) +
        uFrosted.eval(clamp(frostPos + float2(-bk.x, -bk.y), float2(0.5), uFrostedDim - float2(0.5))).rgb * half(0.16)
    );

    // Clear lenses keep high refraction sharpness; surfaces balance Snell rim + silky Bokeh interior
    float baseFrost = uIsLens > 0.5
        ? mix(0.10, 0.28, uIntensity) * (1.0 - rimFactor * 0.85)
        : mix(0.30, 0.62, uIntensity) * (1.0 - rimFactor * 0.74);
    float sheetFrost = mix(0.70, 0.88, uIntensity) * (1.0 - rimFactor * 0.42);
    half3 bg = mix(refCol, frostCol, half(clamp(mix(baseFrost, sheetFrost, uSmoked), 0.0, 1.0)));

    // Per-element Local Luminance Adaptation (self-balances bright sky vs dark shadows per widget/dock!)
    float localLum = dot(float3(frostCol), float3(0.299, 0.587, 0.114));
    float brightLocal = smoothstep(0.50, 0.86, localLum);

    // Optical contrast evening (--lg-even) + local luminance lift/temper
    bg = mix(half3(0.5), bg, half(0.84));
    float crystalBright = mix(1.10, 0.96, brightLocal);
    bg = bg * half(mix(crystalBright, 0.72, uSmoked));

    // Luminous crystal wash vs refined smoked sheet
    half3 clearWash = mix(half3(0.96, 0.98, 1.0), uTint.rgb, half(0.14));
    half3 smokedWash = mix(half3(0.10, 0.12, 0.17), uTint.rgb, half(0.08));
    float clearFillAmt = mix(0.12, 0.26, uIntensity) * mix(1.0, 0.68, uIsLens) * mix(1.0, 1.24, brightLocal);
    float smokedFillAmt = mix(0.46, 0.64, uIntensity);
    half3 body = mix(bg, mix(clearWash, smokedWash, half(uSmoked)), half(mix(clearFillAmt, smokedFillAmt, uSmoked)));

    // Tilt-reactive dual-corner specular hairline + Fresnel grazing brilliance
    float facing = dot(-n, uLightDir);
    float rimLight = 0.20 + 0.80 * pow(abs(facing), 2.15) * (facing > 0.0 ? 1.0 : 0.66);
    float hair = max(1.35, min(uSize.x, uSize.y) * 0.011);
    float rimLine = exp(-pow((d - hair) / hair, 2.0));
    float innerSheen = exp(-pow(d / max(uBezel * 0.52, 1.0), 2.0)) * (0.16 + fresnel * 0.24);
    float rimOpacity = mix(mix(0.92, 1.0, uIsLens), 0.56, uSmoked);
    float spec = clamp((rimLine * 0.90 + innerSheen) * rimLight * rimOpacity, 0.0, 1.0);

    // Subtle iridescent prismatic tint along the grazing Fresnel highlight
    half3 prismGlint = half3(
        0.92 + 0.08 * sin(facing * 3.1 + uTilt.x * 2.5),
        0.97 + 0.03 * cos(facing * 2.4),
        1.00
    );

    float grain = (hash12(floor(fragCoord)) - 0.5) * 0.015;
    half3 finalRgb = clamp(
        body + prismGlint * half(spec * 0.76) + half3(touchBloom * 0.26 + grain),
        half3(0.0),
        half3(1.0)
    );
    return half4(finalRgb, 1.0);
}
"""

/**
 * Fallback AGSL Optical Physics Shader when running over a restricted Android system wallpaper
 * (still runs full Snell bevel + Fresnel + tilt-reactive specular rim + touch-dent warp over live 3-color field).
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
uniform float uIsLens;
uniform float uParallaxX;
uniform float2 uLightDir;
uniform float2 uTilt;
uniform float2 uTouchPos;
uniform float uTouchDepth;

float hash12(float2 p) {
    float3 p3 = fract(float3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

half3 ambientField(float2 uv) {
    float shift = uParallaxX * 0.003;
    float w1 = 0.5 + 0.5 * sin((uv.x + shift) * 3.14159 - 0.4 + uv.y * 1.35);
    float w2 = 0.5 + 0.5 * cos(uv.y * 2.6 - (uv.x + shift) * 1.1);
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
    float fresnel = 0.04;
    if (d >= 0.0 && d < uBezel) {
        float t = clamp(d / max(uBezel, 1.0), 0.006, 0.998);
        float inv = 1.0 - t;
        float inv3 = inv * inv * inv;
        float base = max(1.0 - inv3 * inv, 0.0002);
        float height = pow(base, 0.25);
        float slope = inv3 / max(pow(base, 0.75), 0.0002);
        float incident = atan(slope);
        float refracted = asin(clamp(sin(incident) / 1.5, -0.985, 0.985));
        shiftPx = tan(incident - refracted) * uThickness * (0.35 + 0.65 * height);
        float cosTheta = clamp(cos(incident), 0.06, 1.0);
        fresnel = 0.04 + 0.96 * pow(1.0 - cosTheta, 5.0);
    }

    float2 dentOffset = float2(0.0);
    float touchBloom = 0.0;
    if (uTouchDepth > 0.005) {
        float2 td = fragCoord - uTouchPos;
        float dist = length(td);
        float sigma = max(min(uSize.x, uSize.y) * 0.44, 34.0);
        float gauss = exp(-(dist * dist) / (2.0 * sigma * sigma));
        dentOffset = (td / max(dist, 1.0)) * (dist / sigma) * gauss * uTouchDepth * 20.0;
        touchBloom = gauss * uTouchDepth;
    }

    float2 invSize = 1.0 / max(uSize, float2(1.0));
    float2 totalOff = -n * shiftPx + dentOffset;
    float2 uvG = (fragCoord + totalOff) * invSize;
    float2 uvR = (fragCoord + totalOff * 1.22) * invSize;
    float2 uvB = (fragCoord + totalOff * 0.78) * invSize;
    half3 envCol = half3(ambientField(uvR).r, ambientField(uvG).g, ambientField(uvB).b);

    half3 crystalBase = mix(half3(0.95, 0.97, 1.0), envCol, half(0.30));
    half3 smokedBase = mix(half3(0.11, 0.13, 0.18), envCol, half(0.26));
    half3 baseCol = mix(crystalBase, smokedBase, half(uSmoked));
    baseCol = mix(baseCol, uTint.rgb, half(0.09 * uIntensity));

    float facing = dot(-n, uLightDir);
    float rimLight = 0.20 + 0.80 * pow(abs(facing), 2.15) * (facing > 0.0 ? 1.0 : 0.66);
    float hair = max(1.35, min(uSize.x, uSize.y) * 0.011);
    float rimLine = exp(-pow((d - hair) / hair, 2.0));
    float innerSheen = exp(-pow(d / max(uBezel * 0.52, 1.0), 2.0)) * (0.16 + fresnel * 0.24);
    float spec = clamp((rimLine * 0.88 + innerSheen) * rimLight * mix(0.96, 0.55, uSmoked), 0.0, 1.0);

    float grain = (hash12(floor(fragCoord)) - 0.5) * 0.018;
    half3 finalRgb = clamp(baseCol + half3(spec * 0.72 + touchBloom * 0.26 + grain), half3(0.0), half3(1.0));

    float clearAlpha = mix(0.20, 0.38, uIntensity) * mix(1.0, 0.82, uIsLens);
    float sheetAlpha = mix(0.66, 0.82, uIntensity);
    float alpha = clamp(mix(clearAlpha, sheetAlpha, uSmoked) + spec * 0.26 + touchBloom * 0.12, 0.18, 0.88);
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
 * WWDC-Grade 2026 Liquid Glass surface powered by real-time Snell + Fresnel + TIR + Bokeh AGSL optics:
 * - Reads live parallax (`LocalOpticalMotion.wallpaperShiftPx`), Pixel tilt specular vector (`lightDir`),
 *   and optional fingertip optical dent (`touchState`) strictly in the Draw phase (ZERO recompositions!).
 * - Supports both [LiquidGlassKind.SURFACE] and magnifying [LiquidGlassKind.LENS].
 * - Optional [causticGlow] projects a subtle wallpaper-tinted luminous caustic aura beneath floating glass.
 */
fun Modifier.liquidGlass(
    shape: Shape = RoundedCornerShape(28.dp),
    intensity: Float = 0.58f,
    tint: Color = Color.White,
    darkBackdrop: Boolean = false,
    elevation: Dp = 0.dp,
    bezelScale: Float = 1f,
    kind: LiquidGlassKind = LiquidGlassKind.SURFACE,
    causticGlow: Boolean = false,
    touchState: LiquidTouchOpticalState? = null
): Modifier = composed {
    val env = LocalWallpaperEnv.current
    val optical = LocalOpticalMotion.current
    val density = LocalDensity.current
    val config = LocalConfiguration.current
    val screenW = with(density) { config.screenWidthDp.dp.toPx() }.coerceAtLeast(1f)
    val screenH = with(density) { config.screenHeightDp.dp.toPx() }.coerceAtLeast(1f)
    var rootBounds by remember { mutableStateOf<Rect?>(null) }

    val clamped = intensity.coerceIn(0.15f, 1.0f)
    val pack = env.shaderPack
    val isLens = kind == LiquidGlassKind.LENS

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
        Color(0xFF141E32).copy(alpha = 0.09f)
    }
    val innerEdgeTop = if (darkBackdrop) 0.34f else if (isLens) 0.84f else 0.72f
    val innerEdgeBot = if (darkBackdrop) 0.16f else if (isLens) 0.52f else 0.42f

    // Colored caustic under-shadow: light passing through glass casts a subtle wallpaper-tinted glow!
    val causticAmbient = if (causticGlow && !darkBackdrop) {
        env.primary.copy(alpha = 0.26f)
    } else {
        Color.Black.copy(alpha = if (darkBackdrop) 0.22f else 0.12f)
    }
    val causticSpot = if (causticGlow && !darkBackdrop) {
        env.secondary.copy(alpha = 0.32f)
    } else {
        Color.Black.copy(alpha = if (darkBackdrop) 0.28f else 0.16f)
    }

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
                    ambientColor = causticAmbient,
                    spotColor = causticSpot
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
            val bezelPx = (minDim * (if (isLens) 0.28f else 0.22f) * bezelScale)
                .coerceIn(10f * density.density, 38f * density.density)
            val thicknessPx = (bezelPx * (0.44f + clamped * 0.48f)).coerceIn(8f, 42f)
            val b = rootBounds

            val refractBrush = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                pack != null && b != null && refractAgsl != null
            ) {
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
                refractAgsl.setFloatUniform("uDispersion", if (darkBackdrop) 0.35f else if (isLens) 1.25f else 0.96f)
                refractAgsl.setFloatUniform("uSmoked", if (darkBackdrop) 1f else 0f)
                refractAgsl.setFloatUniform("uIsLens", if (isLens) 1f else 0f)
                refractAgsl.setFloatUniform("uIntensity", clamped)
                refractAgsl.setFloatUniform("uTint", tint.red, tint.green, tint.blue, 1f)
                ShaderBrush(refractAgsl)
            } else null

            val ambientBrush = if (refractBrush == null &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && ambientAgsl != null
            ) {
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
                ambientAgsl.setFloatUniform("uIsLens", if (isLens) 1f else 0f)
                ShaderBrush(ambientAgsl)
            } else null

            val fallbackBrush = if (refractBrush == null && ambientBrush == null) {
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

            onDrawBehind {
                // Draw-phase reads ONLY (ZERO recompositions while swiping pages, tilting Pixel, or pressing!)
                val parallaxX = optical.wallpaperShiftPx.floatValue
                val wallScale = optical.wallpaperScale.floatValue
                val lx = optical.lightDirX.floatValue
                val ly = optical.lightDirY.floatValue
                val tx = optical.tiltX.floatValue
                val ty = optical.tiltY.floatValue
                val touchDepth = touchState?.touchDepth?.floatValue ?: 0f
                val touchPt = touchState?.touchPos?.value
                val touchX = if (touchPt != null && touchPt != Offset.Unspecified) touchPt.x else w * 0.5f
                val touchY = if (touchPt != null && touchPt != Offset.Unspecified) touchPt.y else h * 0.5f

                if (refractBrush != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && refractAgsl != null) {
                    refractAgsl.setFloatUniform("uParallaxX", parallaxX)
                    refractAgsl.setFloatUniform("uWallScale", wallScale)
                    refractAgsl.setFloatUniform("uLightDir", lx, ly)
                    refractAgsl.setFloatUniform("uTilt", tx, ty)
                    refractAgsl.setFloatUniform("uTouchPos", touchX, touchY)
                    refractAgsl.setFloatUniform("uTouchDepth", touchDepth)
                    drawRect(brush = refractBrush)
                } else if (ambientBrush != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && ambientAgsl != null) {
                    ambientAgsl.setFloatUniform("uParallaxX", parallaxX)
                    ambientAgsl.setFloatUniform("uLightDir", lx, ly)
                    ambientAgsl.setFloatUniform("uTilt", tx, ty)
                    ambientAgsl.setFloatUniform("uTouchPos", touchX, touchY)
                    ambientAgsl.setFloatUniform("uTouchDepth", touchDepth)
                    drawRect(brush = ambientBrush)
                } else {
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
                    if (fallbackBrush != null) {
                        drawRect(brush = fallbackBrush)
                    }
                }
            }
        }
        // Subtle 45-degree diagonal inner optical bevel hairline
        .border(
            width = if (isLens) 0.8.dp else 0.65.dp,
            brush = Brush.linearGradient(
                0.0f to Color.White.copy(alpha = innerEdgeTop),
                0.42f to Color(0xFFB4E8FF).copy(alpha = if (isLens) 0.22f else 0.10f),
                0.68f to Color.White.copy(alpha = 0.10f),
                1.0f to Color.White.copy(alpha = innerEdgeBot)
            ),
            shape = shape
        )
}

/**
 * Authentic iOS 26 Liquid Glass tactile jelly physics (`press.ts` port + GPU Touch-Dent Refraction):
 * - Swells under the finger proportionally to size (small circles ~12%, wide pills ~5.5%).
 * - Leans & stretches anisotropically toward a drag like a liquid droplet held by surface tension.
 * - Feeds live fingertip coordinates & depth into [opticalTouch] so AGSL physically warps the glass lens!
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
    opticalTouch: LiquidTouchOpticalState? = null,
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
                            0.0f to Color.White.copy(alpha = 0.30f * g),
                            0.65f to Color.White.copy(alpha = 0.08f * g),
                            1.0f to Color.Transparent,
                            center = center,
                            radius = radius.coerceAtLeast(1f)
                        )
                    )
                }
            }
        }
        .pointerInput(enabled, grow, leanPx, stretch, haptic, opticalTouch, onClick) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val w = size.width.toFloat().coerceAtLeast(1f)
                val h = size.height.toFloat().coerceAtLeast(1f)
                val naturalGrow = (24f / sqrt(w * h)).coerceIn(0.045f, 0.14f)
                val base = 1f + (grow ?: naturalGrow)

                touchCenter = down.position
                opticalTouch?.touchPos?.value = down.position
                scope.launch { sx.animateTo(base, IosMotion.liquidPress()) }
                scope.launch { sy.animateTo(base, IosMotion.liquidPress()) }
                scope.launch {
                    glowAlpha.animateTo(1f, tween(80)) {
                        opticalTouch?.touchDepth?.floatValue = value
                    }
                }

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
                    opticalTouch?.touchPos?.value = change.position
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
                scope.launch {
                    glowAlpha.animateTo(0f, tween(360)) {
                        opticalTouch?.touchDepth?.floatValue = value
                    }
                }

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
    kind: LiquidGlassKind = LiquidGlassKind.SURFACE,
    causticGlow: Boolean = false,
    touchState: LiquidTouchOpticalState? = null,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier.liquidGlass(
            shape = shape,
            intensity = intensity,
            tint = tint,
            darkBackdrop = darkBackdrop,
            elevation = elevation,
            bezelScale = bezelScale,
            kind = kind,
            causticGlow = causticGlow,
            touchState = touchState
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
