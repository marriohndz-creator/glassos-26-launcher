package com.glassos.launcher.ui.components

import android.graphics.Rect
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassos.launcher.data.AppInfo
import com.glassos.launcher.data.HomeItem
import com.glassos.launcher.data.IconCache
import com.glassos.launcher.data.IconStyle
import com.glassos.launcher.ui.theme.FolderSquircleShape
import com.glassos.launcher.ui.theme.GlassPalette
import com.glassos.launcher.ui.theme.IosMotion
import com.glassos.launcher.ui.theme.LiquidGlassSurface
import kotlin.math.abs

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun IosFolderTile(
    folder: HomeItem.FolderSlot,
    appsByKey: Map<String, AppInfo>,
    iconCache: IconCache,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float,
    iconSize: Dp = 60.dp,
    showLabel: Boolean = true,
    badgeCount: Int = 0,
    isJiggleMode: Boolean = false,
    enableHaptics: Boolean = true,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.90f else 1f,
        animationSpec = IosMotion.tapBounce(),
        label = "folderTileScale"
    )

    val jiggleAngle = if (isJiggleMode) {
        val phase = remember(folder.id) { (abs(folder.id.hashCode()) % 6) * 26 }
        val infinite = rememberInfiniteTransition(label = "folderJiggle")
        val a by infinite.animateFloat(
            initialValue = -1.9f,
            targetValue = 1.9f,
            animationSpec = infiniteRepeatable(
                animation = tween(135, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
                initialStartOffset = StartOffset(phase)
            ),
            label = "folderAngle"
        )
        a
    } else 0f

    val previewApps = remember(folder.appKeys, appsByKey) {
        folder.appKeys.take(9).mapNotNull { appsByKey[it] }
    }

    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                rotationZ = jiggleAngle
            }
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    if (enableHaptics) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    onClick()
                },
                onLongClick = {
                    if (enableHaptics) {
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    }
                    onLongClick()
                }
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(iconSize + 8.dp),
            contentAlignment = Alignment.Center
        ) {
            LiquidGlassSurface(
                modifier = Modifier.size(iconSize),
                shape = FolderSquircleShape,
                intensity = (glassIntensity + 0.12f).coerceAtMost(1f),
                elevation = 8.dp
            ) {
                val miniSize = (iconSize - 18.dp) / 3f
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    for (row in 0 until 3) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            for (col in 0 until 3) {
                                val idx = row * 3 + col
                                val child = previewApps.getOrNull(idx)
                                if (child != null) {
                                    val bmp = rememberAppIconBitmap(child, iconCache)
                                    IosIconTile(
                                        bitmap = bmp,
                                        fallbackLetter = child.label.firstOrNull()?.uppercase() ?: "",
                                        iconStyle = iconStyle,
                                        tintColor = tintColor,
                                        glassIntensity = glassIntensity,
                                        size = miniSize
                                    )
                                } else {
                                    Spacer(modifier = Modifier.size(miniSize))
                                }
                            }
                        }
                    }
                }
            }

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
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (showLabel) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = folder.name,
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
 * Full-screen iOS 26 spring-expanded Liquid Glass folder overlay with inline rename.
 */
@Composable
fun ExpandedFolderOverlay(
    folder: HomeItem.FolderSlot?,
    pageIndex: Int,
    appsByKey: Map<String, AppInfo>,
    badgesByPackage: Map<String, Int>,
    iconCache: IconCache,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float,
    showLabels: Boolean,
    enableBadges: Boolean,
    enableHaptics: Boolean,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
    onLaunchApp: (AppInfo, Rect?) -> Unit,
    onLongPressApp: (AppInfo) -> Unit
) {
    val focusManager = LocalFocusManager.current

    AnimatedVisibility(
        visible = folder != null,
        enter = fadeIn(animationSpec = IosMotion.snappy()) +
            scaleIn(initialScale = 0.78f, animationSpec = IosMotion.fluid()),
        exit = fadeOut(animationSpec = tween(160)) +
            scaleOut(targetScale = 0.82f, animationSpec = tween(160))
    ) {
        if (folder != null) {
            var titleText by remember(folder.id, folder.name) { mutableStateOf(folder.name) }
            val childApps = remember(folder.appKeys, appsByKey) {
                folder.appKeys.mapNotNull { appsByKey[it] }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.36f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            if (titleText != folder.name) onRename(titleText)
                            focusManager.clearFocus()
                            onDismiss()
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Editable iOS folder title above the glass panel
                    BasicTextField(
                        value = titleText,
                        onValueChange = { titleText = it.take(24) },
                        singleLine = true,
                        cursorBrush = SolidColor(Color.White),
                        textStyle = TextStyle(
                            color = Color.White,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.45f),
                                offset = Offset(0f, 2f),
                                blurRadius = 6f
                            )
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                onRename(titleText)
                                focusManager.clearFocus()
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 18.dp)
                    )

                    LiquidGlassSurface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 240.dp, max = 380.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {} // absorb clicks inside glass card
                            ),
                        shape = RoundedCornerShape(38.dp),
                        intensity = (glassIntensity + 0.18f).coerceAtMost(1f),
                        darkBackdrop = true,
                        elevation = 20.dp
                    ) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 22.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(childApps, key = { it.key }) { app ->
                                val badge = if (enableBadges) badgesByPackage[app.packageName] ?: 0 else 0
                                IosAppIcon(
                                    app = app,
                                    iconCache = iconCache,
                                    iconStyle = iconStyle,
                                    tintColor = tintColor,
                                    glassIntensity = glassIntensity,
                                    iconSize = 60.dp,
                                    showLabel = showLabels,
                                    badgeCount = badge,
                                    isJiggleMode = false,
                                    enableHaptics = enableHaptics,
                                    onClick = { rect -> onLaunchApp(app, rect) },
                                    onLongClick = { onLongPressApp(app) }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Toca el título para renombrar • Mantén una app para sacarla",
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
