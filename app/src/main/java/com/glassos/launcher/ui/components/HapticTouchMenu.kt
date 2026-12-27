package com.glassos.launcher.ui.components

import androidx.compose.ui.draw.drawBehind
import android.graphics.Rect
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.AddToHomeScreen
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dock
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderDelete
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassos.launcher.data.AppShortcutItem
import com.glassos.launcher.data.IconCache
import com.glassos.launcher.data.IconStyle
import com.glassos.launcher.data.Ios26IconPack
import com.glassos.launcher.ui.theme.LiquidGlassSurface
import com.glassos.launcher.viewmodel.ContextMenuTarget
import com.glassos.launcher.viewmodel.FolderContextMenuTarget
import kotlin.math.roundToInt

/**
 * Authentic iOS 26 In-Place Anchored Haptic Touch Menu for Apps:
 * - Lifts the exact tapped icon right in its real Home/Dock position (`scale 1.0 -> 1.09`).
 * - Anchors the sleek 252dp frosted Liquid Glass menu directly below or above that icon
 *   (expanding smoothly from the icon edge with proper TransformOrigin) instead of centering generically!
 */
@Composable
fun HapticTouchMenuOverlay(
    target: ContextMenuTarget?,
    iconCache: IconCache,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float,
    onProgressChanged: (Float) -> Unit = {},
    onDismiss: () -> Unit,
    onShortcutClick: (AppShortcutItem) -> Unit,
    onEditHomeScreen: () -> Unit,
    onToggleDock: () -> Unit,
    onMoveToFolder: () -> Unit,
    onRemoveFromFolder: (() -> Unit)?,
    onMoveToNextPage: (() -> Unit)?,
    onRemoveFromHome: (() -> Unit)?,
    onAddToHome: (() -> Unit)?,
    onOpenLauncherSettings: () -> Unit,
    onAppInfo: () -> Unit,
    onUninstall: () -> Unit
) {
    val useIosPack = LocalIos26IconPackEnabled.current

    AnchoredPopupScaffold(
        target = target,
        sourceBounds = target?.sourceBounds,
        onProgressChanged = onProgressChanged,
        onDismiss = onDismiss,
        liftedAnchor = { activeTarget, bounds, p ->
            val liveType = if (useIosPack) Ios26IconPack.liveIconTypeFor(activeTarget.app) else null
            val bitmap = if (liveType == null) rememberAppIconBitmap(activeTarget.app, iconCache) else null
            val density = LocalDensity.current
            val tileSize = if (bounds != null && bounds.width() > 0) {
                with(density) { bounds.width().toDp() }
            } else 62.dp
            IosIconTile(
                bitmap = bitmap,
                fallbackLetter = activeTarget.app.label.firstOrNull()?.uppercase() ?: "?",
                iconStyle = iconStyle,
                tintColor = tintColor,
                glassIntensity = glassIntensity,
                size = tileSize,
                liveIconType = liveType,
                modifier = Modifier.graphicsLayer {
                    val s = 1f + 0.09f * p()
                    scaleX = s
                    scaleY = s
                }
            )
        }
    ) { activeTarget ->
        LiquidGlassSurface(
            modifier = Modifier
                .width(256.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            shape = RoundedCornerShape(18.dp),
            intensity = (glassIntensity + 0.25f).coerceAtMost(1f),
            darkBackdrop = true,
            elevation = 24.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                activeTarget.shortcuts.forEach { shortcut ->
                    MenuActionRow(
                        label = shortcut.label,
                        icon = Icons.Rounded.Bolt,
                        onClick = { onShortcutClick(shortcut) }
                    )
                    MenuDivider()
                }

                MenuActionRow(
                    label = "Editar pantalla de inicio",
                    icon = Icons.Rounded.Edit,
                    onClick = onEditHomeScreen
                )
                MenuDivider()

                MenuActionRow(
                    label = if (activeTarget.isInDock) "Quitar del Dock" else "Fijar en el Dock",
                    icon = Icons.Rounded.Dock,
                    onClick = onToggleDock
                )
                MenuDivider()

                if (onRemoveFromFolder != null) {
                    MenuActionRow(
                        label = "Sacar de la carpeta",
                        icon = Icons.AutoMirrored.Rounded.DriveFileMove,
                        onClick = onRemoveFromFolder
                    )
                    MenuDivider()
                } else {
                    MenuActionRow(
                        label = "Mover a carpeta…",
                        icon = Icons.Rounded.CreateNewFolder,
                        onClick = onMoveToFolder
                    )
                    MenuDivider()
                }

                if (onMoveToNextPage != null) {
                    MenuActionRow(
                        label = "Mover a siguiente página",
                        icon = Icons.AutoMirrored.Rounded.ArrowForward,
                        onClick = onMoveToNextPage
                    )
                    MenuDivider()
                }

                if (onRemoveFromHome != null) {
                    MenuActionRow(
                        label = "Quitar del Inicio",
                        icon = Icons.Rounded.RemoveCircleOutline,
                        onClick = onRemoveFromHome
                    )
                    MenuDivider()
                } else if (onAddToHome != null) {
                    MenuActionRow(
                        label = "Agregar al Inicio",
                        icon = Icons.AutoMirrored.Rounded.AddToHomeScreen,
                        onClick = onAddToHome
                    )
                    MenuDivider()
                }

                MenuActionRow(
                    label = "Ajustes Cristal 26",
                    icon = Icons.Rounded.Palette,
                    onClick = onOpenLauncherSettings
                )
                MenuDivider()

                MenuActionRow(
                    label = "Información de la app",
                    icon = Icons.Rounded.Info,
                    onClick = onAppInfo
                )

                if (!activeTarget.app.isSystemApp) {
                    MenuDivider()
                    MenuActionRow(
                        label = "Desinstalar app",
                        icon = Icons.Rounded.DeleteOutline,
                        tint = Color(0xFFFF453A),
                        onClick = onUninstall
                    )
                }
            }
        }
    }
}

