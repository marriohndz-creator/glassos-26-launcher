package com.glassos.launcher.ui.components

import com.glassos.launcher.ui.LocalHomeMotion
import com.glassos.launcher.ui.IconRegistry
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.State
import androidx.compose.runtime.MutableState
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import android.graphics.Rect
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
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
import com.glassos.launcher.data.Ios26IconPack
import com.glassos.launcher.data.LiveIosIconType
import com.glassos.launcher.system.SystemSnapshot
import com.glassos.launcher.ui.theme.DefaultSquircleShape
import com.glassos.launcher.ui.theme.GlassPalette
import com.glassos.launcher.ui.theme.IosMotion
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

data class LandingIconEvent(
    val appKey: String,
    val triggerId: Int,
    val subtleDockBounce: Boolean = false
)

val LocalIos26IconPackEnabled = compositionLocalOf { true }
val LocalIconPackPackage = compositionLocalOf<String?> { null }
val LocalSystemSnapshot = compositionLocalOf { SystemSnapshot() }
val LocalIconBoundsRegistry = staticCompositionLocalOf<IconRegistry?> { null }

// These carry State holders, not values: launching or returning updates one icon instead of
// recomposing every icon on screen right when the system transition starts.
val LocalLandingIconEvent = staticCompositionLocalOf<State<LandingIconEvent?>> { mutableStateOf(null) }
val LocalOutgoingIconKey = staticCompositionLocalOf<State<String?>> { mutableStateOf(null) }

/** Last known coordinates, resolved to a Rect only when tapped instead of on every scrolled frame. */
/** Size of the names on Home. */
val LocalLabelScale = compositionLocalOf { 1f }

class CoordinatesHolder {
    var coordinates: LayoutCoordinates? = null

    fun rootRect(): Rect? = coordinates?.rootRectOrNull()

    /** Null when any relevant part is off screen, e.g. on the neighbouring page. */
    fun fullyVisibleRect(): Rect? {
        val c = coordinates?.takeIf { it.isAttached } ?: return null
        val r = c.rootRectOrNull() ?: return null
        return if (r.width() >= c.size.width * 0.7f && r.height() >= c.size.height * 0.7f) r else null
    }
}

/** Registers where this app or folder is while it is composed. */
@Composable
fun RegisterIconPlace(key: String, holder: CoordinatesHolder) {
    val registry = LocalIconBoundsRegistry.current
    DisposableEffect(registry, key, holder) {
        registry?.add(key, holder)
        onDispose { registry?.remove(key, holder) }
    }
}

fun LayoutCoordinates.rootRectOrNull(): Rect? {
    if (!isAttached) return null
    val b = boundsInRoot()
    val r = Rect(b.left.toInt(), b.top.toInt(), b.right.toInt(), b.bottom.toInt())
    return if (r.width() > 0 && r.height() > 0) r else null
}

/**
 * Reports the finger going down immediately. Inside a pager, clickable waits ~100 ms before it reports
 * a press (it might be a swipe), which made icons react late. Releases as soon as the finger drags.
 */
fun Modifier.instantPress(pressed: MutableState<Boolean>): Modifier = pointerInput(pressed) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        pressed.value = true
        try {
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) break
            }
        } finally {
            pressed.value = false
        }
    }
}

private val ShortWeekdayFmt = DateTimeFormatter.ofPattern("EEE", Locale("es", "MX"))

@Composable
fun rememberAppIconBitmap(app: AppInfo, iconCache: IconCache): ImageBitmap? {
    val useIosPack = LocalIos26IconPackEnabled.current
    val packPkg = LocalIconPackPackage.current
    var bitmap by remember(app.key, app.icon, useIosPack, packPkg) {
        mutableStateOf(iconCache.getCached(app, useIosPack, packPkg))
    }
    LaunchedEffect(app.key, app.icon, useIosPack, packPkg) {
        if (bitmap == null) {
            bitmap = iconCache.loadIcon(app, useIosPack, packPkg)
        }
    }
    return bitmap
}

