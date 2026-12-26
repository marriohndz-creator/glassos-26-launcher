package com.glassos.launcher.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassos.launcher.data.AppShortcutItem
import com.glassos.launcher.data.IconCache
import com.glassos.launcher.data.IconStyle
import com.glassos.launcher.data.Ios26IconPack
import com.glassos.launcher.ui.theme.LiquidGlassSurface
import com.glassos.launcher.viewmodel.ContextMenuTarget
import com.glassos.launcher.viewmodel.FolderContextMenuTarget

/**
 * Authentic iOS 26 Haptic Touch frosted Liquid Glass pop-up menu for Apps:
 * pops directly out of the long-pressed app icon and springs right back into it on close.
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

    IosOriginPopContainer(
        target = target,
        sourceBounds = target?.sourceBounds,
        scrimMaxAlpha = 0.36f,
        onProgressChanged = onProgressChanged,
        onDismiss = onDismiss
    ) { activeTarget, _ ->
        val liveType = if (useIosPack) Ios26IconPack.liveIconTypeFor(activeTarget.app) else null
        val bitmap = if (liveType == null) rememberAppIconBitmap(activeTarget.app, iconCache) else null

        Column(
            modifier = Modifier
                .widthIn(max = 290.dp)
                .padding(horizontal = 24.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            IosIconTile(
                bitmap = bitmap,
                fallbackLetter = activeTarget.app.label.firstOrNull()?.uppercase() ?: "?",
                iconStyle = iconStyle,
                tintColor = tintColor,
                glassIntensity = glassIntensity,
                size = 72.dp,
                liveIconType = liveType
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = activeTarget.app.label,
                color = Color.White,
                fontSize = 17.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(14.dp))

            LiquidGlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                intensity = (glassIntensity + 0.25f).coerceAtMost(1f),
                darkBackdrop = true,
                elevation = 22.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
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
                            label = "Quitar del Inicio (dejar en Biblioteca)",
                            icon = Icons.Rounded.RemoveCircleOutline,
                            onClick = onRemoveFromHome
                        )
                        MenuDivider()
                    } else if (onAddToHome != null) {
                        MenuActionRow(
                            label = "Agregar a pantalla de inicio",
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
}

/**
 * Haptic Touch context menu for Folders (Open/Rename, Dissolve folder, Edit Home Screen).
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
    IosOriginPopContainer(
        target = target,
        sourceBounds = target?.sourceBounds,
        scrimMaxAlpha = 0.36f,
        onProgressChanged = onProgressChanged,
        onDismiss = onDismiss
    ) { activeTarget, _ ->
        Column(
            modifier = Modifier
                .widthIn(max = 280.dp)
                .padding(horizontal = 24.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = activeTarget.folder.name,
                color = Color.White,
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(14.dp))
            LiquidGlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                intensity = (glassIntensity + 0.25f).coerceAtMost(1f),
                darkBackdrop = true,
                elevation = 22.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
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
            .padding(horizontal = 16.dp, vertical = 12.5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = tint,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint.copy(alpha = 0.90f),
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun MenuDivider() {
    HorizontalDivider(
        thickness = 0.5.dp,
        color = Color.White.copy(alpha = 0.14f)
    )
}