/**
 * Anchored Haptic Touch context menu for Folders (Open/Rename, Edit Home, Dissolve folder).
 */
@Composable
fun FolderContextMenuOverlay(
    target: FolderContextMenuTarget?,
    glassIntensity: Float,
    onProgressChanged: (Float) -> Unit = {},
    onDismiss: () -> Unit,
    onOpenAndRename: () -> Unit,
    onEditHomeScreen: () -> Unit,
    onDissolveFolder: () -> Unit
) {
    AnchoredPopupScaffold(
        target = target,
        sourceBounds = target?.sourceBounds,
        onProgressChanged = onProgressChanged,
        onDismiss = onDismiss,
        liftedAnchor = null
    ) { activeTarget ->
        LiquidGlassSurface(
            modifier = Modifier
                .width(248.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            shape = RoundedCornerShape(18.dp),
            intensity = (glassIntensity + 0.25f).coerceAtMost(1f),
            darkBackdrop = true,
            elevation = 24.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = activeTarget.folder.name,
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
                MenuDivider()
                MenuActionRow(
                    label = "Abrir / Renombrar carpeta",
                    icon = Icons.Rounded.FolderOpen,
                    onClick = onOpenAndRename
                )
                MenuDivider()
                MenuActionRow(
                    label = "Editar pantalla de inicio",
                    icon = Icons.Rounded.Edit,
                    onClick = onEditHomeScreen
                )
                MenuDivider()
                MenuActionRow(
                    label = "Disolver carpeta",
                    icon = Icons.Rounded.FolderDelete,
                    tint = Color(0xFFFF453A),
                    onClick = onDissolveFolder
                )
            }
        }
    }
}

/**
 * Reusable iOS-style anchored popup engine:
 * places the lifted icon at its exact screen rect and anchors the context menu smartly
 * above or below it, expanding with authentic TransformOrigin physics.
 */
