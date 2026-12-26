package com.glassos.launcher.ui.widgets

import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassos.launcher.data.BuiltInWidgetType
import com.glassos.launcher.data.HomeWidgetItem
import com.glassos.launcher.data.WidgetSize
import com.glassos.launcher.system.SystemSnapshot
import com.glassos.launcher.ui.theme.GlassPalette
import com.glassos.launcher.ui.theme.LiquidGlassSurface
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val SpanishLocale = Locale("es", "MX")
private val TimeFmt = DateTimeFormatter.ofPattern("HH:mm", SpanishLocale)
private val DayNameFmt = DateTimeFormatter.ofPattern("EEEE", SpanishLocale)
private val ShortDateFmt = DateTimeFormatter.ofPattern("EEE, d MMM", SpanishLocale)
private val MonthYearFmt = DateTimeFormatter.ofPattern("MMMM yyyy", SpanishLocale)

@Composable
fun IosWidgetCard(
    widget: HomeWidgetItem,
    snapshot: SystemSnapshot,
    glassIntensity: Float,
    isJiggleMode: Boolean,
    onRemove: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val widgetHeight = 152.dp

    Box(modifier = modifier.height(widgetHeight)) {
        LiquidGlassSurface(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick
                ),
            shape = RoundedCornerShape(26.dp),
            intensity = (glassIntensity + 0.14f).coerceAtMost(1f),
            elevation = 10.dp
        ) {
            when (widget.type) {
                BuiltInWidgetType.SMART_STACK -> SmartStackWidgetContent(snapshot)
                BuiltInWidgetType.CLOCK -> ClockWidgetContent(snapshot, widget.size)
                BuiltInWidgetType.CALENDAR -> CalendarWidgetContent(snapshot, widget.size)
                BuiltInWidgetType.BATTERY -> BatteryWidgetContent(snapshot, widget.size)
                BuiltInWidgetType.NOTE -> NoteWidgetContent(widget.noteText)
            }
        }

        if (isJiggleMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = (-4).dp, y = (-4).dp)
                    .size(24.dp)
                    .shadow(4.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Color(0xE6D8DCE6))
                    .border(1.dp, Color.White, CircleShape)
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

@Composable
private fun SmartStackWidgetContent(snapshot: SystemSnapshot) {
    val dt = snapshot.dateTime
    val greeting = when (dt.hour) {
        in 5..11 -> "Buenos días"
        in 12..18 -> "Buenas tardes"
        else -> "Buenas noches"
    }
    val timeText = remember(dt.hour, dt.minute) { dt.format(TimeFmt) }
    val dateText = remember(dt.dayOfYear) {
        dt.format(ShortDateFmt).replaceFirstChar { it.uppercase() }
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = greeting.uppercase(),
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.1.sp,
                maxLines = 1
            )
            Text(
                text = timeText,
                color = Color.White,
                fontSize = 42.sp,
                fontWeight = FontWeight.Light,
                letterSpacing = (-1.5).sp,
                maxLines = 1
            )
            Text(
                text = dateText,
                color = Color.White.copy(alpha = 0.88f),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Mini Liquid Glass Battery Gauge on right
        BatteryRing(
            percent = snapshot.batteryPercent,
            isCharging = snapshot.isCharging,
            ringSize = 74.dp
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
            val radius = this.size.minDimension / 2f - 4f

            // Subtle frosted dial circle
            drawCircle(
                color = Color.White.copy(alpha = 0.12f),
                radius = radius,
                center = center
            )

            // 12 hour tick marks
            for (i in 0 until 12) {
                val angleRad = (i * 30.0 - 90.0) * PI / 180.0
                val isCardinal = i % 3 == 0
                val innerR = radius - if (isCardinal) 13f else 8f
                val outerR = radius - 3f
                drawLine(
                    color = Color.White.copy(alpha = if (isCardinal) 0.95f else 0.45f),
                    start = Offset(
                        center.x + (innerR * cos(angleRad)).toFloat(),
                        center.y + (innerR * sin(angleRad)).toFloat()
                    ),
                    end = Offset(
                        center.x + (outerR * cos(angleRad)).toFloat(),
                        center.y + (outerR * sin(angleRad)).toFloat()
                    ),
                    strokeWidth = if (isCardinal) 3.2f else 1.8f,
                    cap = StrokeCap.Round
                )
            }

            // Hour hand
            val hourAngle = (((dt.hour % 12) + dt.minute / 60.0) * 30.0 - 90.0) * PI / 180.0
            drawLine(
                color = Color.White,
                start = center,
                end = Offset(
                    center.x + (radius * 0.50f * cos(hourAngle)).toFloat(),
                    center.y + (radius * 0.50f * sin(hourAngle)).toFloat()
                ),
                strokeWidth = 5.5f,
                cap = StrokeCap.Round
            )

            // Minute hand
            val minAngle = (dt.minute * 6.0 - 90.0) * PI / 180.0
            drawLine(
                color = GlassPalette.AccentCyan,
                start = center,
                end = Offset(
                    center.x + (radius * 0.72f * cos(minAngle)).toFloat(),
                    center.y + (radius * 0.72f * sin(minAngle)).toFloat()
                ),
                strokeWidth = 3.8f,
                cap = StrokeCap.Round
            )

            // Center pivot
            drawCircle(color = Color.White, radius = 4.5f, center = center)
        }

        if (size == WidgetSize.MEDIUM_4X2) {
            Column(horizontalAlignment = Alignment.Start) {
                Text(
                    text = "HORA LOCAL",
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp
                )
                Text(
                    text = timeText,
                    color = Color.White,
                    fontSize = 40.sp,
                    fontWeight = FontWeight.Light
                )
                Text(
                    text = dt.format(DayNameFmt).replaceFirstChar { it.uppercase() },
                    color = GlassPalette.AccentCyan,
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
                color = Color(0xFFFF453A),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                maxLines = 1
            )
            Text(
                text = dt.dayOfMonth.toString(),
                color = Color.White,
                fontSize = 54.sp,
                fontWeight = FontWeight.Light,
                lineHeight = 54.sp
            )
            Text(
                text = monthYear,
                color = Color.White.copy(alpha = 0.75f),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    } else {
        val ym = remember(dt.year, dt.monthValue) { YearMonth.of(dt.year, dt.monthValue) }
        val firstDayOffset = remember(ym) { (ym.atDay(1).dayOfWeek.value - 1) } // Mon=0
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
                    fontWeight = FontWeight.Light
                )
                Text(
                    text = monthYear,
                    color = Color.White.copy(alpha = 0.78f),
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
                            color = Color.White.copy(alpha = 0.52f),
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
                                            color = Color.White.copy(alpha = if (isToday) 1f else 0.85f),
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
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (size == WidgetSize.MEDIUM_4X2) Arrangement.SpaceBetween else Arrangement.Center
    ) {
        BatteryRing(
            percent = snapshot.batteryPercent,
            isCharging = snapshot.isCharging,
            ringSize = 86.dp
        )

        if (size == WidgetSize.MEDIUM_4X2) {
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Google Pixel",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (snapshot.isCharging) "Cargando • ${snapshot.batteryPercent}%" else "Batería al ${snapshot.batteryPercent}%",
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 13.5.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Modo ultra eficiente activo",
                    color = GlassPalette.BatteryGreen,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium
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
            val strokePx = 7.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            drawArc(
                color = Color.White.copy(alpha = 0.16f),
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
                tint = if (isCharging) GlassPalette.BatteryGreen else Color.White.copy(alpha = 0.90f),
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "$percent%",
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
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
                .background(Color(0x66FF9F0A))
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
            color = Color.White.copy(alpha = 0.92f),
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
