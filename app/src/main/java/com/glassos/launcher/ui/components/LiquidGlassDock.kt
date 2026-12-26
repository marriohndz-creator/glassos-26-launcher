package com.glassos.launcher.ui.components

import android.graphics.Rect
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassos.launcher.data.AppInfo
import com.glassos.launcher.data.IconCache
import com.glassos.launcher.data.IconStyle
import com.glassos.launcher.ui.theme.IosMotion
import com.glassos.launcher.ui.theme.LiquidGlassSurface

/**
 * Iconic iOS 26 floating Liquid Glass Dock + smart morphing Search/Page-Dots pill above it.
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
    onSearchPillClick: () -> Unit,
    onLaunchApp: (AppInfo, Rect?) -> Unit,
    onLongPressApp: (AppInfo, Rect?) -> Unit,
    onRemoveFromDock: (AppInfo) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val pillInteraction = remember { MutableInteractionSource() }
    val pillPressed by pillInteraction.collectIsPressedAsState()
    val pillScale by animateFloatAsState(
        targetValue = if (pillPressed) 0.92f else 1f,
        animationSpec = IosMotion.tapBounce(),
        label = "searchPillScale"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Smart iOS 26 Pill: shows page indicator dots during swipe, morphs to Liquid Glass "Buscar" pill at rest
        val showDots = isScrollingPages || !showSearchPill || pageCount > 1 && currentPage == pageCount
        LiquidGlassSurface(
            modifier = Modifier
                .graphicsLayer {
                    scaleX = pillScale
                    scaleY = pillScale
                }
                .height(30.dp)
                .clickable(
                    interactionSource = pillInteraction,
                    indication = null,
                    onClick = {
                        if (enableHaptics) {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        }
                        onSearchPillClick()
                    }
                ),
            shape = CircleShape,
            intensity = glassIntensity + 0.08f
        ) {
            AnimatedContent(
                targetState = showDots,
                transitionSpec = {
                    fadeIn(IosMotion.snappy()) togetherWith fadeOut(IosMotion.snappy())
                },
                label = "pillMode",
                modifier = Modifier.padding(horizontal = 14.dp)
            ) { dotsMode ->
                if (dotsMode) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        for (i in 0 until pageCount) {
                            val selected = i == currentPage
                            val dotSize by animateDpAsState(
                                targetValue = if (selected) 7.5.dp else 5.5.dp,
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
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.height(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Buscar",
                            tint = Color.White.copy(alpha = 0.92f),
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Buscar",
                            color = Color.White.copy(alpha = 0.94f),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Floating iOS 26 Liquid Glass Dock Capsule (continuous 35dp radius)
        LiquidGlassSurface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            shape = RoundedCornerShape(35.dp),
            intensity = (glassIntensity + 0.12f).coerceAtMost(1f),
            elevation = 14.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                dockApps.take(4).forEach { app ->
                    val badge = if (enableBadges) badgesByPackage[app.packageName] ?: 0 else 0
                    IosAppIcon(
                        app = app,
                        iconCache = iconCache,
                        iconStyle = iconStyle,
                        tintColor = tintColor,
                        glassIntensity = glassIntensity,
                        iconSize = 62.dp,
                        showLabel = false,
                        badgeCount = badge,
                        isJiggleMode = isJiggleMode,
                        enableHaptics = enableHaptics,
                        onClick = { rect -> onLaunchApp(app, rect) },
                        onLongClick = { rect -> onLongPressApp(app, rect) },
                        onRemoveInJiggle = if (isJiggleMode) {
                            { onRemoveFromDock(app) }
                        } else null
                    )
                }
            }
        }
    }
}
