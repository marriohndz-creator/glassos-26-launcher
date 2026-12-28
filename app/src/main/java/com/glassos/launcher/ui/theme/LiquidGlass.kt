package com.glassos.launcher.ui.theme

import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.glassos.launcher.system.LocalOpticalMotion
import com.glassos.launcher.system.LocalWallpaperEnv
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sign
import kotlin.math.sqrt

/**
 * Variants of the one Liquid Glass material:
 * - [SURFACE]: dock, folders, widgets, sheets. Softer backdrop.
 * - [LENS]: small capsules and buttons. Clearer backdrop, slightly crisper rim.
 */
enum class LiquidGlassKind {
    SURFACE,
    LENS
}

/**
 * True inside a [LiquidGlassSurface]. Glass never samples the wallpaper through other glass: nested
 * elements draw as a light translucent layer over their parent instead of punching a hole in it.
 */
private val LocalInsideGlass = staticCompositionLocalOf { false }

/** False on low-memory phones: glass keeps its look but skips the lens shader and live blur. */
val LocalFullEffects = staticCompositionLocalOf { true }

/** Text and icon colour for content on glass: white, or near-black inside a light menu or panel. */
val LocalGlassInk = staticCompositionLocalOf { Color.White }
val DarkGlassInk = Color(0xFF12141C)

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

    // One rhythm for everything that moves: quick (touch), standard (open, close, change) and soft (settle).
    // The curves further down are only for glass being squeezed or dragged.
    fun <T> quick(): SpringSpec<T> = fromApple(0.26f, 0.86f)

    fun <T> standard(): SpringSpec<T> = fromApple(0.36f, 0.86f)

    fun <T> soft(): SpringSpec<T> = fromApple(0.50f, 0.92f)

    /** Home giving way to an app and coming back: slow enough for the eye to follow. */
    fun <T> recede(): SpringSpec<T> = fromApple(0.62f, 0.90f)

    fun <T> comeBack(): SpringSpec<T> = fromApple(0.85f, 0.84f)

    /** The search pill stretching into the bar: a slight overshoot, like liquid. */
    fun <T> spotlight(): SpringSpec<T> = fromApple(0.46f, 0.80f)

    /** The icon swelling just before its app comes out of it. */
    fun <T> swell(): SpringSpec<T> = fromApple(0.34f, 0.72f)

    fun <T> snappy(): SpringSpec<T> = quick()

    fun <T> fluid(): SpringSpec<T> = standard()

    fun <T> tapBounce(): SpringSpec<T> = fromApple(0.28f, 0.68f)

    fun <T> gentle(): SpringSpec<T> = soft()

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
    ): Outline = Outline.Generic(path(size.width, size.height))

    fun path(w: Float, h: Float): Path {
        val minDim = minOf(w, h)
        val r = (minDim * cornerFraction).coerceAtMost(minDim / 2f)
        val s = (r * 1.28f).coerceAtMost(minDim / 2f)
        val c = r * 0.45f

        return Path().apply {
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
    }

    override fun equals(other: Any?): Boolean =
        other is IosSquircleShape && other.cornerFraction == cornerFraction

    override fun hashCode(): Int = cornerFraction.hashCode()
}

val DefaultSquircleShape = IosSquircleShape(0.225f)
val FolderSquircleShape = IosSquircleShape(0.245f)

/**
 * Shared geometry + rim light. Corners are p-norm arcs: uCurve = 2 is a circular corner and
 * ~2.33 matches [IosSquircleShape], so the rim follows the clipped outline exactly.
 */
