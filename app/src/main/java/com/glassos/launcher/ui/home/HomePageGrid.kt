package com.glassos.launcher.ui.home

import android.graphics.Rect
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import com.glassos.launcher.data.PersistedLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.glassos.launcher.data.AppInfo
import com.glassos.launcher.data.HomeGrid
import com.glassos.launcher.data.HomeItem
import com.glassos.launcher.data.HomeWidgetItem
import com.glassos.launcher.data.IconCache
import com.glassos.launcher.data.LauncherSettings
import com.glassos.launcher.system.LiveMediaControllerHolder
import com.glassos.launcher.system.LiveMediaState
import com.glassos.launcher.system.LiveWeatherState
import com.glassos.launcher.system.SystemSnapshot
import androidx.compose.runtime.CompositionLocalProvider
import com.glassos.launcher.ui.components.LocalLabelScale
import com.glassos.launcher.ui.components.IosAppIcon
import com.glassos.launcher.ui.components.IosFolderTile
import com.glassos.launcher.ui.theme.IosMotion
import com.glassos.launcher.ui.widgets.WidgetPile

/** One Home page. Every piece sits in its own cell and glides when that changes. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomePageGrid(
    pageIndex: Int,
    grid: HomeGrid,
    drag: HomeDrag,
    items: List<HomeItem>,
    widgets: List<HomeWidgetItem>,
    appsByKey: Map<String, AppInfo>,
    badgesByPackage: Map<String, Int>,
    snapshot: SystemSnapshot,
    weather: LiveWeatherState,
    mediaState: LiveMediaState,
    mediaController: LiveMediaControllerHolder,
    iconCache: IconCache,
    settings: LauncherSettings,
    isJiggleMode: Boolean,
    onLaunchApp: (AppInfo, Rect?) -> Unit,
    onLongPressApp: (AppInfo, Rect?) -> Unit,
    onOpenFolder: (String, Rect?) -> Unit,
    onLongPressFolder: (HomeItem.FolderSlot, Rect?) -> Unit,
    onLongPressEmpty: () -> Unit,
    onTapEmptyInJiggle: () -> Unit,
    onDoubleTapEmpty: () -> Unit,
    tintColor: Color,
    onRemoveAppInJiggle: (AppInfo, Rect?) -> Unit,
    onRemoveWidget: (String) -> Unit,
    onWidgetClick: (HomeWidgetItem) -> Unit,
    onHomeChanged: (PersistedLayout) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val iconSize = homeIconSize(settings)
    val showLabels = settings.showLabels && !settings.largeIcons

    DisposableEffect(pageIndex) { onDispose { drag.grids.remove(pageIndex) } }

    CompositionLocalProvider(LocalLabelScale provides settings.labelScale) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    if (isJiggleMode) onTapEmptyInJiggle()
                },
                onDoubleClick = if (isJiggleMode) null else onDoubleTapEmpty,
                onLongClick = {
                    if (settings.enableHaptics) {
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    }
                    onLongPressEmpty()
                }
            )
            .navigationBarsPadding()
            .padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 142.dp)
            .onGloballyPositioned { drag.grids[pageIndex] = it }
    ) {
        val cells = remember(constraints, grid, density, iconSize) {
            CellSizes(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat(), grid, density, iconSize)
        }

        // Where it would land
        val held = drag.held
        if (held != null && drag.mergeInto == null && !drag.isLanding) {
            val lead = held.cargo.widget
            val target = if (lead != null) {
                widgets.firstOrNull { it.id == lead.id }?.let { cells.widget(it) }
            } else {
                items.firstOrNull { it.id == held.cargo.items.first().id }?.spot?.let { cells.icon(it) }
            }
            if (target != null) Box(
                Modifier
                    .offset { IntOffset(target.left.toInt(), target.top.toInt()) }
                    .size(with(density) { target.width.toDp() }, with(density) { target.height.toDp() })
                    .border(
                        1.5.dp, Color.White.copy(alpha = 0.55f),
                        RoundedCornerShape(if (lead != null) 26.dp else iconSize * 0.27f)
                    )
            )
        }

        for (widget in widgets) {
            val rect = cells.widget(widget) ?: continue
            key(widget.id) {
                val isHeld = held?.cargo?.widget?.id == widget.id
                Placed(rect.left, rect.top, with(density) { rect.width.toDp() }, with(density) { rect.height.toDp() },
                    hidden = isHeld && drag.isCarryShown) {
                    WidgetPile(
                        widget = widget,
                        snapshot = snapshot,
                        weather = weather,
                        mediaState = mediaState,
                        mediaController = mediaController,
                        glassIntensity = settings.glassIntensity,
                        isEditing = isJiggleMode && !isHeld,
                        onRemove = { onRemoveWidget(it.id) },
                        onClick = onWidgetClick,
                        modifier = Modifier.fillMaxSize().then(
                            if (drag.mergeInto == widget.id) Modifier.border(3.dp, Color.White, RoundedCornerShape(26.dp)) else Modifier
                        )
                    )
                    if (isJiggleMode && !isHeld) ResizeHandle(widget, rect, drag, onHomeChanged)
                }
            }
        }

        for (item in items) {
            val spot = item.spot ?: continue
            key(item.id) {
                Placed(
                    spot.col * cells.width, spot.row * cells.height,
                    with(density) { cells.width.toDp() }, with(density) { cells.height.toDp() },
                    hidden = held != null && item.id in held.ids,
                    iconSize = iconSize, swollen = drag.mergeInto == item.id
                ) {
                    when (item) {
                        is HomeItem.AppSlot -> {
                            val app = appsByKey[item.appKey]
                            if (app != null) IosAppIcon(
                                app = app,
                                iconCache = iconCache,
                                iconStyle = settings.iconStyle,
                                tintColor = tintColor,
                                glassIntensity = settings.glassIntensity,
                                iconSize = iconSize,
                                showLabel = showLabels,
                                badgeCount = if (settings.enableBadges) badgesByPackage[app.packageName] ?: 0 else 0,
                                isJiggleMode = isJiggleMode,
                                isChosen = app.key in drag.chosen,
                                enableHaptics = settings.enableHaptics,
                                onClick = { rect -> if (isJiggleMode) drag.choose(app.key) else onLaunchApp(app, rect) },
                                // While editing, holding lifts it instead
                                onLongClick = { rect -> if (!isJiggleMode) onLongPressApp(app, rect) },
                                onRemoveInJiggle = if (isJiggleMode) {
                                    { rect -> onRemoveAppInJiggle(app, rect) }
                                } else null
                            )
                        }

                        is HomeItem.FolderSlot -> IosFolderTile(
                            folder = item,
                            appsByKey = appsByKey,
                            iconCache = iconCache,
                            iconStyle = settings.iconStyle,
                            tintColor = tintColor,
                            glassIntensity = settings.glassIntensity,
                            iconSize = iconSize,
                            showLabel = showLabels,
                            badgeCount = if (settings.enableBadges) {
                                item.appKeys.sumOf { k -> appsByKey[k]?.let { badgesByPackage[it.packageName] } ?: 0 }
                            } else 0,
                            isJiggleMode = isJiggleMode,
                            enableHaptics = settings.enableHaptics,
                            onClick = { rect -> onOpenFolder(item.id, rect) },
                            onLongClick = { rect -> if (!isJiggleMode) onLongPressFolder(item, rect) }
                        )
                    }
                }
            }
        }
    }
    }
}

/** A piece in its cell. Only the layout phase follows the movement. */
@Composable
private fun Placed(
    x: Float, y: Float, width: Dp, height: Dp,
    hidden: Boolean, iconSize: Dp = 0.dp, swollen: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val at = animateIntOffsetAsState(IntOffset(x.toInt(), y.toInt()), IosMotion.standard(), label = "cell")
    Box(
        modifier = Modifier
            .offset { at.value }
            .size(width, height)
            .graphicsLayer {
                alpha = if (hidden) 0f else 1f
                scaleX = if (swollen) 1.14f else 1f
                scaleY = scaleX
            },
        contentAlignment = Alignment.TopCenter
    ) {
        if (swollen) Box(
            Modifier.offset(y = (-7).dp).size(iconSize + 14.dp)
                .background(Color.White.copy(alpha = 0.28f), RoundedCornerShape(iconSize * 0.36f))
                .border(1.5.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(iconSize * 0.36f))
        )
        content()
    }
}

