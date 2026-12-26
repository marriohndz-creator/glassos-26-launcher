package com.glassos.launcher.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dock
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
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
import com.glassos.launcher.ui.theme.IosMotion
import com.glassos.launcher.ui.theme.LiquidGlassSurface
import com.glassos.launcher.viewmodel.ContextMenuTarget

/**
 * Authentic iOS 26 Haptic Touch frosted Liquid Glass context menu overlay.
 */
@Composable
fun HapticTouchMenuOverlay(
    target: ContextMenuTarget?,
    iconCache: IconCache,
    iconStyle: IconStyle,
    tintColor: Color,
    glassIntensity: Float,
    onDismiss: () -> Unit,
    onShortcutClick: (AppShortcutItem) -> Unit,
    onEditHomeScreen: () -> Unit,
    onToggleDock: () -> Unit,
    onMoveToFolder: () -> Unit,
    onRemoveFromFolder: (() -> Unit)?,
    onAppInfo: () -> Unit,
    onUninstall: () -> Unit
) {
    AnimatedVisibility(
        visible = target != null,
        enter = fadeIn(IosMotion.snappy()) + scaleIn(initialScale = 0.86f, animationSpec = IosMotion.snappy()),
        exit = fadeOut(tween(130)) + scaleOut(targetScale = 0.90f, animationSpec = tween(130))
    ) {
        if (target != null) {
            val bitmap = rememberAppIconBitmap(target.app, iconCache)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 285.dp)
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Hero popped icon preview
                    IosIconTile(
                        bitmap = bitmap,
                        fallbackLetter = target.app.label.firstOrNull()?.uppercase() ?: "?",
                        iconStyle = iconStyle,
                        tintColor = tintColor,
                        glassIntensity = glassIntensity,
                        size = 76.dp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = target.app.label,
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    // Liquid Glass menu panel
                    LiquidGlassSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        intensity = (glassIntensity + 0.25f).coerceAtMost(1f),
                        darkBackdrop = true,
                        elevation = 22.dp
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            // Dynamic Android App Shortcuts
                            target.shortcuts.forEach { shortcut ->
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
                                label = if (target.isInDock) "Quitar del Dock" else "Fijar en el Dock",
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

                            MenuActionRow(
                                label = "Información de la app",
                                icon = Icons.Rounded.Info,
                                onClick = onAppInfo
                            )

                            if (!target.app.isSystemApp) {
                                MenuDivider()
                                MenuActionRow(
                                    label = "Eliminar app",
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
            .padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = tint,
            fontSize = 15.sp,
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
            modifier = Modifier.size(19.dp)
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