private const val GLASS_COMMON_AGSL = """
uniform float2 uSize;
uniform float uRadius;
uniform float uCurve;
uniform float uBezel;
uniform float uDensity;
uniform float uRim;
uniform float2 uLamp;
uniform float2 uOrigin;
uniform float2 uAxisX;
uniform float2 uAxisY;

// xy = outward unit normal, z = distance to the edge (positive inside)
float3 glassEdge(float2 fragCoord) {
    float2 halfSize = uSize * 0.5;
    float2 p = fragCoord - halfSize;
    float2 sgn = float2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
    float2 q = abs(p) - (halfSize - float2(uRadius));
    if (q.x > 0.0 && q.y > 0.0) {
        float len = pow(pow(q.x, uCurve) + pow(q.y, uCurve), 1.0 / uCurve);
        float2 g = pow(q / max(len, 0.001), float2(uCurve - 1.0));
        float gl = max(length(g), 0.001);
        return float3(g / gl * sgn, (uRadius - len) / gl);
    }
    if (q.x > q.y) {
        return float3(sgn.x, 0.0, uRadius - q.x);
    }
    return float3(0.0, sgn.y, uRadius - q.y);
}

// The edge is a convex lens, h = (1 - x^4)^(1/4) with x = 0 where the bezel starts and 1 at the rim.
// Its slope gives a true 3D surface normal; everything else (refraction, reflection, highlight) follows it.
float3 lensNormal(float3 e, float x, float thick) {
    float h = pow(max(1.0 - x * x * x * x, 0.0), 0.25);
    float slope = min(x * x * x / max(h * h * h, 0.02), 6.0) * thick / uBezel;
    return normalize(float3(e.xy * slope, 1.0));
}

// The lamp has a place on the screen, not on the piece: every pane, and every point of it, sees it from
// another angle, so the shine travels along the rim as the glass moves. x = towards it, y = its exit on the
// far side, z = distance in dp.
float3 lampOn(float3 e, float2 fragCoord) {
    float2 to = uLamp - (uOrigin + uAxisX * fragCoord.x + uAxisY * fragCoord.y);
    float reach = length(to);
    float2 dir = float2(dot(to, uAxisX), dot(to, uAxisY));
    float f = dot(e.xy, dir / max(length(dir), 0.001));
    float dist = reach / uDensity;
    float near = 0.45 + 0.55 / (1.0 + dist * dist / 160000.0);
    return float3(pow(max(f, 0.0), 2.6) * near, pow(max(-f, 0.0), 3.0) * 0.62, dist);
}
"""

/**
 * Glass over a wallpaper the launcher draws itself (built-in or gallery photo).
 * A slab standing above the wallpaper: its slightly domed face magnifies, so what is behind slides through
 * it at another speed, and its lens-shaped edge bends it (Snell, n = 1.5, barely different per colour).
 * The rim has no light of its own: it mirrors the wallpaper around it and catches the lamp.
 */