/**
 * Authentic iOS 26 app icon with Liquid Glass / Classic / Dark / Tinted rendering,
 * bundled iOS 26 Icon Pack, live dynamic Calendar & Clock tiles, iLauncher outgoing
 * spring-squash + dissolve into growing app window, elastic landing catch bounce,
 * and zero-idle-cost Jiggle Mode.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun IosAppIcon(
    app: AppInfo,
    iconCache: IconCache,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float,
    iconSize: Dp = 58.dp,
    showLabel: Boolean = true,
    labelColor: Color? = null,
    badgeCount: Int = 0,
    isJiggleMode: Boolean = false,
    isChosen: Boolean = false,
    enableHaptics: Boolean = true,
    onClick: (Rect?) -> Unit,
    onLongClick: (Rect?) -> Unit,
    onRemoveInJiggle: ((Rect?) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val useIosPack = LocalIos26IconPackEnabled.current
    val packPkg = LocalIconPackPackage.current
    val homeMotion = LocalHomeMotion.current
    val landingEvent = LocalLandingIconEvent.current
    val outgoingKey = LocalOutgoingIconKey.current
    val isOutgoingNative by remember(outgoingKey, app.key) {
        derivedStateOf { outgoingKey.value == app.key }
    }
    val liveType = remember(app.packageName, app.icon, useIosPack, packPkg) {
        if (packPkg == null) Ios26IconPack.liveIconTypeFor(app) else null
    }

    val interactionSource = remember { MutableInteractionSource() }
    val pressedState = remember { mutableStateOf(false) }
    val isPressed by pressedState
    val pressScale by animateFloatAsState(
        targetValue = when {
            // Swells towards the finger as the app comes out of it
            isOutgoingNative -> 1.42f
            isPressed -> 0.90f
            else -> 1f
        },
        animationSpec = if (isOutgoingNative) IosMotion.swell() else IosMotion.tapBounce(),
        label = "iconPressScale"
    )

    // Clean, subtle organic landing pulse on the exact icon of the app you just returned from
    val catchScale = remember { androidx.compose.animation.core.Animatable(1f) }
    val landingTriggerForThisApp by remember(landingEvent, app.key) {
        derivedStateOf { landingEvent.value?.takeIf { it.appKey == app.key }?.triggerId ?: 0 }
    }
    // An icon composed after the return (e.g. paging back) must not replay the old bounce
    var handledLanding by remember(app.key) { mutableIntStateOf(landingTriggerForThisApp) }
    LaunchedEffect(landingTriggerForThisApp) {
        if (landingTriggerForThisApp > 0 && landingTriggerForThisApp != handledLanding) {
            handledLanding = landingTriggerForThisApp
            catchScale.snapTo(1.12f)
            catchScale.animateTo(
                targetValue = 1f,
                animationSpec = IosMotion.tapBounce()
            )
        }
    }

    val placed = remember { CoordinatesHolder() }
    RegisterIconPlace(app.key, placed)

    // Jiggle animation ONLY runs while isJiggleMode is true — 0% idle cost!
    val jiggleRotation: State<Float>? = if (isJiggleMode) {
        val phaseOffset = remember(app.key) { (abs(app.key.hashCode()) % 7) * 28 }
        val duration = remember(app.key) { 125 + (abs(app.key.hashCode()) % 3) * 14 }
        val infinite = rememberInfiniteTransition(label = "jiggle")
        infinite.animateFloat(
            initialValue = -2.0f,
            targetValue = 2.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = duration, delayMillis = 0, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
                initialStartOffset = StartOffset(phaseOffset)
            ),
            label = "jiggleAngle"
        )
    } else {
        null
    }

    val bitmap = if (liveType == null) rememberAppIconBitmap(app, iconCache) else null

    Column(
        modifier = modifier
            .graphicsLayer {
                val combined = pressScale * catchScale.value * (homeMotion?.iconScale(placed.coordinates) ?: 1f)
                scaleX = combined
                scaleY = combined
                rotationZ = jiggleRotation?.value ?: 0f
            }
            .instantPress(pressedState)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    if (enableHaptics) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    onClick(placed.rootRect())
                },
                onLongClick = {
                    if (enableHaptics && !isJiggleMode) {
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    }
                    onLongClick(placed.rootRect())
                }
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top
    ) {
        Box(
            modifier = Modifier.size(iconSize),
            contentAlignment = Alignment.Center
        ) {
            IosIconTile(
                bitmap = bitmap,
                fallbackLetter = app.label.firstOrNull()?.uppercase() ?: "?",
                iconStyle = iconStyle,
                tintColor = tintColor,
                glassIntensity = glassIntensity,
                size = iconSize,
                liveIconType = liveType,
                modifier = Modifier.onGloballyPositioned { coords ->
                    placed.coordinates = coords
                }
            )

            // Red iOS notification badge (hidden during jiggle mode)
            if (badgeCount > 0 && !isJiggleMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 5.dp, y = (-5).dp)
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

            if (isChosen) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 5.dp, y = 5.dp)
                        .size(24.dp)
                        .background(GlassPalette.AccentBlue, CircleShape)
                        .border(1.5.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Check, "Elegida", tint = Color.White, modifier = Modifier.size(15.dp))
                }
            }

            // Frosted Liquid Glass "-" remove button during Jiggle Mode
            if (isJiggleMode && onRemoveInJiggle != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset(x = (-5).dp, y = (-5).dp)
                        .size(22.dp)
                        .shadow(3.dp, CircleShape)
                        .clip(CircleShape)
                        .background(Color(0xE0D8DCE6))
                        .border(0.8.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                        .combinedClickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onRemoveInJiggle(placed.rootRect()) }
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
            // [labelColor] is for icons on a panel, where the wallpaper has no say
            val isLightBg = labelColor == null && com.glassos.launcher.system.LocalWallpaperEnv.current.isLightWallpaper
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = app.label,
                color = labelColor ?: if (isLightBg) Color(0xFF14171F) else Color.White,
                fontSize = 11.5.sp * LocalLabelScale.current,
                lineHeight = 14.sp * LocalLabelScale.current,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                style = TextStyle(
                    shadow = if (labelColor != null) null else Shadow(
                        color = if (isLightBg) Color.White.copy(alpha = 0.72f) else Color.Black.copy(alpha = 0.78f),
                        offset = Offset(0f, 1.5f),
                        blurRadius = 8f
                    )
                ),
                modifier = Modifier
                    .widthIn(max = iconSize + 24.dp)
                    .padding(horizontal = 2.dp)
            )
        }
    }
}

/**
 * Pure squircle icon tile with studio-grade Apple iOS 26 material craft:
 * - Natural (default): razor-sharp full-bleed squircle, zero clunky borders, soft ambient depth.
 * - Cristal 26: slightly translucent artwork with a glass rim.
 * - Dark / Tinted: authentic deep obsidian & high-contrast monochrome glass.
 */
