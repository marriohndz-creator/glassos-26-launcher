package com.glassos.launcher.ui.components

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
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
val LocalSystemSnapshot = compositionLocalOf { SystemSnapshot() }
val LocalIconBoundsRegistry = compositionLocalOf<MutableMap<String, Rect>?> { null }
val LocalLandingIconEvent = compositionLocalOf<LandingIconEvent?> { null }
val LocalLaunchingIconKey = compositionLocalOf<String?> { null }
val LocalOutgoingIconKey = compositionLocalOf<String?> { null }

private val ShortWeekdayFmt = DateTimeFormatter.ofPattern("EEE", Locale("es", "MX"))

@Composable
fun rememberAppIconBitmap(app: AppInfo, iconCache: IconCache): ImageBitmap? {
    val useIosPack = LocalIos26IconPackEnabled.current
    var bitmap by remember(app.key, useIosPack) { mutableStateOf(iconCache.getCached(app, useIosPack)) }
    LaunchedEffect(app.key, useIosPack) {
        if (bitmap == null) {
            bitmap = iconCache.loadIcon(app, useIosPack)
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
    iconSize: Dp = 62.dp,
    showLabel: Boolean = true,
    badgeCount: Int = 0,
    isJiggleMode: Boolean = false,
    enableHaptics: Boolean = true,
    onClick: (Rect?) -> Unit,
    onLongClick: (Rect?) -> Unit,
    onRemoveInJiggle: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val useIosPack = LocalIos26IconPackEnabled.current
    val boundsRegistry = LocalIconBoundsRegistry.current
    val landingEvent = LocalLandingIconEvent.current
    val isLiftingOff = LocalLaunchingIconKey.current == app.key
    val isOutgoingNative = LocalOutgoingIconKey.current == app.key
    val liveType = remember(app.packageName, useIosPack) {
        if (useIosPack) Ios26IconPack.liveIconTypeFor(app) else null
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = when {
            isOutgoingNative -> 0.84f
            isPressed -> 0.87f
            else -> 1f
        },
        animationSpec = if (isOutgoingNative) {
            androidx.compose.animation.core.spring(dampingRatio = 0.42f, stiffness = 400f)
        } else {
            IosMotion.tapBounce()
        },
        label = "iconPressScale"
    )
    // Smoothly dissolves the icon into Android's growing app window (iLauncher / iOS 26 style)
    val outgoingAlpha by animateFloatAsState(
        targetValue = if (isOutgoingNative) 0f else 1f,
        animationSpec = tween(durationMillis = 200),
        label = "iconOutgoingAlpha"
    )

    // Elastic landing catch on the exact icon of the app you just returned from
    val catchScale = remember { androidx.compose.animation.core.Animatable(1f) }
    val landingTriggerForThisApp = if (landingEvent?.appKey == app.key) landingEvent.triggerId else 0
    val isSubtleDock = landingEvent?.subtleDockBounce == true
    LaunchedEffect(landingTriggerForThisApp, isSubtleDock) {
        if (landingTriggerForThisApp > 0) {
            if (isSubtleDock) {
                // Crisp, subtle iOS dock-into-slot micro-settle right as the morph card finishes landing
                catchScale.snapTo(0.93f)
                catchScale.animateTo(
                    targetValue = 1f,
                    animationSpec = androidx.compose.animation.core.spring(
                        dampingRatio = 0.54f,
                        stiffness = 520f
                    )
                )
            } else {
                kotlinx.coroutines.delay(95)
                catchScale.snapTo(1.22f)
                catchScale.animateTo(
                    targetValue = 1f,
                    animationSpec = androidx.compose.animation.core.spring(
                        dampingRatio = 0.45f,
                        stiffness = 240f
                    )
                )
            }
        }
    }

    var rootRect by remember { mutableStateOf<Rect?>(null) }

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
                initialStartOffset = StartOffset(phaseOffset)
            ),
            label = "jiggleAngle"
        )
        angle
    } else {
        0f
    }

    val bitmap = if (liveType == null) rememberAppIconBitmap(app, iconCache) else null

    Column(
        modifier = modifier
            .graphicsLayer {
                val combined = pressScale * catchScale.value
                scaleX = combined
                scaleY = combined
                rotationZ = jiggleRotation
                alpha = if (isLiftingOff) 0f else outgoingAlpha
            }
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    if (enableHaptics) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    onClick(rootRect)
                },
                onLongClick = {
                    if (enableHaptics) {
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    }
                    onLongClick(rootRect)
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
                liveIconType = liveType,
                modifier = Modifier.onGloballyPositioned { coords ->
                    val b = coords.boundsInRoot()
                    val r = Rect(b.left.toInt(), b.top.toInt(), b.right.toInt(), b.bottom.toInt())
                    rootRect = r
                    if (r.width() > 0 && r.height() > 0) {
                        boundsRegistry?.put(app.key, r)
                    }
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
    liveIconType: LiveIosIconType? = null,
    modifier: Modifier = Modifier
) {
    val tintFilter = remember(iconStyle, tintColor) {
        when (iconStyle) {
            IconStyle.TINTED -> {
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
                val glassMatrix = ColorMatrix(
                    floatArrayOf(
                        1.04f, 0f, 0f, 0f, 6f,
                        0f, 1.04f, 0f, 0f, 6f,
                        0f, 0f, 1.04f, 0f, 6f,
                        0f, 0f, 0f, 0.90f, 0f
                    )
                )
                ColorFilter.colorMatrix(glassMatrix)
            }
            IconStyle.CLASSIC -> null
        }
    }

    val tileBackground = when (iconStyle) {
        IconStyle.LIQUID_GLASS -> if (bitmap != null || liveIconType != null) Color.Transparent else Color(0x33FFFFFF)
        IconStyle.DARK -> GlassPalette.DarkTileBg
        IconStyle.TINTED -> tintColor.copy(alpha = 0.24f)
        IconStyle.CLASSIC -> if (bitmap != null || liveIconType != null) Color.Transparent else Color(0x33FFFFFF)
    }

    val borderBrush = remember(iconStyle, tintColor, glassIntensity) {
        when (iconStyle) {
            IconStyle.LIQUID_GLASS -> Brush.linearGradient(
                0.0f to Color.White.copy(alpha = 0.85f),
                0.38f to Color.White.copy(alpha = 0.16f),
                0.78f to Color.White.copy(alpha = 0.08f),
                1.0f to Color.White.copy(alpha = 0.52f)
            )
            IconStyle.TINTED -> Brush.linearGradient(
                0.0f to tintColor.copy(alpha = 0.88f),
                0.5f to Color.White.copy(alpha = 0.22f),
                1.0f to tintColor.copy(alpha = 0.58f)
            )
            IconStyle.DARK -> Brush.linearGradient(
                0.0f to Color.White.copy(alpha = 0.28f),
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
                ambientColor = Color.Black.copy(alpha = 0.30f),
                spotColor = Color.Black.copy(alpha = 0.40f)
            )
            .clip(DefaultSquircleShape)
            .background(tileBackground)
            .drawWithCache {
                val gloss = Brush.verticalGradient(
                    0.0f to Color.White.copy(
                        alpha = when (iconStyle) {
                            IconStyle.LIQUID_GLASS -> 0.26f
                            IconStyle.TINTED -> 0.22f
                            IconStyle.DARK -> 0.10f
                            IconStyle.CLASSIC -> 0.10f
                        }
                    ),
                    0.42f to Color.White.copy(alpha = 0.01f),
                    1.0f to Color.Black.copy(alpha = 0.05f)
                )
                onDrawWithContent {
                    drawContent()
                    drawRect(brush = gloss)
                }
            }
            .border(
                width = if (iconStyle == IconStyle.LIQUID_GLASS) 1.2.dp else 0.75.dp,
                brush = borderBrush,
                shape = DefaultSquircleShape
            ),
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
                val insetPadding = if (iconStyle == IconStyle.DARK) size * 0.07f else 0.dp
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
                .padding(top = (size.value * 0.11f).dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = weekday,
                color = accent,
                fontSize = (size.value * 0.18f).sp,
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