private const val GLASS_REFRACT_AGSL = GLASS_COMMON_AGSL + """
uniform shader uClear;
uniform shader uFrost;
uniform float2 uClearDim;
uniform float2 uFrostDim;
uniform float4 uMap;
uniform float uThick;
uniform float uZoom;
uniform float uFrostMix;
uniform float uDark;
uniform float uEdge;
uniform float4 uVeil;

// element px -> root px -> normalized wallpaper coordinate (same crop, scale and parallax as the Image)
float2 wallUv(float2 local) {
    float2 root = uOrigin + uAxisX * local.x + uAxisY * local.y;
    return root * uMap.xy + uMap.zw;
}

float2 snell(float3 n, float index, float depth) {
    float3 r = refract(float3(0.0, 0.0, -1.0), n, 1.0 / index);
    return r.xy / max(-r.z, 0.2) * depth;
}

half4 main(float2 fragCoord) {
    float3 e = glassEdge(fragCoord);
    float x = clamp(1.0 - max(e.z, 0.0) / uBezel, 0.0, 1.0);
    float2 seen = uSize * 0.5 + (fragCoord - uSize * 0.5) / uZoom;
    float2 uv = wallUv(seen);
    half3 clear;
    float3 n = float3(0.0, 0.0, 1.0);
    float depth = uThick * 1.55;

    if (x > 0.0) {
        n = lensNormal(e, x, uThick);
        depth = uThick * (0.35 + pow(max(1.0 - x * x * x * x, 0.0), 0.25)) * 1.15;
        uv = wallUv(seen + snell(n, 1.512, depth));
        clear.r = uClear.eval(wallUv(seen + snell(n, 1.495, depth)) * uClearDim).r;
        clear.g = uClear.eval(uv * uClearDim).g;
        clear.b = uClear.eval(wallUv(seen + snell(n, 1.530, depth)) * uClearDim).b;
    } else {
        clear = uClear.eval(uv * uClearDim).rgb;
    }
    half3 frost = uFrost.eval(uv * uFrostDim).rgb;
    half3 col = mix(clear, frost, half(uFrostMix * (1.0 - 0.75 * x * (1.0 - uDark * (1.0 - uEdge)))));

    // Beer-Lambert: the thicker the glass, the slightly deeper and cooler its colour
    col *= half3(exp(float3(-0.045, -0.020, -0.012) * (depth / max(uThick, 0.001))));

    // Keep white labels legible: over bright areas the glass dims a little instead of adding white
    float3 weights = float3(0.299, 0.587, 0.114);
    float bright = smoothstep(0.45, 0.85, dot(float3(frost), weights)) * (1.0 - uDark);
    col *= half(1.0 - 0.13 * bright);
    col = mix(col, half3(uVeil.rgb), half(uVeil.a * (1.0 - 0.60 * bright) * (1.0 - 0.80 * uEdge * smoothstep(0.10, 1.0, x))));

    float3 lamp = lampOn(e, fragCoord);
    if (x > 0.0) {
        float3 beside = float3(uFrost.eval(wallUv(fragCoord + e.xy * uDensity * 34.0) * uFrostDim).rgb);
        float3 across = float3(uFrost.eval(wallUv(fragCoord - e.xy * uDensity * 46.0) * uFrostDim).rgb);
        float litBeside = dot(beside, weights);
        float litAcross = dot(across, weights);

        // Fresnel: at a glancing angle the rim is a mirror
        float fresnel = (0.04 + 0.96 * pow(1.0 - n.z, 4.0)) * smoothstep(0.0, 0.4, x);
        col = mix(col, half3(beside * 1.25 + 0.06), half(clamp(fresnel, 0.0, 0.8) * (1.0 - 0.5 * uDark * (1.0 - uEdge))));
        col *= half(1.0 - 0.20 * x * x * lamp.y);

        float line = 1.0 - smoothstep(0.30 * uDensity, 1.25 * uDensity, max(e.z, 0.0));
        float body = smoothstep(0.35, 1.0, x);
        float g1 = lamp.x * (0.35 + 0.85 * litBeside);
        float g2 = lamp.y * (0.25 + 0.75 * litAcross);
        float shine = line * (0.06 + 0.20 * litBeside + 1.25 * g1 + g2) + body * body * (0.42 * g1 + 0.26 * g2);
        // Light adds up on what is there; it never pastes white over it
        half3 glow = half3(clamp(mix(beside, float3(1.0), 0.55) * shine * uRim, 0.0, 1.0));
        col = half3(1.0) - (half3(1.0) - col) * (half3(1.0) - glow);
    }
    // Broad sheen of the lamp on the face
    col += half3(half(0.07 * (1.0 - uDark) * exp(-lamp.z * lamp.z / 40000.0)));
    return half4(clamp(col, half3(0.0), half3(1.0)), 1.0);
}
"""

/**
 * Translucent glass for whatever we cannot sample: the system wallpaper (Android 13+ no longer lets
 * apps read it) and glass nested in glass. What is behind shows through untouched, so it is always
 * aligned; the material is only a veil and the same lamp on the rim.
 */
private const val GLASS_VEIL_AGSL = GLASS_COMMON_AGSL + """
uniform float uEdge;
uniform float4 uVeil;

half4 main(float2 fragCoord) {
    float3 e = glassEdge(fragCoord);
    float x = clamp(1.0 - max(e.z, 0.0) / uBezel, 0.0, 1.0);
    float rim = 0.0;
    if (x > 0.0) {
        float3 lamp = lampOn(e, fragCoord);
        float line = 1.0 - smoothstep(0.30 * uDensity, 1.25 * uDensity, max(e.z, 0.0));
        float body = smoothstep(0.35, 1.0, x);
        rim = line * (0.14 + 0.95 * lamp.x + 0.75 * lamp.y) + body * body * (0.30 * lamp.x + 0.18 * lamp.y);
        rim = clamp(rim * uRim, 0.0, 1.0);
    }
    float body = uVeil.a * (1.0 - 0.30 * uEdge * smoothstep(0.10, 1.0, x));
    float a = body + rim * (1.0 - body);
    return half4(half3(uVeil.rgb * body * (1.0 - rim) + float3(rim)), half(a));
}
"""