/** The corner to pull. The widget takes whole cells, and what it reaches makes way as it grows. */
@Composable
private fun BoxScope.ResizeHandle(
    widget: HomeWidgetItem, rect: androidx.compose.ui.geometry.Rect, drag: HomeDrag, onDone: (PersistedLayout) -> Unit
) {
    val view = LocalView.current
    val now by rememberUpdatedState(rect)
    val done by rememberUpdatedState(onDone)
    Box(
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .offset(12.dp, 12.dp)
            .size(44.dp)
            .pointerInput(widget.id) {
                var size = Offset.Zero
                detectDragGestures(
                    onDragStart = {
                        size = Offset(now.width, now.height)
                        drag.startResize()
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    },
                    onDragEnd = { drag.endResize(done) },
                    onDragCancel = { drag.endResize(null) }
                ) { change, by ->
                    change.consume()
                    size += by
                    if (drag.resize(widget.id, size)) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(24.dp)) {
            fun arc(color: Color, width: Float) = drawArc(
                color, 0f, 90f, useCenter = false, topLeft = Offset(-size.width * 0.9f, -size.height * 0.9f),
                size = androidx.compose.ui.geometry.Size(size.width * 1.6f, size.height * 1.6f),
                style = Stroke(width, cap = StrokeCap.Round)
            )
            arc(Color.Black.copy(alpha = 0.22f), 7.dp.toPx())
            arc(Color.White, 5.dp.toPx())
        }
    }
}

internal fun homeIconSize(settings: LauncherSettings): Dp = when {
    settings.largeIcons -> 64.dp
    settings.columns >= 6 -> 44.dp
    settings.columns == 5 -> 52.dp
    settings.columns == 3 -> 64.dp
    else -> 60.dp
} * settings.iconScale
