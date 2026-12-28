package com.glassos.launcher.ui.widgets

import android.os.Build
import android.widget.FrameLayout
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.glassos.launcher.data.BuiltInWidgetType
import com.glassos.launcher.data.HomeWidgetItem
import com.glassos.launcher.data.WidgetSize
import com.glassos.launcher.system.LiveMediaControllerHolder
import com.glassos.launcher.system.LiveMediaState
import com.glassos.launcher.system.LiveWeatherState
import com.glassos.launcher.system.LocalAppWidgetHostManager
import com.glassos.launcher.system.SystemSnapshot
import com.glassos.launcher.ui.theme.GlassPalette
import com.glassos.launcher.ui.theme.LiquidGlassSurface
import com.glassos.launcher.ui.theme.liquidPress
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val SpanishLocale = Locale("es", "MX")
private val TimeFmt = DateTimeFormatter.ofPattern("HH:mm", SpanishLocale)
private val DayNameFmt = DateTimeFormatter.ofPattern("EEEE", SpanishLocale)
private val MonthYearFmt = DateTimeFormatter.ofPattern("MMMM yyyy", SpanishLocale)

@Composable
fun IosWidgetCard(
    widget: HomeWidgetItem,
    snapshot: SystemSnapshot,
    weather: LiveWeatherState,
    mediaState: LiveMediaState,
    mediaController: LiveMediaControllerHolder,
    glassIntensity: Float,
    isJiggleMode: Boolean,
    onRemove: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(26.dp)

    Box(modifier = modifier) {
        when (widget.type) {
            BuiltInWidgetType.ANDROID_WIDGET -> {
                RealAndroidWidgetCard(
                    appWidgetId = widget.appWidgetId,
                    shape = shape,
                    glassIntensity = glassIntensity
                )
            }
            BuiltInWidgetType.SMART_STACK -> {
                Weather26WidgetCard(
                    weather = weather,
                    size = widget.size,
                    shape = shape,
                    onClick = onClick
                )
            }
            BuiltInWidgetType.MEDIA -> {
                LiveMusicWidgetCard(
                    mediaState = mediaState,
                    controller = mediaController,
                    size = widget.size,
                    shape = shape,
                    onClick = onClick
                )
            }
            else -> {
                LiquidGlassSurface(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onClick
                        ),
                    shape = shape,
                    intensity = glassIntensity,
                    elevation = 8.dp
                ) {
                    when (widget.type) {
                        BuiltInWidgetType.CLOCK -> ClockWidgetContent(snapshot, widget.size)
                        BuiltInWidgetType.CALENDAR -> CalendarWidgetContent(snapshot, widget.size)
                        BuiltInWidgetType.BATTERY -> BatteryWidgetContent(snapshot, widget.size)
                        BuiltInWidgetType.NOTE -> NoteWidgetContent(widget.noteText)
                        else -> Unit
                    }
                }
            }
        }

        if (isJiggleMode) {
            // While editing, touches move the widget instead of using it
            if (widget.type == BuiltInWidgetType.ANDROID_WIDGET) Box(
                Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null) {}
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = (-5).dp, y = (-5).dp)
                    .size(24.dp)
                    .shadow(4.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Color(0xE8E2E6F0))
                    .border(0.8.dp, Color.White, CircleShape)
                    .clickable(onClick = onRemove),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Remove,
                    contentDescription = "Quitar widget",
                    tint = Color(0xFF1C1C1E),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

/**
 * Native Android AppWidgetHostView embedded inside an iOS 26 continuous rounded container.
 */
@Composable
private fun RealAndroidWidgetCard(
    appWidgetId: Int?,
    shape: RoundedCornerShape,
    glassIntensity: Float
) {
    val hostManager = LocalAppWidgetHostManager.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            // No shadow: many widgets are see-through and it showed as a grey frame
            .clip(shape)
    ) {
        if (hostManager != null && appWidgetId != null) {
            AndroidView(
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        val hostView = hostManager.createHostView(ctx, appWidgetId)
                        if (hostView != null) {
                            addView(
                                hostView,
                                FrameLayout.LayoutParams(
                                    FrameLayout.LayoutParams.MATCH_PARENT,
                                    FrameLayout.LayoutParams.MATCH_PARENT
                                )
                            )
                            var lastW = -1
                            var lastH = -1
                            addOnLayoutChangeListener { _, l, t, r, b, _, _, _, _ ->
                                val wPx = r - l
                                val hPx = b - t
                                if (wPx > 0 && hPx > 0 && (wPx != lastW || hPx != lastH)) {
                                    lastW = wPx
                                    lastH = hPx
                                    val density = ctx.resources.displayMetrics.density.coerceAtLeast(1f)
                                    val wDp = wPx / density
                                    val hDp = hPx / density
                                    runCatching {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                            hostView.updateAppWidgetSize(
                                                android.os.Bundle.EMPTY,
                                                listOf(android.util.SizeF(wDp, hDp))
                                            )
                                        } else {
                                            @Suppress("DEPRECATION")
                                            hostView.updateAppWidgetSize(
                                                null, wDp.toInt(), hDp.toInt(), wDp.toInt(), hDp.toInt()
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            LiquidGlassSurface(
                modifier = Modifier.fillMaxSize(),
                shape = shape,
                intensity = glassIntensity
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Widget no disponible",
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

/**
 * Authentic 2026 Apple Weather Atmospheric Widget with dynamic sky gradient & live forecast.
 */
@Composable
private fun Weather26WidgetCard(
    weather: LiveWeatherState,
    size: WidgetSize,
    shape: RoundedCornerShape,
    onClick: () -> Unit
) {
    val skyColors = remember(weather.isDay, weather.weatherCode) {
        when {
            !weather.isDay -> listOf(Color(0x8C141F3E), Color(0x8C263A6A), Color(0x8C3D558B))
            weather.weatherCode >= 61 -> listOf(Color(0x8C3B526E), Color(0x8C56718E), Color(0x8C6D87A3))
            weather.weatherCode in 2..3 -> listOf(Color(0x8C2872C6), Color(0x8C5497DC), Color(0x8C80B8EC))
            else -> listOf(Color(0x8C1B76E3), Color(0x8C409CF5), Color(0x8C74BEFF))
        }
    }

    LiquidGlassSurface(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        shape = shape,
        elevation = 8.dp
    ) {
        // The sky is a tint over the glass, so the wallpaper still shows through
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(skyColors))
                .padding(16.dp)
        ) {
        if (size == WidgetSize.SMALL_2X2) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = weather.city,
                        color = Color.White,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Icon(
                        imageVector = Icons.Rounded.NearMe,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(11.dp)
                    )
                }
                Text(
                    text = weather.tempText,
                    color = Color.White,
                    fontSize = 46.sp,
                    fontWeight = FontWeight.Light,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    maxLines = 1
                )
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = weatherIconFor(weather.weatherCode, weather.isDay),
                            contentDescription = null,
                            tint = weatherTintFor(weather.weatherCode, weather.isDay),
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = weather.conditionLabel,
                            color = Color.White.copy(alpha = 0.92f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "Máx ${weather.highText}  Mín ${weather.lowText}",
                        color = Color.White.copy(alpha = 0.80f),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = weather.city,
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Rounded.NearMe,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                        Text(
                            text = weather.tempText,
                            color = Color.White,
                            fontSize = 44.sp,
                            fontWeight = FontWeight.Light,
                            lineHeight = 46.sp,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            maxLines = 1
                        )
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Icon(
                            imageVector = weatherIconFor(weather.weatherCode, weather.isDay),
                            contentDescription = null,
                            tint = weatherTintFor(weather.weatherCode, weather.isDay),
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = weather.conditionLabel,
                            color = Color.White.copy(alpha = 0.94f),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                        Text(
                            text = "Máx ${weather.highText} · Mín ${weather.lowText}",
                            color = Color.White.copy(alpha = 0.82f),
                            fontSize = 11.5.sp,
                            maxLines = 1
                        )
                    }
                }

                // Clean iOS 26 4-hour forecast strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.14f))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    weather.hourly.take(4).forEach { slot ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = slot.hourLabel,
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Icon(
                                imageVector = weatherIconFor(slot.weatherCode, weather.isDay),
                                contentDescription = null,
                                tint = weatherTintFor(slot.weatherCode, weather.isDay),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "${slot.tempC}°",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                }
            }
            }
        }
    }
}

private fun weatherIconFor(code: Int, isDay: Boolean): ImageVector = when {
    code >= 95 -> Icons.Rounded.Thunderstorm
    code in 51..82 -> Icons.Rounded.WaterDrop
    code in 2..48 -> Icons.Rounded.Cloud
    !isDay -> Icons.Rounded.NightsStay
    else -> Icons.Rounded.WbSunny
}

private fun weatherTintFor(code: Int, isDay: Boolean): Color = when {
    code >= 95 -> Color(0xFFFFD60A)
    code in 51..82 -> Color(0xFFA8E1FF)
    code in 2..48 -> Color.White
    !isDay -> Color(0xFFE6EEFF)
    else -> Color(0xFFFFD60A)
}

/**
 * Authentic 2026 Live Now Playing / Apple Music Widget with blurred real album art & glass controls.
 */
@Composable
private fun LiveMusicWidgetCard(
    mediaState: LiveMediaState,
    controller: LiveMediaControllerHolder,
    size: WidgetSize,
    shape: RoundedCornerShape,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .shadow(10.dp, shape, ambientColor = Color.Black.copy(alpha = 0.22f))
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(Color(0xE8FA2D48), Color(0xE8B41E5A), Color(0xE8411648))
                )
            )
            .border(
                width = 0.75.dp,
                brush = Brush.linearGradient(
                    0f to Color.White.copy(alpha = 0.65f),
                    0.5f to Color.White.copy(alpha = 0.16f),
                    1f to Color.White.copy(alpha = 0.36f)
                ),
                shape = shape
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
    ) {
        // Real blurred album art backdrop when playing!
        if (mediaState.albumArt != null) {
            Image(
                bitmap = mediaState.albumArt,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(26.dp)
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.34f))
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Crisp album cover tile
                Box(
                    modifier = Modifier
                        .size(if (size == WidgetSize.SMALL_2X2) 48.dp else 62.dp)
                        .shadow(8.dp, RoundedCornerShape(14.dp))
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.20f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (mediaState.albumArt != null) {
                        Image(
                            bitmap = mediaState.albumArt,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (mediaState.isPlaying) "REPRODUCIENDO" else "MÚSICA",
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        maxLines = 1
                    )
                    Text(
                        text = mediaState.title,
                        color = Color.White,
                        fontSize = if (size == WidgetSize.SMALL_2X2) 14.sp else 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (mediaState.artist.isNotBlank()) {
                        Text(
                            text = mediaState.artist,
                            color = Color.White.copy(alpha = 0.80f),
                            fontSize = 12.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Liquid Glass transport controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = if (size == WidgetSize.SMALL_2X2) Arrangement.SpaceBetween else Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MediaGlassButton(
                    icon = Icons.Rounded.SkipPrevious,
                    onClick = { controller.skipPrevious() }
                )
                MediaGlassButton(
                    icon = if (mediaState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    emphasized = true,
                    onClick = { controller.togglePlayPause() }
                )
                MediaGlassButton(
                    icon = Icons.Rounded.SkipNext,
                    onClick = { controller.skipNext() }
                )
            }
        }
    }
}

@Composable
private fun MediaGlassButton(
    icon: ImageVector,
    emphasized: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(if (emphasized) 42.dp else 36.dp)
            .liquidPress(shape = CircleShape, onClick = onClick)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = if (emphasized) 0.30f else 0.16f))
            .border(
                width = 0.75.dp,
                brush = Brush.linearGradient(
                    0f to Color.White.copy(alpha = 0.78f),
                    0.5f to Color.White.copy(alpha = 0.16f),
                    1f to Color.White.copy(alpha = 0.52f)
                ),
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(if (emphasized) 24.dp else 20.dp)
        )
    }
}

@Composable
private fun ClockWidgetContent(snapshot: SystemSnapshot, size: WidgetSize) {
    val dt = snapshot.dateTime
    val timeText = remember(dt.hour, dt.minute) { dt.format(TimeFmt) }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        Canvas(modifier = Modifier.size(114.dp)) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val radius = this.size.minDimension / 2f - 3f

            drawCircle(
                color = Color.White.copy(alpha = 0.22f),
                radius = radius,
                center = center
            )

            for (i in 0 until 12) {
                val angleRad = (i * 30.0 - 90.0) * PI / 180.0
                val isCardinal = i % 3 == 0
                val innerR = radius - if (isCardinal) 12f else 7f
                val outerR = radius - 3f
                drawLine(
                    color = Color.White.copy(alpha = if (isCardinal) 0.96f else 0.55f),
                    start = Offset(
                        center.x + (innerR * cos(angleRad)).toFloat(),
                        center.y + (innerR * sin(angleRad)).toFloat()
                    ),
                    end = Offset(
                        center.x + (outerR * cos(angleRad)).toFloat(),
                        center.y + (outerR * sin(angleRad)).toFloat()
                    ),
                    strokeWidth = if (isCardinal) 3.0f else 1.6f,
                    cap = StrokeCap.Round
                )
            }

            val hourAngle = (((dt.hour % 12) + dt.minute / 60.0) * 30.0 - 90.0) * PI / 180.0
            drawLine(
                color = Color.White,
                start = center,
                end = Offset(
                    center.x + (radius * 0.48f * cos(hourAngle)).toFloat(),
                    center.y + (radius * 0.48f * sin(hourAngle)).toFloat()
                ),
                strokeWidth = 5.0f,
                cap = StrokeCap.Round
            )

            val minAngle = (dt.minute * 6.0 - 90.0) * PI / 180.0
            drawLine(
                color = Color(0xFFFF9F0A),
                start = center,
                end = Offset(
                    center.x + (radius * 0.72f * cos(minAngle)).toFloat(),
                    center.y + (radius * 0.72f * sin(minAngle)).toFloat()
                ),
                strokeWidth = 3.2f,
                cap = StrokeCap.Round
            )

            drawCircle(color = Color.White, radius = 4.2f, center = center)
        }

        if (size == WidgetSize.MEDIUM_4X2) {
            Column(horizontalAlignment = Alignment.Start) {
                Text(
                    text = "HORA LOCAL",
                    color = Color.White.copy(alpha = 0.75f),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp
                )
                Text(
                    text = timeText,
                    color = Color.White,
                    fontSize = 42.sp,
                    fontWeight = FontWeight.Light,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
                Text(
                    text = dt.format(DayNameFmt).replaceFirstChar { it.uppercase() },
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun CalendarWidgetContent(snapshot: SystemSnapshot, size: WidgetSize) {
    val dt = snapshot.dateTime
    val dayName = remember(dt.dayOfYear) { dt.format(DayNameFmt).uppercase() }
    val monthYear = remember(dt.monthValue, dt.year) {
        dt.format(MonthYearFmt).replaceFirstChar { it.uppercase() }
    }

    if (size == WidgetSize.SMALL_2X2) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = dayName,
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                maxLines = 1
            )
            Text(
                text = dt.dayOfMonth.toString(),
                color = Color.White,
                fontSize = 54.sp,
                fontWeight = FontWeight.Light,
                lineHeight = 54.sp,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
            Text(
                text = monthYear,
                color = Color.White.copy(alpha = 0.84f),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    } else {
        val ym = remember(dt.year, dt.monthValue) { YearMonth.of(dt.year, dt.monthValue) }
        val firstDayOffset = remember(ym) { (ym.atDay(1).dayOfWeek.value - 1) }
        val daysInMonth = ym.lengthOfMonth()

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(0.42f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = dayName,
                    color = Color(0xFFFF453A),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Text(
                    text = dt.dayOfMonth.toString(),
                    color = Color.White,
                    fontSize = 48.sp,
                    fontWeight = FontWeight.Light,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
                Text(
                    text = monthYear,
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 12.sp,
                    maxLines = 1
                )
            }

            Column(
                modifier = Modifier.weight(0.58f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                val headers = listOf("L", "M", "X", "J", "V", "S", "D")
                Row(modifier = Modifier.fillMaxWidth()) {
                    headers.forEach { h ->
                        Text(
                            text = h,
                            color = Color.White.copy(alpha = 0.62f),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                val totalCells = firstDayOffset + daysInMonth
                val rows = ((totalCells + 6) / 7).coerceAtMost(6)
                for (r in 0 until rows) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        for (c in 0 until 7) {
                            val dayNum = r * 7 + c - firstDayOffset + 1
                            val isToday = dayNum == dt.dayOfMonth
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(17.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (dayNum in 1..daysInMonth) {
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(if (isToday) Color(0xFFFF453A) else Color.Transparent),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = dayNum.toString(),
                                            color = Color.White.copy(alpha = if (isToday) 1f else 0.88f),
                                            fontSize = 9.5.sp,
                                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BatteryWidgetContent(snapshot: SystemSnapshot, size: WidgetSize) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (size == WidgetSize.MEDIUM_4X2) Arrangement.SpaceBetween else Arrangement.Center
    ) {
        BatteryRing(
            percent = snapshot.batteryPercent,
            isCharging = snapshot.isCharging,
            ringSize = 84.dp
        )

        if (size == WidgetSize.MEDIUM_4X2) {
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "BATERÍAS",
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.9.sp
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "Google Pixel",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (snapshot.isCharging) "Cargando · ${snapshot.batteryPercent}%" else "${snapshot.batteryPercent}% disponible",
                    color = Color.White.copy(alpha = 0.86f),
                    fontSize = 13.5.sp,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }
        }
    }
}

@Composable
private fun BatteryRing(
    percent: Int,
    isCharging: Boolean,
    ringSize: androidx.compose.ui.unit.Dp
) {
    val ringColor = when {
        isCharging -> GlassPalette.BatteryGreen
        percent <= 15 -> GlassPalette.BadgeRed
        percent <= 28 -> GlassPalette.BatteryYellow
        else -> GlassPalette.BatteryGreen
    }
    val sweep = (percent.coerceIn(0, 100) / 100f) * 360f

    Box(
        modifier = Modifier.size(ringSize),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 6.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            drawArc(
                color = Color.White.copy(alpha = 0.22f),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            drawArc(
                color = ringColor,
                startAngle = -90f,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = if (isCharging) Icons.Rounded.Bolt else Icons.Rounded.Smartphone,
                contentDescription = null,
                tint = if (isCharging) GlassPalette.BatteryGreen else Color.White,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "$percent%",
                color = Color.White,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
        }
    }
}

@Composable
private fun NoteWidgetContent(noteText: String) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.horizontalGradient(listOf(Color(0xD8FFAA00), Color(0xD8FF9500))))
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.EditNote,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Notas",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        Text(
            text = noteText.ifBlank { "Toca para escribir una nota rápida…" },
            color = Color.White.copy(alpha = 0.94f),
            fontSize = 13.5.sp,
            lineHeight = 18.sp,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp)
        )
    }
}