/** Where an element sits in the root, including every graphicsLayer transform above it. */
@Immutable
private data class GlassPlacement(
    val origin: Offset,
    val axisX: Offset,
    val axisY: Offset,
    val rootWidth: Float,
    val rootHeight: Float
) {
    fun isCloseTo(o: GlassPlacement): Boolean =
        (origin - o.origin).getDistanceSquared() < 0.01f &&
            (axisX - o.axisX).getDistanceSquared() < 1e-7f &&
            (axisY - o.axisY).getDistanceSquared() < 1e-7f &&
            rootWidth == o.rootWidth && rootHeight == o.rootHeight
}

/**
 * Uses localToRoot instead of boundsInRoot: the latter is clipped to the screen, which made glass
 * slide out of register while a page was being swiped.
 */
private fun LayoutCoordinates.glassPlacement(): GlassPlacement? {
    val w = size.width.toFloat()
    val h = size.height.toFloat()
    if (!isAttached || w < 1f || h < 1f) return null
    val root = findRootCoordinates().size
    if (root.width < 1 || root.height < 1) return null
    val origin = localToRoot(Offset.Zero)
    return GlassPlacement(
        origin = origin,
        axisX = (localToRoot(Offset(w, 0f)) - origin) / w,
        axisY = (localToRoot(Offset(0f, h)) - origin) / h,
        rootWidth = root.width.toFloat(),
        rootHeight = root.height.toFloat()
    )
}

private class GlassCorner(val radius: Float, val curve: Float)

private fun resolveCorner(shape: Shape, size: Size, density: Density): GlassCorner {
    val maxR = (minOf(size.width, size.height) * 0.5f).coerceAtLeast(1f)
    return when (shape) {
        is CornerBasedShape -> GlassCorner(shape.topStart.toPx(size, density).coerceIn(1f, maxR), 2f)
        is IosSquircleShape -> GlassCorner((maxR * 2f * shape.cornerFraction * 1.28f).coerceIn(1f, maxR), 2.33f)
        else -> GlassCorner((24f * density.density).coerceIn(1f, maxR), 2f)
    }
}

/**
 * Holds the shader so that code shared with older phones never names [RuntimeShader]: before Android 13
 * the class does not exist, and even casting a null to it closes the app.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class GlassProgram(source: String) {
    val shader = RuntimeShader(source)
    val brush: ShaderBrush get() = ShaderBrush(shader)

    fun setFloatUniform(name: String, a: Float) = shader.setFloatUniform(name, a)
    fun setFloatUniform(name: String, a: Float, b: Float) = shader.setFloatUniform(name, a, b)
    fun setFloatUniform(name: String, a: Float, b: Float, c: Float, d: Float) =
        shader.setFloatUniform(name, a, b, c, d)
    fun setInputShader(name: String, input: Shader) = shader.setInputShader(name, input)
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun GlassProgram.setGlassShape(size: Size, corner: GlassCorner, bezel: Float, density: Float, rim: Float) {
    setFloatUniform("uSize", size.width, size.height)
    setFloatUniform("uRadius", corner.radius)
    setFloatUniform("uCurve", corner.curve)
    setFloatUniform("uBezel", bezel)
    setFloatUniform("uDensity", density)
    setFloatUniform("uRim", rim)
    setFloatUniform("uLamp", 0f, 0f)
    setFloatUniform("uOrigin", 0f, 0f)
    setFloatUniform("uAxisX", 1f, 0f)
    setFloatUniform("uAxisY", 0f, 1f)
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun GlassProgram.setGlassPlacement(place: GlassPlacement) {
    setFloatUniform("uOrigin", place.origin.x, place.origin.y)
    setFloatUniform("uAxisX", place.axisX.x, place.axisX.y)
    setFloatUniform("uAxisY", place.axisY.x, place.axisY.y)
}

/**
 * iOS 26 Liquid Glass material.
 *
 * Position, parallax and light are read only in the draw phase, so paging redraws the glass without
 * recomposing or rebuilding shaders, and nothing is drawn while the screen is still.
 *
 * [body] lets one pane go from clear glass (0) to a light or dark panel (1) while it is on screen. Such a
 * panel is milky only in the middle: its edge stays clear and bends the wallpaper like any other piece.
 * [fill] is coloured glass set in another pane.
 */
