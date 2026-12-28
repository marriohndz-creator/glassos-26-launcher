package com.glassos.launcher.ui.widgets

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.glassos.launcher.data.BuiltInWidgetType
import com.glassos.launcher.data.HomeWidgetItem
import com.glassos.launcher.data.inPlaceOf
import com.glassos.launcher.system.LiveMediaControllerHolder
import com.glassos.launcher.system.LiveMediaState
import com.glassos.launcher.system.LiveWeatherState
import com.glassos.launcher.system.SystemSnapshot

/** Which widget of each pile is on top, so it stays there when the pile is moved or its page goes away. */
private val onTop = HashMap<String, Int>()

/** The one that can be seen, with the size of the pile. */
fun HomeWidgetItem.visibleMember(): HomeWidgetItem =
    members().let { it[(onTop[id] ?: 0).coerceIn(0, it.lastIndex)] }.inPlaceOf(this, emptyList())

/** An Android widget cannot be drawn twice. */
fun HomeWidgetItem.needsPicture() = visibleMember().type == BuiltInWidgetType.ANDROID_WIDGET

/** A widget, or several in the same place that change with a vertical swipe. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WidgetPile(
    widget: HomeWidgetItem,
    snapshot: SystemSnapshot,
    weather: LiveWeatherState,
    mediaState: LiveMediaState,
    mediaController: LiveMediaControllerHolder,
    glassIntensity: Float,
    isEditing: Boolean,
    onRemove: (HomeWidgetItem) -> Unit,
    onClick: (HomeWidgetItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val members = remember(widget) { widget.members().map { it.inPlaceOf(widget, emptyList()) } }

    @Composable
    fun Card(member: HomeWidgetItem) = IosWidgetCard(
        widget = member, snapshot = snapshot, weather = weather, mediaState = mediaState,
        mediaController = mediaController, glassIntensity = glassIntensity,
        onClick = { onClick(member) }, modifier = Modifier.fillMaxSize()
    )

    Box(modifier = modifier) {
        if (members.size == 1) Card(members.first()) else {
            val pager = rememberPagerState(initialPage = (onTop[widget.id] ?: 0).coerceIn(0, members.lastIndex)) { members.size }
            LaunchedEffect(pager, widget.id) { snapshotFlow { pager.currentPage }.collect { onTop[widget.id] = it } }
            VerticalPager(
                state = pager, flingBehavior = PagerDefaults.flingBehavior(pager, snapPositionalThreshold = 0.2f),
                key = { members.getOrNull(it)?.id ?: it }, pageSpacing = 10.dp,
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(26.dp))
            ) { page -> members.getOrNull(page)?.let { Card(it) } }
            Column(
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 5.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                members.indices.forEach { i ->
                    Box(Modifier.size(5.dp).graphicsLayer { alpha = if (pager.currentPage == i) 1f else 0.42f }.background(Color.White, CircleShape))
                }
            }
        }
        if (isEditing) {
            // While editing, touches move the widget or open its options instead of using it
            Box(
                Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null) { onClick(widget.visibleMember()) }
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart).offset(x = (-5).dp, y = (-5).dp).size(24.dp)
                    .shadow(4.dp, CircleShape).clip(CircleShape).background(Color(0xE8E2E6F0)).border(0.8.dp, Color.White, CircleShape)
                    .clickable { onRemove(widget.visibleMember()) },
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Rounded.Remove, "Quitar widget", tint = Color(0xFF1C1C1E), modifier = Modifier.size(16.dp)) }
        }
    }
}
