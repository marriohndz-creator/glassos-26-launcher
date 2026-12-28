package com.glassos.launcher.ui.components

import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import android.graphics.Rect
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.key
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import com.glassos.launcher.data.HomeGrid
import kotlin.math.roundToInt
import com.glassos.launcher.data.AppInfo
import com.glassos.launcher.data.IconCache
import com.glassos.launcher.data.IconStyle
import com.glassos.launcher.ui.theme.IosMotion
import com.glassos.launcher.ui.theme.LiquidGlassKind
import com.glassos.launcher.ui.theme.LiquidGlassSurface
import com.glassos.launcher.ui.theme.liquidPress

/**
 * Iconic iOS 26 floating Liquid Glass Dock + smart morphing Search/Page-Dots optical lens pill above it.
 */
@Composable
fun LiquidGlassDockArea(
    dockApps: List<AppInfo>,
    pageCount: Int,
    currentPage: Int,
    isScrollingPages: Boolean,
    showSearchPill: Boolean,
    iconCache: IconCache,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float,
    badgesByPackage: Map<String, Int>,
    enableBadges: Boolean,
    enableHaptics: Boolean,
    isJiggleMode: Boolean,
    chosen: Set<String>,
    /** In the air right now; its place in the Dock is kept empty. */
    heldKeys: Set<String>,
    onIconsPlaced: (LayoutCoordinates) -> Unit,
    onSearchPillClick: () -> Unit,
    onLaunchApp: (AppInfo, Rect?) -> Unit,
    onLongPressApp: (AppInfo, Rect?) -> Unit,
    onRemoveFromDock: (AppInfo) -> Unit,
    onPillPlaced: (androidx.compose.ui.geometry.Rect) -> Unit = {},
    pillHidden: () -> Boolean = { false },
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Smart iOS 26 Lens Pill: clear glass capsule
        val showDots = isScrollingPages || (!showSearchPill && !isJiggleMode)
        LiquidGlassSurface(
            modifier = Modifier
                // Spotlight draws the pill itself while it stretches into the search bar
                .graphicsLayer { alpha = if (pillHidden()) 0f else 1f }
                .onGloballyPositioned { onPillPlaced(it.boundsInRoot()) }
                .liquidPress(
                    enabled = !isJiggleMode,
                    shape = CircleShape,
                    haptic = enableHaptics,
                    onClick = onSearchPillClick
                )
                .height(28.dp),
            shape = CircleShape,
            intensity = glassIntensity + 0.06f,
            elevation = 8.dp,
            kind = LiquidGlassKind.LENS
        ) {
            AnimatedContent(
                targetState = showDots,
                transitionSpec = {
                    fadeIn(IosMotion.snappy()) togetherWith fadeOut(IosMotion.snappy())
                },
                label = "pillMode",
                modifier = Modifier.padding(horizontal = 13.dp)
            ) { dotsMode ->
                if (dotsMode) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.height(27.dp)
                    ) {
                        for (i in 0 until pageCount) {
                            val selected = i == currentPage
                            val dotSize by animateDpAsState(
                                targetValue = if (selected) 7.dp else 5.dp,
                                animationSpec = IosMotion.snappy(),
                                label = "dotSize"
                            )
                            Box(
                                modifier = Modifier
                                    .size(dotSize)
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) Color.White else Color.White.copy(alpha = 0.38f)
                                    )
                            )
                        }
                    }
                } else if (isJiggleMode) {
                    Box(modifier = Modifier.height(27.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = when (chosen.size) {
                                0 -> "Toca apps para elegirlas o un widget para cambiarlo"
                                1 -> "1 elegida · toca más o arrástrala"
                                else -> "${chosen.size} elegidas · arrastra una"
                            },
                            color = Color.White.copy(alpha = 0.96f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.height(27.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Buscar",
                            tint = Color.White.copy(alpha = 0.94f),
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Buscar",
                            color = Color.White.copy(alpha = 0.96f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Floating iOS 26 Liquid Glass Dock Capsule
        LiquidGlassSurface(
            modifier = Modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .padding(horizontal = 13.dp),
            shape = RoundedCornerShape(37.dp),
            intensity = (glassIntensity + 0.10f).coerceAtMost(1f),
            elevation = 16.dp,
            bezelScale = 1.1f
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 88.dp)
                    .padding(horizontal = 8.dp, vertical = 14.dp)
                    .onGloballyPositioned(onIconsPlaced)
            ) {
                val shown = dockApps.take(HomeGrid.DOCK_SIZE)
                val icon = with(LocalDensity.current) { DOCK_ICON.toPx() }
                val gap = (constraints.maxWidth - shown.size * icon) / (shown.size + 1)
                shown.forEachIndexed { i, app -> key(app.key) {
                    val x = animateFloatAsState(gap + (icon + gap) * i, IosMotion.standard(), label = "dockSlot")
                    val badge = if (enableBadges) badgesByPackage[app.packageName] ?: 0 else 0
                    IosAppIcon(
                        app = app,
                        iconCache = iconCache,
                        iconStyle = iconStyle,
                        tintColor = tintColor,
                        glassIntensity = glassIntensity,
                        iconSize = DOCK_ICON,
                        showLabel = false,
                        badgeCount = badge,
                        isJiggleMode = isJiggleMode,
                        isChosen = app.key in chosen,
                        enableHaptics = enableHaptics,
                        onClick = { rect -> onLaunchApp(app, rect) },
                        onLongClick = { rect -> onLongPressApp(app, rect) },
                        onRemoveInJiggle = if (isJiggleMode) {
                            { onRemoveFromDock(app) }
                        } else null,
                        modifier = Modifier
                            .offset { IntOffset(x.value.roundToInt(), 0) }
                            .graphicsLayer { alpha = if (app.key in heldKeys) 0f else 1f }
                    )
                } }
            }
        }
    }
}

internal val DOCK_ICON = 60.dp