@Composable
fun IosIconTile(
    bitmap: ImageBitmap?,
    fallbackLetter: String,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float,
    size: Dp,
    liveIconType: LiveIosIconType? = null,
    modifier: Modifier = Modifier
) {
    val tintFilter = remember(iconStyle, tintColor) {
        when (iconStyle) {
            IconStyle.TINTED -> {
                val sat = ColorMatrix().apply { setToSaturation(0.08f) }
                val r = tintColor.red
                val g = tintColor.green
                val b = tintColor.blue
                val scale = ColorMatrix(
                    floatArrayOf(
                        r * 0.92f + 0.14f, 0f, 0f, 0f, 4f,
                        0f, g * 0.92f + 0.14f, 0f, 0f, 4f,
                        0f, 0f, b * 0.92f + 0.14f, 0f, 4f,
                        0f, 0f, 0f, 0.96f, 0f
                    )
                )
                // Grey first and then the colour; the other way round the colour was washed out again
                scale.timesAssign(sat)
                ColorFilter.colorMatrix(scale)
            }
            IconStyle.DARK -> {
                val dim = ColorMatrix(
                    floatArrayOf(
                        0.84f, 0f, 0f, 0f, -12f,
                        0f, 0.84f, 0f, 0f, -12f,
                        0f, 0f, 0.84f, 0f, -12f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                ColorFilter.colorMatrix(dim)
            }
            IconStyle.LIQUID_GLASS -> {
                val glassMatrix = ColorMatrix(
                    floatArrayOf(
                        1.05f, 0f, 0f, 0f, 4f,
                        0f, 1.05f, 0f, 0f, 4f,
                        0f, 0f, 1.05f, 0f, 4f,
                        0f, 0f, 0f, 0.88f, 0f
                    )
                )
                ColorFilter.colorMatrix(glassMatrix)
            }
            IconStyle.CLASSIC -> null
        }
    }

    val tileBackground = when (iconStyle) {
        IconStyle.CLASSIC -> if (bitmap != null || liveIconType != null) Color.Transparent else Color(0x33FFFFFF)
        IconStyle.LIQUID_GLASS -> Color(0x22FFFFFF)
        IconStyle.DARK -> GlassPalette.DarkTileBg
        IconStyle.TINTED -> Color(0xFF141822)
    }

    val borderBrush = remember(iconStyle, tintColor, glassIntensity) {
        when (iconStyle) {
            IconStyle.CLASSIC -> null
            IconStyle.LIQUID_GLASS -> Brush.linearGradient(
                0.0f to Color.White.copy(alpha = 0.62f),
                0.40f to Color.White.copy(alpha = 0.12f),
                0.70f to Color.White.copy(alpha = 0.10f),
                1.0f to Color.White.copy(alpha = 0.38f)
            )
            IconStyle.TINTED -> Brush.linearGradient(
                0.0f to tintColor.copy(alpha = 0.56f),
                0.5f to Color.White.copy(alpha = 0.12f),
                1.0f to tintColor.copy(alpha = 0.32f)
            )
            IconStyle.DARK -> Brush.linearGradient(
                0.0f to Color.White.copy(alpha = 0.18f),
                1.0f to Color.White.copy(alpha = 0.05f)
            )
        }
    }

    // Icons are never lenses, cast no shadow and are never clipped: the bitmap already carries its
    // squircle, so a normal icon costs a single textured quad per frame.
    Box(
        modifier = modifier
            .size(size)
            .drawWithCache {
                val topOpticalSheen = when (iconStyle) {
                    IconStyle.LIQUID_GLASS -> Brush.verticalGradient(
                        0.0f to Color.White.copy(alpha = 0.10f),
                        0.40f to Color.Transparent,
                        1.0f to Color.Transparent
                    )
                    IconStyle.TINTED -> Brush.verticalGradient(
                        0.0f to tintColor.copy(alpha = 0.16f),
                        0.45f to Color.Transparent,
                        1.0f to Color.Black.copy(alpha = 0.12f)
                    )
                    IconStyle.DARK -> Brush.verticalGradient(
                        0.0f to Color.White.copy(alpha = 0.07f),
                        0.35f to Color.Transparent,
                        1.0f to Color.Black.copy(alpha = 0.08f)
                    )
                    IconStyle.CLASSIC -> null
                }
                val outline = DefaultSquircleShape.createOutline(this.size, layoutDirection, this)
                val rimWidth = when (iconStyle) {
                    IconStyle.LIQUID_GLASS -> 0.8.dp
                    else -> 0.6.dp
                }.toPx()
                onDrawWithContent {
                    if (tileBackground.alpha > 0f) drawOutline(outline, tileBackground)
                    drawContent()
                    if (topOpticalSheen != null) drawOutline(outline, topOpticalSheen)
                    if (borderBrush != null) drawOutline(outline, borderBrush, style = Stroke(rimWidth))
                }
            }
            .then(if (liveIconType != null) Modifier.clip(DefaultSquircleShape) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        when {
            liveIconType == LiveIosIconType.CALENDAR -> {
                LiveCalendarIconTile(iconStyle = iconStyle, tintColor = tintColor, size = size)
            }
            liveIconType == LiveIosIconType.CLOCK -> {
                LiveClockIconTile(iconStyle = iconStyle, tintColor = tintColor, size = size)
            }
            bitmap != null -> {
                val insetPadding = if (iconStyle == IconStyle.DARK) size * 0.06f else 0.dp
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    colorFilter = tintFilter,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(insetPadding)
                )
            }
            else -> {
                Text(
                    text = fallbackLetter,
                    color = Color.White,
                    fontSize = (size.value * 0.36f).sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun LiveCalendarIconTile(iconStyle: IconStyle, tintColor: Color, size: Dp) {
    // Only Calendar icon subscribes to LocalSystemSnapshot -> 0 recompositions on other icons!
    val dt = LocalSystemSnapshot.current.dateTime
    val weekday = remember(dt.dayOfYear) {
        dt.format(ShortWeekdayFmt).replace(".", "").uppercase()
    }
    val isDarkOrGlass = iconStyle == IconStyle.DARK || iconStyle == IconStyle.TINTED
    val bg = when (iconStyle) {
        IconStyle.DARK -> Color(0xFF1C1C1E)
        IconStyle.TINTED -> Color(0xFF141822)
        IconStyle.LIQUID_GLASS -> Color(0xE8F7F9FC)
        IconStyle.CLASSIC -> Color.White
    }
    val accent = if (iconStyle == IconStyle.TINTED) tintColor else Color(0xFFFF3B30)
    val dayColor = if (isDarkOrGlass) Color.White else Color(0xFF111318)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = (size.value * 0.03f).dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = weekday,
                color = accent,
                fontSize = (size.value * 0.18f).sp,
                // The theme's fixed line height would push the number out of small tiles
                lineHeight = (size.value * 0.414f).sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.4.sp,
                maxLines = 1
            )
        }
        Text(
            text = dt.dayOfMonth.toString(),
            color = dayColor,
            fontSize = (size.value * 0.46f).sp,
            fontWeight = FontWeight.Light,
            lineHeight = (size.value * 0.48f).sp,
            maxLines = 1
        )
    }
}

@Composable
private fun LiveClockIconTile(iconStyle: IconStyle, tintColor: Color, size: Dp) {
    val dt = LocalSystemSnapshot.current.dateTime
    val outerBg = if (iconStyle == IconStyle.DARK || iconStyle == IconStyle.TINTED) Color(0xFF14151A) else Color(0xFF1C1C1E)
    val dialColor = if (iconStyle == IconStyle.DARK || iconStyle == IconStyle.TINTED) Color(0xFF282A32) else Color.White
    val handColor = if (iconStyle == IconStyle.DARK) Color.White else if (iconStyle == IconStyle.TINTED) tintColor else Color(0xFF111318)
    val accentHand = if (iconStyle == IconStyle.TINTED) tintColor else Color(0xFFFF9500)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(outerBg),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size * 0.82f)) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val radius = this.size.minDimension / 2f

            drawCircle(color = dialColor, radius = radius, center = center)

            for (i in 0 until 12) {
                val rad = (i * 30.0 - 90.0) * PI / 180.0
                val isMajor = i % 3 == 0
                val r1 = radius * if (isMajor) 0.72f else 0.80f
                val r2 = radius * 0.90f
                drawLine(
                    color = handColor.copy(alpha = if (isMajor) 0.90f else 0.45f),
                    start = Offset(center.x + (r1 * cos(rad)).toFloat(), center.y + (r1 * sin(rad)).toFloat()),
                    end = Offset(center.x + (r2 * cos(rad)).toFloat(), center.y + (r2 * sin(rad)).toFloat()),
                    strokeWidth = if (isMajor) 2.2f else 1.2f,
                    cap = StrokeCap.Round
                )
            }

            // Hour hand
            val hRad = (((dt.hour % 12) + dt.minute / 60.0) * 30.0 - 90.0) * PI / 180.0
            drawLine(
                color = handColor,
                start = center,
                end = Offset(
                    center.x + (radius * 0.46f * cos(hRad)).toFloat(),
                    center.y + (radius * 0.46f * sin(hRad)).toFloat()
                ),
                strokeWidth = 3.6f,
                cap = StrokeCap.Round
            )

            // Minute hand
            val mRad = (dt.minute * 6.0 - 90.0) * PI / 180.0
            drawLine(
                color = handColor,
                start = center,
                end = Offset(
                    center.x + (radius * 0.68f * cos(mRad)).toFloat(),
                    center.y + (radius * 0.68f * sin(mRad)).toFloat()
                ),
                strokeWidth = 2.6f,
                cap = StrokeCap.Round
            )

            // Signature iOS orange center dot
            drawCircle(color = accentHand, radius = 3.2f, center = center)
        }
    }
}
