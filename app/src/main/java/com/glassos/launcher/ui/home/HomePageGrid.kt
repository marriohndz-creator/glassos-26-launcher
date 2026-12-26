package com.glassos.launcher.ui.home

import android.graphics.Rect
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.glassos.launcher.data.AppInfo
import com.glassos.launcher.data.BuiltInWidgetType
import com.glassos.launcher.data.HomeItem
import com.glassos.launcher.data.HomeWidgetItem
import com.glassos.launcher.data.IconCache
import com.glassos.launcher.data.LauncherSettings
import com.glassos.launcher.data.WidgetSize
import com.glassos.launcher.system.SystemSnapshot
import com.glassos.launcher.ui.components.IosAppIcon
import com.glassos.launcher.ui.components.IosFolderTile
import com.glassos.launcher.ui.widgets.IosWidgetCard

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomePageGrid(
    pageIndex: Int,
    items: List<HomeItem>,
    widgets: List<HomeWidgetItem>,
    appsByKey: Map<String, AppInfo>,
    badgesByPackage: Map<String, Int>,
    snapshot: SystemSnapshot,
    iconCache: IconCache,
    settings: LauncherSettings,
    isJiggleMode: Boolean,
    onLaunchApp: (AppInfo, Rect?) -> Unit,
    onLongPressApp: (AppInfo, Rect?) -> Unit,
    onOpenFolder: (String, Rect?) -> Unit,
    onLongPressEmpty: () -> Unit,
    onTapEmptyInJiggle: () -> Unit,
    onSwapItems: (fromIdx: Int, toIdx: Int) -> Unit,
    onMergeIntoFolder: (draggedIdx: Int, targetIdx: Int) -> Unit,
    onRemoveAppInJiggle: (AppInfo) -> Unit,
    onRemoveWidget: (String) -> Unit,
    onWidgetClick: (HomeWidgetItem) -> Unit,
    onDraggingStateChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val tintColor = remember(settings.tintColorArgb) { Color(settings.tintColorArgb) }
    val columns = settings.columns.coerceIn(4, 5)
    val iconSize = when {
        settings.largeIcons -> 66.dp
        columns == 5 -> 54.dp
        else -> 62.dp
    }
    val showLabels = settings.showLabels && !settings.largeIcons

    // Drag state for Jiggle Mode reordering & folder creation
    var draggedIndex by remember(pageIndex, isJiggleMode) { mutableIntStateOf(-1) }
    var dragOffset by remember(pageIndex, isJiggleMode) { mutableStateOf(Offset.Zero) }
    var hoverTargetIndex by remember(pageIndex, isJiggleMode) { mutableIntStateOf(-1) }
    val slotBounds = remember(pageIndex) { mutableStateMapOf<Int, androidx.compose.ui.geometry.Rect>() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    if (isJiggleMode) onTapEmptyInJiggle()
                },
                onLongClick = {
                    if (settings.enableHaptics) {
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    }
                    onLongPressEmpty()
                }
            )
            .verticalScroll(rememberScrollState(), enabled = draggedIndex == -1)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. iOS 26 Liquid Glass Widgets Section
        if (widgets.isNotEmpty()) {
            WidgetsSection(
                widgets = widgets,
                snapshot = snapshot,
                glassIntensity = settings.glassIntensity,
                isJiggleMode = isJiggleMode,
                onRemoveWidget = onRemoveWidget,
                onWidgetClick = onWidgetClick
            )
        }

        // 2. App & Folder Grid (structured in rows so drag coordinates map cleanly to slot bounds)
        val rows = items.chunked(columns)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            rows.forEachIndexed { rowIdx, rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    for (colIdx in 0 until columns) {
                        val flatIndex = rowIdx * columns + colIdx
                        val item = rowItems.getOrNull(colIdx)

                        if (item != null) {
                            val isDragged = draggedIndex == flatIndex
                            val isHovered = hoverTargetIndex == flatIndex && draggedIndex != -1 && draggedIndex != flatIndex

                            val dragModifier = if (isJiggleMode) {
                                Modifier.pointerInput(item.id, items.size, isJiggleMode) {
                                    detectDragGestures(
                                        onDragStart = {
                                            draggedIndex = flatIndex
                                            dragOffset = Offset.Zero
                                            hoverTargetIndex = -1
                                            onDraggingStateChange(true)
                                            if (settings.enableHaptics) {
                                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                            }
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            dragOffset += dragAmount
                                            val startRect = slotBounds[flatIndex]
                                            if (startRect != null) {
                                                val fingerCenter = startRect.center + dragOffset
                                                val found = slotBounds.entries.firstOrNull { (idx, rect) ->
                                                    idx != flatIndex && rect.contains(fingerCenter)
                                                }?.key ?: -1
                                                if (found != hoverTargetIndex) {
                                                    hoverTargetIndex = found
                                                    if (found != -1 && settings.enableHaptics) {
                                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                    }
                                                }
                                            }
                                        },
                                        onDragEnd = {
                                            val target = hoverTargetIndex
                                            if (target != -1 && target != flatIndex) {
                                                val startRect = slotBounds[flatIndex]
                                                val targetRect = slotBounds[target]
                                                val center = if (startRect != null) startRect.center + dragOffset else null
                                                val isCenterDrop = center != null && targetRect != null &&
                                                    (center - targetRect.center).getDistance() < targetRect.width * 0.28f

                                                if (isCenterDrop && item is HomeItem.AppSlot) {
                                                    onMergeIntoFolder(flatIndex, target)
                                                } else {
                                                    onSwapItems(flatIndex, target)
                                                }
                                            }
                                            draggedIndex = -1
                                            dragOffset = Offset.Zero
                                            hoverTargetIndex = -1
                                            onDraggingStateChange(false)
                                        },
                                        onDragCancel = {
                                            draggedIndex = -1
                                            dragOffset = Offset.Zero
                                            hoverTargetIndex = -1
                                            onDraggingStateChange(false)
                                        }
                                    )
                                }
                            } else Modifier

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .zIndex(if (isDragged) 20f else 0f)
                                    .onGloballyPositioned { coords ->
                                        // Track position relative to root grid layout
                                        val parentPos = coords.boundsInParent()
                                        // Use row index to compute consistent grid coordinates
                                        val rowTop = rowIdx * (parentPos.height + 36f)
                                        slotBounds[flatIndex] = androidx.compose.ui.geometry.Rect(
                                            left = parentPos.left,
                                            top = rowTop,
                                            right = parentPos.right,
                                            bottom = rowTop + parentPos.height
                                        )
                                    }
                                    .graphicsLayer {
                                        if (isDragged) {
                                            translationX = dragOffset.x
                                            translationY = dragOffset.y
                                            scaleX = 1.12f
                                            scaleY = 1.12f
                                            alpha = 0.94f
                                        } else if (isHovered) {
                                            scaleX = 1.08f
                                            scaleY = 1.08f
                                        }
                                    }
                                    .then(
                                        if (isHovered) {
                                            Modifier
                                                .background(
                                                    Color.White.copy(alpha = 0.16f),
                                                    RoundedCornerShape(22.dp)
                                                )
                                                .border(
                                                    1.dp,
                                                    Color.White.copy(alpha = 0.45f),
                                                    RoundedCornerShape(22.dp)
                                                )
                                        } else Modifier
                                    )
                                    .then(dragModifier),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                when (item) {
                                    is HomeItem.AppSlot -> {
                                        val app = appsByKey[item.appKey]
                                        if (app != null) {
                                            val badge = if (settings.enableBadges) {
                                                badgesByPackage[app.packageName] ?: 0
                                            } else 0
                                            IosAppIcon(
                                                app = app,
                                                iconCache = iconCache,
                                                iconStyle = settings.iconStyle,
                                                tintColor = tintColor,
                                                glassIntensity = settings.glassIntensity,
                                                iconSize = iconSize,
                                                showLabel = showLabels,
                                                badgeCount = badge,
                                                isJiggleMode = isJiggleMode,
                                                enableHaptics = settings.enableHaptics,
                                                onClick = { rect ->
                                                    if (!isJiggleMode) onLaunchApp(app, rect)
                                                },
                                                onLongClick = { rect -> onLongPressApp(app, rect) },
                                                onRemoveInJiggle = if (isJiggleMode) {
                                                    { onRemoveAppInJiggle(app) }
                                                } else null
                                            )
                                        }
                                    }

                                    is HomeItem.FolderSlot -> {
                                        val totalBadge = if (settings.enableBadges) {
                                            item.appKeys.sumOf { key ->
                                                val pkg = appsByKey[key]?.packageName
                                                if (pkg != null) badgesByPackage[pkg] ?: 0 else 0
                                            }
                                        } else 0
                                        IosFolderTile(
                                            folder = item,
                                            appsByKey = appsByKey,
                                            iconCache = iconCache,
                                            iconStyle = settings.iconStyle,
                                            tintColor = tintColor,
                                            glassIntensity = settings.glassIntensity,
                                            iconSize = iconSize,
                                            showLabel = showLabels,
                                            badgeCount = totalBadge,
                                            isJiggleMode = isJiggleMode,
                                            enableHaptics = settings.enableHaptics,
                                            onClick = { rect -> onOpenFolder(item.id, rect) },
                                            onLongClick = onLongPressEmpty
                                        )
                                    }
                                }
                            }
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun WidgetsSection(
    widgets: List<HomeWidgetItem>,
    snapshot: SystemSnapshot,
    glassIntensity: Float,
    isJiggleMode: Boolean,
    onRemoveWidget: (String) -> Unit,
    onWidgetClick: (HomeWidgetItem) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        var i = 0
        while (i < widgets.size) {
            val current = widgets[i]
            if (current.size == WidgetSize.MEDIUM_4X2) {
                IosWidgetCard(
                    widget = current,
                    snapshot = snapshot,
                    glassIntensity = glassIntensity,
                    isJiggleMode = isJiggleMode,
                    onRemove = { onRemoveWidget(current.id) },
                    onClick = { onWidgetClick(current) },
                    modifier = Modifier.fillMaxWidth()
                )
                i++
            } else {
                val next = widgets.getOrNull(i + 1)
                if (next != null && next.size == WidgetSize.SMALL_2X2) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        IosWidgetCard(
                            widget = current,
                            snapshot = snapshot,
                            glassIntensity = glassIntensity,
                            isJiggleMode = isJiggleMode,
                            onRemove = { onRemoveWidget(current.id) },
                            onClick = { onWidgetClick(current) },
                            modifier = Modifier.weight(1f)
                        )
                        IosWidgetCard(
                            widget = next,
                            snapshot = snapshot,
                            glassIntensity = glassIntensity,
                            isJiggleMode = isJiggleMode,
                            onRemove = { onRemoveWidget(next.id) },
                            onClick = { onWidgetClick(next) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    i += 2
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        IosWidgetCard(
                            widget = current,
                            snapshot = snapshot,
                            glassIntensity = glassIntensity,
                            isJiggleMode = isJiggleMode,
                            onRemove = { onRemoveWidget(current.id) },
                            onClick = { onWidgetClick(current) },
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.weight(1f))
                    }
                    i++
                }
            }
        }
    }
}
