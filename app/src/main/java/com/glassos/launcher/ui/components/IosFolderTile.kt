package com.glassos.launcher.ui.components

import com.glassos.launcher.ui.LocalHomeMotion
import androidx.compose.runtime.State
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
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.layout.onGloballyPositioned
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
import com.glassos.launcher.data.Ios26IconPack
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
    iconSize: Dp = 58.dp,
    showLabel: Boolean = true,
    badgeCount: Int = 0,
    isJiggleMode: Boolean = false,
    enableHaptics: Boolean = true,
    onClick: (Rect?) -> Unit,
    onLongClick: (Rect?) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val showLiveIcons = LocalIconPackPackage.current == null
    val interactionSource = remember { MutableInteractionSource() }
    val pressedState = remember { mutableStateOf(false) }
    val isPressed by pressedState
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.89f else 1f,
        animationSpec = IosMotion.tapBounce(),
        label = "folderTileScale"
    )

    val placed = remember { CoordinatesHolder() }
    val homeMotion = LocalHomeMotion.current
    RegisterIconPlace("folder:" + folder.id, placed)

    val jiggleAngle: State<Float>? = if (isJiggleMode) {
        val phase = remember(folder.id) { (abs(folder.id.hashCode()) % 6) * 26 }
        val infinite = rememberInfiniteTransition(label = "folderJiggle")
        infinite.animateFloat(
            initialValue = -1.9f,
            targetValue = 1.9f,
            animationSpec = infiniteRepeatable(
                animation = tween(135, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
                initialStartOffset = StartOffset(phase)
            ),
            label = "folderAngle"
        )
    } else null

    val previewApps = remember(folder.appKeys, appsByKey) {
        folder.appKeys.take(9).mapNotNull { appsByKey[it] }
    }

    Column(
        modifier = modifier
            .graphicsLayer {
                val s = scale * (homeMotion?.iconScale(placed.coordinates) ?: 1f)
                scaleX = s
                scaleY = s
                rotationZ = jiggleAngle?.value ?: 0f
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
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(iconSize),
            contentAlignment = Alignment.Center
        ) {
            LiquidGlassSurface(
                modifier = Modifier
                    .size(iconSize)
                    .onGloballyPositioned { placed.coordinates = it },
                shape = FolderSquircleShape,
                intensity = (glassIntensity + 0.12f).coerceAtMost(1f)
            ) {
                val miniSize = (iconSize - 17.dp) / 3f
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(5.5.dp),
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
                                    val liveType = if (showLiveIcons) Ios26IconPack.liveIconTypeFor(child) else null
                                    val bmp = if (liveType == null) rememberAppIconBitmap(child, iconCache) else null
                                    IosIconTile(
                                        bitmap = bmp,
                                        fallbackLetter = child.label.firstOrNull()?.uppercase() ?: "",
                                        iconStyle = iconStyle,
                                        tintColor = tintColor,
                                        glassIntensity = glassIntensity,
                                        size = miniSize,
                                        liveIconType = liveType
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
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (showLabel) {
            val isLightBg = com.glassos.launcher.system.LocalWallpaperEnv.current.isLightWallpaper
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = folder.name,
                color = if (isLightBg) Color(0xFF14171F) else Color.White,
                fontSize = 11.5.sp * LocalLabelScale.current,
                lineHeight = 14.sp * LocalLabelScale.current,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                style = TextStyle(
                    shadow = Shadow(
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
 * Full-screen iOS 26 origin-morphing Liquid Glass folder overlay:
 * springs directly out of the tapped folder icon and flies right back into it on close.
 */
@Composable
fun ExpandedFolderOverlay(
    folder: HomeItem.FolderSlot?,
    sourceBounds: Rect?,
    appsByKey: Map<String, AppInfo>,
    badgesByPackage: Map<String, Int>,
    iconCache: IconCache,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float,
    showLabels: Boolean,
    enableBadges: Boolean,
    enableHaptics: Boolean,
    onProgressChanged: (Float) -> Unit = {},
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
    onLaunchApp: (AppInfo, Rect?) -> Unit,
    onLongPressApp: (AppInfo, Rect?) -> Unit
) {
    val focusManager = LocalFocusManager.current
    var latestTitle by remember(folder?.id, folder?.name) { mutableStateOf(folder?.name.orEmpty()) }

    IosOriginPopContainer(
        target = folder,
        sourceBounds = sourceBounds,
        scrimMaxAlpha = 0.14f,
        onProgressChanged = onProgressChanged,
        onDismiss = {
            if (folder != null && latestTitle.isNotBlank() && latestTitle != folder.name) {
                onRename(latestTitle)
            }
            focusManager.clearFocus()
            onDismiss()
        }
    ) { activeFolder ->
        val childApps = remember(activeFolder.appKeys, appsByKey) {
            activeFolder.appKeys.mapNotNull { appsByKey[it] }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            BasicTextField(
                value = latestTitle,
                onValueChange = { latestTitle = it.take(24) },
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
                        onRename(latestTitle)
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
                        onClick = {}
                    ),
                shape = RoundedCornerShape(38.dp),
                // The whole Home is blurred behind it, so clear glass reads well and keeps its colour
                intensity = 1f,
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
                            onLongClick = { rect -> onLongPressApp(app, rect) }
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