@Composable
private fun <T> AnchoredPopupScaffold(
    target: T?,
    sourceBounds: Rect?,
    onProgressChanged: (Float) -> Unit,
    onDismiss: () -> Unit,
    liftedAnchor: (@Composable (T, Rect?, () -> Float) -> Unit)?,
    menuContent: @Composable (T) -> Unit
) {
    var renderedTarget by remember { mutableStateOf(target) }
    var activeBounds by remember { mutableStateOf(sourceBounds) }
    val progress = remember { Animatable(0f) }

    if (target != null && renderedTarget != target) {
        renderedTarget = target
        activeBounds = sourceBounds
    }

    LaunchedEffect(target) {
        if (target != null) {
            renderedTarget = target
            activeBounds = sourceBounds
            progress.animateTo(
                targetValue = 1f,
                animationSpec = com.glassos.launcher.ui.theme.IosMotion.lensLift()
            ) {
                onProgressChanged(value)
            }
            onProgressChanged(1f)
        } else if (renderedTarget != null) {
            progress.animateTo(
                targetValue = 0f,
                animationSpec = com.glassos.launcher.ui.theme.IosMotion.liquidPress()
            ) {
                onProgressChanged(value)
            }
            onProgressChanged(0f)
            renderedTarget = null
            activeBounds = null
        }
    }

    val current = renderedTarget ?: return
    val p = { progress.value }
    val density = LocalDensity.current
    val marginPx = with(density) { 14.dp.toPx() }
    val gapPx = with(density) { 12.dp.toPx() }
    val topSafePx = with(density) { 46.dp.toPx() }
    val bottomSafePx = with(density) { 36.dp.toPx() }

    var menuW by remember { mutableIntStateOf(with(density) { 256.dp.roundToPx() }) }
    var menuH by remember { mutableIntStateOf(with(density) { 300.dp.roundToPx() }) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind { drawRect(Color.Black, alpha = (0.30f * p()).coerceIn(0f, 1f)) }
            .then(
                if (target != null) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
                } else Modifier
            )
    ) {
        val screenW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val screenH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val b = activeBounds

        if (b != null && b.width() > 0 && b.height() > 0) {
            // 1. Lifted icon right in its exact Home/Dock slot
            if (liftedAnchor != null) {
                Box(
                    modifier = Modifier.offset { IntOffset(b.left, b.top) }
                ) {
                    liftedAnchor(current, b, p)
                }
            }

            // 2. Smart anchored menu directly below or above the lifted icon
            val spaceBelow = screenH - bottomSafePx - (b.bottom + gapPx)
            val spaceAbove = (b.top - gapPx) - topSafePx
            val placeBelow = spaceBelow >= menuH || spaceBelow >= spaceAbove

            val isRightHalf = b.exactCenterX() > screenW * 0.52f
            val rawX = if (isRightHalf) b.right - menuW.toFloat() else b.left.toFloat()
            val menuX = rawX.coerceIn(marginPx, (screenW - menuW - marginPx).coerceAtLeast(marginPx))

            val rawY = if (placeBelow) b.bottom + gapPx else b.top - gapPx - menuH
            val menuY = rawY.coerceIn(topSafePx, (screenH - menuH - bottomSafePx).coerceAtLeast(topSafePx))

            val pivotX = ((b.exactCenterX() - menuX) / menuW.coerceAtLeast(1)).coerceIn(0.15f, 0.85f)
            val pivotY = if (placeBelow) 0f else 1f

            Box(
                modifier = Modifier
                    .offset { IntOffset(menuX.roundToInt(), menuY.roundToInt()) }
                    .onSizeChanged { sz ->
                        if (sz.width > 0) menuW = sz.width
                        if (sz.height > 0) menuH = sz.height
                    }
                    .graphicsLayer {
                        val s = 0.72f + 0.28f * p()
                        scaleX = s
                        scaleY = s
                        alpha = (p() * 3.5f).coerceIn(0f, 1f)
                        transformOrigin = TransformOrigin(pivotX, pivotY)
                    }
            ) {
                menuContent(current)
            }
        } else {
            // Clean centered fallback when invoked without bounds (e.g. Spotlight search row)
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .graphicsLayer {
                        val s = 0.82f + 0.18f * p()
                        scaleX = s
                        scaleY = s
                        alpha = (p() * 3.5f).coerceIn(0f, 1f)
                    }
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (liftedAnchor != null) {
                        liftedAnchor(current, null, p)
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                    menuContent(current)
                }
            }
        }
    }
}

@Composable
private fun MenuActionRow(
    label: String,
    icon: ImageVector,
    tint: Color = Color.White,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 15.dp, vertical = 11.5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = tint,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint.copy(alpha = 0.90f),
            modifier = Modifier.size(17.dp)
        )
    }
}

@Composable
private fun MenuDivider() {
    HorizontalDivider(
        thickness = 0.5.dp,
        color = Color.White.copy(alpha = 0.12f)
    )
}