fun Modifier.liquidGlass(
    shape: Shape = RoundedCornerShape(28.dp),
    intensity: Float = 0.58f,
    tint: Color = Color.White,
    darkBackdrop: Boolean = false,
    lightBackdrop: Boolean = false,
    elevation: Dp = 0.dp,
    bezelScale: Float = 1f,
    kind: LiquidGlassKind = LiquidGlassKind.SURFACE,
    body: (() -> Float)? = null,
    fill: Color? = null
): Modifier = composed {
    val env = LocalWallpaperEnv.current
    val optical = LocalOpticalMotion.current
    val isNested = LocalInsideGlass.current
    val pack = if (isNested) null else env.shaderPack
    val samplesWallpaper = pack != null
    val placement = remember { mutableStateOf<GlassPlacement?>(null) }

    val amount = intensity.coerceIn(0.15f, 1.0f)
    val isLens = kind == LiquidGlassKind.LENS

    // A failed compile leaves null and falls through to the plain Compose rendering below
    val fullEffects = LocalFullEffects.current
    val agsl = remember(samplesWallpaper, fullEffects) {
        if (fullEffects && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                GlassProgram(if (samplesWallpaper) GLASS_REFRACT_AGSL else GLASS_VEIL_AGSL)
            }.getOrNull()
        } else null
    }

    val onLight = isNested && LocalGlassInk.current != Color.White
    val veil = when {
        fill != null -> fill
        // The middle of a panel that keeps a clear edge: it is thinner, so more of the wallpaper's colour comes through
        body != null && lightBackdrop -> Color.White.copy(alpha = if (samplesWallpaper) 0.62f + amount * 0.08f else 0.90f)
        body != null && darkBackdrop -> Color(0xFF0E1626).copy(alpha = if (samplesWallpaper) 0.46f + amount * 0.12f else 0.86f)
        // Light menus and panels: dark text on a bright pane that still picks up the wallpaper colours
        lightBackdrop -> Color.White.copy(alpha = if (samplesWallpaper) 0.70f + amount * 0.08f else 0.94f)
        darkBackdrop -> Color(0xFF101A2E).copy(
            // Nothing can blur the icons behind a translucent sheet, so it must be nearly solid to be read
            alpha = if (samplesWallpaper) 0.30f + amount * 0.18f else if (isNested) 0.60f else 0.93f
        )
        onLight -> Color.White.copy(alpha = 0.94f)
        // Over the system wallpaper: a light blue-tinted film, never a grey one
        !samplesWallpaper && !isNested -> Color(0xFF6E93D6).copy(alpha = 0.14f + amount * 0.12f)
        else -> lerp(Color.White, tint, 0.20f).copy(
            alpha = if (samplesWallpaper) 0.02f + amount * 0.055f else 0.08f + amount * 0.14f
        )
    }
    val clearVeil = if (samplesWallpaper) Color.White.copy(alpha = 0.02f + amount * 0.055f)
    else Color(0xFF6E93D6).copy(alpha = 0.14f + amount * 0.12f)
    val solidBody = body == null && (darkBackdrop || lightBackdrop)

    this
        .onGloballyPositioned { coords ->
            val next = coords.glassPlacement() ?: return@onGloballyPositioned
            val prev = placement.value
            if (prev == null || !prev.isCloseTo(next)) placement.value = next
        }
        .then(
            // Neutral depth only. Translucent glass casts none: it would show through its own body.
            if (elevation > 0.dp && (samplesWallpaper || (body == null && (lightBackdrop || onLight)))) {
                // Two shadows, as real objects have: a wide soft one and a tight one where it almost touches
                Modifier
                    .shadow(
                        elevation = elevation,
                        shape = shape,
                        clip = false,
                        ambientColor = Color.Black.copy(alpha = 0.09f),
                        spotColor = Color.Black.copy(alpha = 0.18f)
                    )
                    .shadow(
                        elevation = 1.5.dp,
                        shape = shape,
                        clip = false,
                        ambientColor = Color.Black.copy(alpha = 0.10f),
                        spotColor = Color.Black.copy(alpha = 0.26f)
                    )
            } else Modifier
        )
        .clip(shape)
        .drawWithCache {
            val glassSize = Size(size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
            val minDim = minOf(glassSize.width, glassSize.height)
            val corner = resolveCorner(shape, glassSize, this)
            val bezel = (minDim * if (solidBody) 0.22f else 0.34f)
                .coerceIn(5f * density, (if (solidBody) 14f else if (body != null) 19f else 24f) * density)
                .times(bezelScale.coerceIn(0.8f, 1.3f))
                .coerceIn(1f, (minDim * 0.5f).coerceAtLeast(1f))
            val rim = if (fill != null) 0.8f else if (onLight) 0.3f else if (solidBody) 0.6f else 1f
            val map = FloatArray(4)

            // Every uniform is set once here, so a mismatch falls back now and never during draw
            val glassBrush: ShaderBrush? =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && agsl != null) {
                    runCatching {
                        agsl.setGlassShape(glassSize, corner, bezel, density, rim)
                        agsl.setFloatUniform("uVeil", veil.red, veil.green, veil.blue, veil.alpha)
                        agsl.setFloatUniform("uEdge", 0f)
                        if (pack != null) {
                            agsl.setInputShader("uClear", pack.clearShader)
                            agsl.setInputShader("uFrost", pack.frostShader)
                            agsl.setFloatUniform("uClearDim", pack.clearWidth, pack.clearHeight)
                            agsl.setFloatUniform("uFrostDim", pack.frostWidth, pack.frostHeight)
                            agsl.setFloatUniform("uThick", bezel * 0.95f)
                            // Large panes magnify less, or their ends would show a very different place
                            val reach = (183f * density / maxOf(glassSize.width, glassSize.height)).coerceAtMost(1f)
                            agsl.setFloatUniform("uZoom", if (solidBody) 1f else 1f + 0.16f * reach)
                            agsl.setFloatUniform(
                                "uFrostMix",
                                when {
                                    solidBody -> 1f
                                    isLens -> 0.06f + amount * 0.14f
                                    else -> 0.04f + amount * 0.20f
                                }
                            )
                            agsl.setFloatUniform("uDark", if (solidBody) 1f else 0f)
                            agsl.setFloatUniform("uMap", 1f, 1f, 0f, 0f)
                        }
                        agsl.brush
                    }.getOrNull()
                } else null

            // Before Android 13 and on low-memory phones (no AGSL): the same frosted wallpaper, still aligned, without edge refraction
            val legacyShader = if (glassBrush == null && pack != null) {
                BitmapShader(pack.frostBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            } else null
            val legacyBrush = legacyShader?.let { ShaderBrush(it) }
            val legacyMatrix = Matrix()
            val legacyRim = if (glassBrush == null) {
                shape.createOutline(size, layoutDirection, this)
            } else null

            onDrawBehind {
                val place = placement.value
                val filled = body?.invoke()?.coerceIn(0f, 1f) ?: 1f
                val veilNow = if (body == null) veil else lerp(clearVeil, veil, filled)
                if (pack != null && place != null) {
                    pack.mapFromRoot(
                        place.rootWidth,
                        place.rootHeight,
                        optical.wallpaperScaleProvider(),
                        optical.wallpaperShiftProvider(),
                        map
                    )
                }

                if (glassBrush != null &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && agsl != null
                ) {
                    if (place == null) return@onDrawBehind
                    agsl.setGlassPlacement(place)
                    if (pack != null) agsl.setFloatUniform("uMap", map[0], map[1], map[2], map[3])
                    val lamp = optical.lampPosition(place.rootWidth, place.rootHeight, density)
                    agsl.setFloatUniform("uLamp", lamp.x, lamp.y)
                    if (body != null) {
                        agsl.setFloatUniform("uVeil", veilNow.red, veilNow.green, veilNow.blue, veilNow.alpha)
                        agsl.setFloatUniform("uEdge", filled)
                        if (pack != null) {
                            val clearMix = 0.06f + amount * 0.14f
                            agsl.setFloatUniform("uFrostMix", clearMix + (1f - clearMix) * filled)
                            agsl.setFloatUniform("uDark", filled)
                        }
                    }
                    drawRect(brush = glassBrush)
                } else {
                    if (pack != null && place != null && legacyShader != null && legacyBrush != null) {
                        // bitmap px -> element px, the inverse of what the AGSL path evaluates
                        legacyMatrix.setScale(1f / pack.frostWidth, 1f / pack.frostHeight)
                        legacyMatrix.postTranslate(-map[2], -map[3])
                        legacyMatrix.postScale(1f / map[0], 1f / map[1])
                        legacyMatrix.postTranslate(-place.origin.x, -place.origin.y)
                        legacyMatrix.postScale(
                            1f / place.axisX.getDistance().coerceAtLeast(0.001f),
                            1f / place.axisY.getDistance().coerceAtLeast(0.001f)
                        )
                        legacyShader.setLocalMatrix(legacyMatrix)
                        drawRect(brush = legacyBrush)
                    }
                    drawRect(color = veilNow)
                    if (legacyRim != null && place != null) {
                        // The same lamp as the shader: the bright side of the rim faces it
                        val lamp = optical.lampPosition(place.rootWidth, place.rootHeight, density)
                        val middle = Offset(size.width / 2f, size.height / 2f)
                        val to = lamp - place.origin - middle
                        val arm = to / to.getDistance().coerceAtLeast(1f) * (hypot(size.width, size.height) / 2f)
                        val rimBrush = Brush.linearGradient(
                            0.0f to Color.White.copy(alpha = 0.60f * rim),
                            0.35f to Color.White.copy(alpha = 0.16f * rim),
                            0.65f to Color.White.copy(alpha = 0.14f * rim),
                            1.0f to Color.White.copy(alpha = 0.38f * rim),
                            start = middle + arm,
                            end = middle - arm
                        )
                        // Centred on the clipped outline, so half of this width is visible
                        drawOutline(legacyRim, rimBrush, style = Stroke(1.5f * density))
                    }
                }
            }
        }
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
        .pointerInput(enabled, grow, leanPx, stretch, haptic, onClick) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val w = size.width.toFloat().coerceAtLeast(1f)
                val h = size.height.toFloat().coerceAtLeast(1f)
                val naturalGrow = (24f / sqrt(w * h)).coerceIn(0.045f, 0.14f)
                val base = 1f + (grow ?: naturalGrow)

                touchCenter = down.position
                // Gel under a fingertip: it spreads sideways and flattens, keeping its volume
                val pressedX = 1f + (base - 1f) * 1.25f
                val pressedY = 1f + (base - 1f) * 0.45f
                scope.launch { sx.animateTo(pressedX, IosMotion.liquidPress()) }
                scope.launch { sy.animateTo(pressedY, IosMotion.liquidPress()) }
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

                    scope.launch { sx.animateTo(pressedX * (1f + ex - ey * 0.35f), IosMotion.liquidFollow()) }
                    scope.launch { sy.animateTo(pressedY * (1f + ey - ex * 0.35f), IosMotion.liquidFollow()) }
                    scope.launch { tx.animateTo(targetTx, IosMotion.liquidFollow()) }
                    scope.launch { ty.animateTo(targetTy, IosMotion.liquidFollow()) }

                    // In a scrolling list the button travels with the finger, so distance alone never notices
                    if (scrolledAway(change)) {
                        cancelled = true
                        break
                    }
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
    lightBackdrop: Boolean = false,
    elevation: Dp = 0.dp,
    bezelScale: Float = 1f,
    kind: LiquidGlassKind = LiquidGlassKind.SURFACE,
    body: (() -> Float)? = null,
    fill: Color? = null,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier.liquidGlass(
            shape = shape,
            intensity = intensity,
            tint = tint,
            darkBackdrop = darkBackdrop,
            lightBackdrop = lightBackdrop,
            elevation = elevation,
            bezelScale = bezelScale,
            kind = kind,
            body = body,
            fill = fill
        )
    ) {
        val scope = this
        CompositionLocalProvider(
            LocalInsideGlass provides true,
            LocalGlassInk provides if (fill != null) Color.White else if (lightBackdrop) DarkGlassInk else LocalGlassInk.current
        ) {
            scope.content()
        }
    }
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

/** True once a parent (a list, the pager) has taken this movement as its own. */
internal suspend fun AwaitPointerEventScope.scrolledAway(change: PointerInputChange): Boolean {
    awaitPointerEvent(PointerEventPass.Final)
    return change.isConsumed
}
