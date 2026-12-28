package com.glassos.launcher.ui.sheets

import kotlin.math.roundToInt
import com.glassos.launcher.data.HomeScene
import android.net.Uri
import android.content.ClipboardManager
import com.glassos.launcher.ui.spotlight.SearchSource
import android.widget.Toast
import com.glassos.launcher.system.SystemWallpaper
import androidx.compose.material.icons.rounded.AutoAwesome
import com.glassos.launcher.ui.theme.DarkGlassInk
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassos.launcher.BuildConfig
import com.glassos.launcher.data.BuiltInWidgetType
import com.glassos.launcher.data.HomeItem
import com.glassos.launcher.data.IconStyle
import com.glassos.launcher.data.LauncherSettings
import com.glassos.launcher.data.WidgetSize
import com.glassos.launcher.system.AppUpdater
import com.glassos.launcher.system.InstallLaunchResult
import com.glassos.launcher.system.NotificationBadgeStore
import com.glassos.launcher.system.UpdateCheckResult
import com.glassos.launcher.ui.components.LiquidGlassSegmented
import com.glassos.launcher.ui.components.LiquidGlassSlider
import com.glassos.launcher.ui.components.LiquidGlassSwitch
import com.glassos.launcher.ui.theme.GlassPalette
import com.glassos.launcher.ui.theme.IosMotion
import com.glassos.launcher.ui.theme.LiquidGlassSurface
import com.glassos.launcher.ui.theme.liquidPress
import kotlinx.coroutines.launch

private enum class CustomizeTab(val label: String) {
    STYLE("Estilo"),
    LAYOUT("Diseño"),
    SCENES("Pantallas"),
    SYSTEM("Sistema")
}

/**
 * Studio-grade iOS 26 Live-Preview Customization Sheet:
 * compact floating bottom panel leaving the real Home Screen crystal-clear above so every change
 * (icon style, glass intensity, Play Store icon pack, grid size) previews live in real time!
 */
@Composable
fun CustomizeLauncherOverlay(
    visible: Boolean,
    settings: LauncherSettings,
    installedIconPacks: List<com.glassos.launcher.data.InstalledIconPack>,
    scenes: List<HomeScene>,
    sceneId: String?,
    startOnScenes: Boolean,
    maxRows: Int,
    wallpaperColor: Color,
    onSaveScene: (String) -> Unit,
    onUseScene: (String) -> Unit,
    onDeleteScene: (String) -> Unit,
    onDismiss: () -> Unit,
    onUpdateSettings: ((LauncherSettings) -> LauncherSettings) -> Unit,
    onPickCustomWallpaper: () -> Unit,
    onSetDefaultLauncher: () -> Unit,
    hasLayoutBackup: Boolean,
    onTidyHome: () -> Unit,
    onRestoreHome: () -> Unit,
    onToggleSearchSource: (SearchSource, Boolean) -> Unit,
    hasYouTubeKey: Boolean,
    onConnectYouTube: (String, (String) -> Unit) -> Unit,
    onDisconnectYouTube: () -> Unit
) {
    val context = LocalContext.current
    val badgeAccessGranted = remember(visible) { NotificationBadgeStore.isAccessGranted(context) }
    var activeTab by remember(visible) { mutableStateOf(if (startOnScenes) CustomizeTab.SCENES else CustomizeTab.STYLE) }
    com.glassos.launcher.ui.spotlight.KeyboardMakesRoom(visible && activeTab == CustomizeTab.SCENES)
    val sheetScope = rememberCoroutineScope()
    var systemWallpaperStep by remember(
        visible, settings.useCustomWallpaper, settings.useBuiltInIosWallpaper, settings.customWallpaperVersion
    ) { mutableStateOf(SystemWallpaperStep.IDLE) }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(IosMotion.snappy()) + slideInVertically(initialOffsetY = { it / 2 }, animationSpec = IosMotion.fluid()),
        exit = fadeOut(tween(150)) + slideOutVertically(targetOffsetY = { it / 2 }, animationSpec = tween(150))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.08f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.BottomCenter
        ) {
            LiquidGlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .heightIn(max = 420.dp)
                    .navigationBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                shape = RoundedCornerShape(30.dp),
                intensity = 0.88f,
                lightBackdrop = true,
                elevation = 24.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Compact Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Cristal 26",
                                color = DarkGlassInk,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "v${BuildConfig.VERSION_NAME}",
                                color = GlassPalette.AccentBlue.copy(alpha = 0.85f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .liquidPress(shape = CircleShape, onClick = onDismiss)
                                .background(DarkGlassInk.copy(alpha = 0.14f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Cerrar",
                                tint = DarkGlassInk,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    // Draggable iOS 26 Liquid Glass Segmented Tab Bar
                    LiquidGlassSegmented(
                        options = CustomizeTab.entries.map { it.label },
                        selectedIndex = activeTab.ordinal,
                        onSelected = { idx -> activeTab = CustomizeTab.entries[idx] },
                        height = 38.dp
                    )

                    // Tab Body (scrollable inside compact height so top Home Screen stays visible!)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        when (activeTab) {
                            CustomizeTab.STYLE -> {
                                SectionLabel("ESTILO DE ÍCONOS")
                                LiquidGlassSegmented(
                                    options = IconStyle.entries.map { it.label },
                                    selectedIndex = settings.iconStyle.ordinal,
                                    onSelected = { idx ->
                                        onUpdateSettings { it.copy(iconStyle = IconStyle.entries[idx]) }
                                    },
                                    height = 38.dp,
                                    accentHighlight = GlassPalette.AccentBlue
                                )

                                if (settings.iconStyle == IconStyle.TINTED) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .liquidPress(shape = CircleShape, onClick = { onUpdateSettings { it.copy(wallpaperTint = true) } })
                                                .clip(CircleShape)
                                                .background(wallpaperColor)
                                                .border(if (settings.wallpaperTint) 2.2.dp else 0.8.dp, if (settings.wallpaperTint) DarkGlassInk else DarkGlassInk.copy(alpha = 0.18f), CircleShape)
                                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                        ) { Text("Tu fondo", color = Color(0xFF0A0D14), fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                                        GlassPalette.TintPresets.forEach { argb ->
                                            val isSel = !settings.wallpaperTint && settings.tintColorArgb == argb
                                            Box(
                                                modifier = Modifier
                                                    .size(26.dp)
                                                    .liquidPress(
                                                        shape = CircleShape,
                                                        onClick = { onUpdateSettings { it.copy(tintColorArgb = argb, wallpaperTint = false) } }
                                                    )
                                                    .clip(CircleShape)
                                                    .background(Color(argb))
                                                    .border(
                                                        width = if (isSel) 2.2.dp else 0.8.dp,
                                                        color = if (isSel) DarkGlassInk else DarkGlassInk.copy(alpha = 0.18f),
                                                        shape = CircleShape
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (isSel) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Check,
                                                        contentDescription = null,
                                                        tint = Color(0xFF0A0D14),
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        SectionLabel("INTENSIDAD DEL CRISTAL")
                                        Text(
                                            text = "${(settings.glassIntensity * 100).toInt()}%",
                                            color = GlassPalette.AccentBlue,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    LiquidGlassSlider(
                                        value = settings.glassIntensity,
                                        onValueChange = { v -> onUpdateSettings { it.copy(glassIntensity = v) } },
                                        valueRange = 0.2f..1.0f
                                    )
                                }

                                SectionLabel("PAQUETE DE ÍCONOS")
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ToggleChip(
                                        label = "Pixel HD (Nítido)",
                                        selected = settings.iconPackPackage == null && !settings.useIos26IconPack,
                                        onClick = {
                                            onUpdateSettings {
                                                it.copy(iconPackPackage = null, useIos26IconPack = false)
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                    ToggleChip(
                                        label = "Pack iOS 26",
                                        selected = settings.iconPackPackage == null && settings.useIos26IconPack,
                                        onClick = {
                                            onUpdateSettings {
                                                it.copy(iconPackPackage = null, useIos26IconPack = true)
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (installedIconPacks.isNotEmpty()) {
                                    installedIconPacks.chunked(2).forEach { pair ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            pair.forEach { pack ->
                                                ToggleChip(
                                                    label = pack.label,
                                                    selected = settings.iconPackPackage == pack.packageName,
                                                    onClick = {
                                                        onUpdateSettings {
                                                            it.copy(iconPackPackage = pack.packageName, useIos26IconPack = false)
                                                        }
                                                    },
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                            if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }

                                SectionLabel("FONDO")
                                val wallpaperModeIdx = when {
                                    settings.useCustomWallpaper -> 0
                                    settings.useBuiltInIosWallpaper -> 1
                                    else -> 2
                                }
                                LiquidGlassSegmented(
                                    options = listOf("Tu foto", "iOS 26", "Sistema"),
                                    selectedIndex = wallpaperModeIdx,
                                    onSelected = { idx ->
                                        when (idx) {
                                            0 -> onPickCustomWallpaper()
                                            1 -> onUpdateSettings {
                                                it.copy(useCustomWallpaper = false, useBuiltInIosWallpaper = true)
                                            }
                                            else -> onUpdateSettings {
                                                it.copy(useCustomWallpaper = false, useBuiltInIosWallpaper = false)
                                            }
                                        }
                                    },
                                    height = 38.dp,
                                    accentHighlight = GlassPalette.AccentBlue
                                )
                                ActionPillButton(
                                    icon = Icons.Rounded.Widgets,
                                    text = "Elegir foto de la galería",
                                    accentColor = GlassPalette.AccentBlue,
                                    onClick = onPickCustomWallpaper
                                )
                                if (settings.useCustomWallpaper || settings.useBuiltInIosWallpaper) {
                                    // Replaces the phone's own wallpaper, so it asks for a second tap
                                    ActionPillButton(
                                        icon = Icons.Rounded.Widgets,
                                        text = when (systemWallpaperStep) {
                                            SystemWallpaperStep.IDLE -> "Usar también al cerrar apps"
                                            SystemWallpaperStep.CONFIRM -> "Reemplaza el fondo del teléfono: confirmar"
                                            SystemWallpaperStep.WORKING -> "Aplicando…"
                                            SystemWallpaperStep.DONE -> "Listo, fondo aplicado"
                                            SystemWallpaperStep.FAILED -> "Tu teléfono no lo permitió"
                                        },
                                        accentColor = GlassPalette.AccentBlue,
                                        onClick = {
                                            when (systemWallpaperStep) {
                                                SystemWallpaperStep.CONFIRM -> {
                                                    systemWallpaperStep = SystemWallpaperStep.WORKING
                                                    sheetScope.launch {
                                                        val ok = SystemWallpaper.matchLauncher(
                                                            context.applicationContext,
                                                            settings.useCustomWallpaper
                                                        )
                                                        systemWallpaperStep =
                                                            if (ok) SystemWallpaperStep.DONE else SystemWallpaperStep.FAILED
                                                    }
                                                }
                                                SystemWallpaperStep.WORKING -> Unit
                                                else -> systemWallpaperStep = SystemWallpaperStep.CONFIRM
                                            }
                                        }
                                    )
                                }
                            }

                            CustomizeTab.LAYOUT -> {
                                SectionLabel("COLUMNAS")
                                LiquidGlassSegmented(
                                    options = listOf("3", "4", "5", "6"),
                                    selectedIndex = settings.columns.coerceIn(3, 6) - 3,
                                    onSelected = { idx -> onUpdateSettings { it.copy(columns = idx + 3) } },
                                    height = 38.dp
                                )
                                SectionLabel("FILAS")
                                val rowChoices = listOf<Int?>(null) + (4..maxRows).toList()
                                LiquidGlassSegmented(
                                    options = rowChoices.map { it?.toString() ?: "Auto" },
                                    selectedIndex = rowChoices.indexOf(settings.rows).coerceAtLeast(0),
                                    onSelected = { idx -> onUpdateSettings { it.copy(rows = rowChoices.getOrNull(idx)) } },
                                    height = 38.dp
                                )
                                SizeSlider("TAMAÑO DE ÍCONOS", settings.iconScale, 0.75f..1.25f) { v ->
                                    // The old "large icons" switch also hid the names
                                    onUpdateSettings { it.copy(iconScale = v, largeIcons = false, showLabels = it.showLabels && !it.largeIcons) }
                                }
                                SizeSlider("TAMAÑO DE NOMBRES", settings.labelScale, 0.8f..1.4f) { v ->
                                    onUpdateSettings { it.copy(labelScale = v) }
                                }

                                SettingSwitchRow(
                                    title = "Mostrar nombres de apps",
                                    checked = settings.showLabels && !settings.largeIcons,
                                    onCheckedChange = { onUpdateSettings { s -> s.copy(showLabels = it, largeIcons = false) } }
                                )
                                SettingSwitchRow(
                                    title = "Abrir apps creciendo desde el ícono",
                                    checked = settings.popOpenAnimation,
                                    onCheckedChange = { onUpdateSettings { s -> s.copy(popOpenAnimation = it) } }
                                )
                                // Android alone decides how long an app window takes to open; this is where to change it
                                val systemSpeed = remember(visible) {
                                    Settings.Global.getFloat(
                                        context.contentResolver, Settings.Global.TRANSITION_ANIMATION_SCALE, 1f
                                    )
                                }
                                ActionPillButton(
                                    icon = Icons.Rounded.AutoAwesome,
                                    text = "Velocidad de apertura: " + when {
                                        systemSpeed <= 0f -> "sin animación"
                                        systemSpeed == 1f -> "normal"
                                        else -> "${systemSpeed}x"
                                    } + " ›",
                                    accentColor = GlassPalette.AccentBlue,
                                    onClick = { openAnimationSpeedSettings(context) }
                                )
                                SettingSwitchRow(
                                    title = "Agregar apps nuevas al inicio",
                                    checked = settings.newAppsToHome,
                                    onCheckedChange = { onUpdateSettings { s -> s.copy(newAppsToHome = it) } }
                                )
                                SettingSwitchRow(
                                    title = "Píldora «Buscar» sobre el Dock",
                                    checked = settings.showSearchPill,
                                    onCheckedChange = { onUpdateSettings { s -> s.copy(showSearchPill = it) } }
                                )
                                SettingSwitchRow(
                                    title = "Bajar notificaciones deslizando a la derecha",
                                    checked = settings.rightSwipeNotifications,
                                    onCheckedChange = { onUpdateSettings { s -> s.copy(rightSwipeNotifications = it) } }
                                )
                                SettingSwitchRow(
                                    title = "Globos rojos de notificación",
                                    checked = settings.enableBadges,
                                    onCheckedChange = { onUpdateSettings { s -> s.copy(enableBadges = it) } }
                                )
                                SettingSwitchRow(
                                    title = "Vibración háptica iOS",
                                    checked = settings.enableHaptics,
                                    onCheckedChange = { onUpdateSettings { s -> s.copy(enableHaptics = it) } }
                                )
                            }

                            CustomizeTab.SCENES -> ScenesTab(scenes, sceneId, onSaveScene, onUseScene, onDeleteScene)

                            CustomizeTab.SYSTEM -> {
                                if (settings.enableBadges && !badgeAccessGranted) {
                                    ActionPillButton(
                                        icon = Icons.Rounded.NotificationsActive,
                                        text = "Activar permiso de globos de notificación",
                                        accentColor = Color(0xFFFF9F0A),
                                        onClick = { openNotificationAccessSettings(context) }
                                    )
                                }

                                InAppUpdaterCard(context = context)

                                SectionLabel("SPOTLIGHT BUSCA EN")
                                SettingSwitchRow(
                                    title = "Contactos",
                                    checked = settings.searchContacts,
                                    onCheckedChange = { onToggleSearchSource(SearchSource.CONTACTS, it) }
                                )
                                SettingSwitchRow(
                                    title = "Agenda",
                                    checked = settings.searchCalendar,
                                    onCheckedChange = { onToggleSearchSource(SearchSource.CALENDAR, it) }
                                )
                                SettingSwitchRow(
                                    title = "Música que escuchas",
                                    checked = settings.searchMusic,
                                    onCheckedChange = { onToggleSearchSource(SearchSource.MUSIC, it) }
                                )
                                SettingSwitchRow(
                                    title = "Internet",
                                    checked = settings.searchWeb,
                                    onCheckedChange = { onToggleSearchSource(SearchSource.WEB, it) }
                                )
                                if (settings.searchWeb) {
                                    if (hasYouTubeKey) {
                                        ActionPillButton(
                                            icon = Icons.Rounded.RestartAlt,
                                            text = "Quitar clave de YouTube",
                                            accentColor = Color(0xFFFF9F0A),
                                            onClick = onDisconnectYouTube
                                        )
                                    } else {
                                        ActionPillButton(
                                            icon = Icons.Rounded.AutoAwesome,
                                            text = "Pegar clave de YouTube copiada",
                                            accentColor = GlassPalette.AccentBlue,
                                            onClick = {
                                                val clip = (context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                                                    ?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString().orEmpty()
                                                onConnectYouTube(clip) { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
                                            }
                                        )
                                        ActionPillButton(
                                            icon = Icons.Rounded.Widgets,
                                            text = "Obtener una clave gratis",
                                            accentColor = GlassPalette.AccentBlue,
                                            onClick = {
                                                runCatching {
                                                    context.startActivity(
                                                        Intent(Intent.ACTION_VIEW, Uri.parse("https://console.cloud.google.com/apis/library/youtube.googleapis.com"))
                                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    )
                                                }
                                            }
                                        )
                                    }
                                }

                                ActionPillButton(
                                    icon = Icons.Rounded.Home,
                                    text = "Establecer como launcher predeterminado",
                                    accentColor = GlassPalette.AccentBlue,
                                    onClick = onSetDefaultLauncher
                                )
                                ActionPillButton(
                                    icon = Icons.Rounded.AutoAwesome,
                                    text = "Ordenar mi inicio",
                                    accentColor = GlassPalette.AccentBlue,
                                    onClick = onTidyHome
                                )
                                if (hasLayoutBackup) {
                                    ActionPillButton(
                                        icon = Icons.Rounded.RestartAlt,
                                        text = "Restaurar mi pantalla anterior",
                                        accentColor = Color(0xFFFF9F0A),
                                        onClick = onRestoreHome
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InAppUpdaterCard(context: Context) {
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var statusText by remember {
        mutableStateOf("Instalada: v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})")
    }
    var availableUpdate by remember { mutableStateOf<UpdateCheckResult.UpdateAvailable?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(DarkGlassInk.copy(alpha = 0.08f))
            .border(0.8.dp, DarkGlassInk.copy(alpha = 0.16f), RoundedCornerShape(20.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Actualización rápida (GitHub)",
                    color = DarkGlassInk,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = statusText,
                    color = DarkGlassInk.copy(alpha = 0.70f),
                    fontSize = 12.sp
                )
            }
        }

        if (downloading) {
            LinearProgressIndicator(
                progress = { progress },
                color = GlassPalette.AccentBlue,
                trackColor = DarkGlassInk.copy(alpha = 0.18f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
            )
        }

        val pending = availableUpdate
        if (pending != null && !downloading) {
            ActionPillButton(
                icon = Icons.Rounded.SystemUpdate,
                text = if (AppUpdater.canRequestPackageInstalls(context)) {
                    "Descargar e instalar ${pending.tagName}"
                } else {
                    "1. Permitir e instalar ${pending.tagName}"
                },
                accentColor = GlassPalette.BatteryGreen,
                onClick = {
                    val cached = AppUpdater.installCachedApkForTagIfValid(context, pending.tagName)
                    if (cached != null) {
                        statusText = "Instalando v${cached.versionName} (build ${cached.versionCode})…"
                        return@ActionPillButton
                    }
                    downloading = true
                    progress = 0f
                    statusText = "Descargando ${pending.tagName}…"
                    scope.launch {
                        val res = AppUpdater.downloadAndTriggerInstall(
                            context = context,
                            tagName = pending.tagName,
                            apkUrl = pending.apkUrl
                        ) { p ->
                            progress = p
                            statusText = "Descargando ${pending.tagName} (${(p * 100).toInt()}%)…"
                        }
                        downloading = false
                        statusText = when (val value = res.getOrNull()) {
                            is InstallLaunchResult.InstallerOpened ->
                                "Abriendo instalador v${value.versionName} (build ${value.versionCode})"
                            InstallLaunchResult.NeedUnknownSourcesPermission ->
                                "Activa «Permitir desde esta fuente», vuelve y toca el botón otra vez"
                            null ->
                                "Error: ${res.exceptionOrNull()?.localizedMessage ?: "reintenta"}"
                        }
                    }
                }
            )
        } else {
            ActionPillButton(
                icon = Icons.Rounded.SystemUpdate,
                text = when {
                    downloading -> "Descargando ${(progress * 100).toInt()}%…"
                    checking -> "Buscando actualización…"
                    else -> "Buscar actualización"
                },
                accentColor = GlassPalette.AccentBlue,
                onClick = {
                    if (checking || downloading) return@ActionPillButton
                    checking = true
                    statusText = "Consultando GitHub Releases…"
                    scope.launch {
                        when (val result = AppUpdater.checkLatestRelease(context)) {
                            is UpdateCheckResult.UpdateAvailable -> {
                                availableUpdate = result
                                statusText = "¡Nueva versión disponible: ${result.tagName}!"
                            }
                            is UpdateCheckResult.UpToDate -> {
                                availableUpdate = null
                                statusText = "Al día: v${result.currentVersion} (build ${BuildConfig.VERSION_CODE})"
                            }
                            is UpdateCheckResult.Error -> {
                                statusText = "No se pudo comprobar: ${result.message}"
                            }
                        }
                        checking = false
                    }
                }
            )
        }
    }
}

/**
 * Quick Liquid Glass Folder Picker / Create Folder dialog.
 */
@Composable
fun FolderPickerOverlay(
    appKey: String?,
    existingFolders: List<HomeItem.FolderSlot>,
    onDismiss: () -> Unit,
    onSelectFolder: (folderId: String?, newFolderName: String?) -> Unit
) {
    AnimatedVisibility(
        visible = appKey != null,
        enter = fadeIn(IosMotion.snappy()),
        exit = fadeOut(tween(140))
    ) {
        if (appKey != null) {
            var newName by remember { mutableStateOf("") }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.18f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    ),
                contentAlignment = Alignment.Center
            ) {
                LiquidGlassSurface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .imePadding()
                        .padding(horizontal = 24.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        ),
                    shape = RoundedCornerShape(30.dp),
                    intensity = 0.85f,
                    lightBackdrop = true,
                    elevation = 22.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Mover a carpeta",
                            color = DarkGlassInk,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )

                        // Create new folder field
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(DarkGlassInk.copy(alpha = 0.12f))
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CreateNewFolder,
                                contentDescription = null,
                                tint = GlassPalette.AccentBlue,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Box(modifier = Modifier.weight(1f)) {
                                if (newName.isEmpty()) {
                                    Text(
                                        text = "Nombre de nueva carpeta…",
                                        color = DarkGlassInk.copy(alpha = 0.50f),
                                        fontSize = 14.5.sp
                                    )
                                }
                                BasicTextField(
                                    value = newName,
                                    onValueChange = { newName = it.take(22) },
                                    singleLine = true,
                                    cursorBrush = SolidColor(GlassPalette.AccentBlue),
                                    textStyle = TextStyle(color = DarkGlassInk, fontSize = 15.sp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(GlassPalette.AccentBlue)
                                    .clickable {
                                        onSelectFolder(null, newName.ifBlank { "Carpeta" })
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = "Crear",
                                    color = Color.White,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        if (existingFolders.isNotEmpty()) {
                            SectionLabel("CARPETAS EXISTENTES")
                            existingFolders.forEach { folder ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(DarkGlassInk.copy(alpha = 0.08f))
                                        .clickable { onSelectFolder(folder.id, null) }
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Folder,
                                        contentDescription = null,
                                        tint = DarkGlassInk.copy(alpha = 0.85f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = "${folder.name} (${folder.appKeys.size})",
                                        color = DarkGlassInk,
                                        fontSize = 15.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Quick inline Liquid Glass Note Editor for Note widgets.
 */
@Composable
fun NoteEditorOverlay(
    widgetId: String?,
    initialText: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    AnimatedVisibility(
        visible = widgetId != null,
        enter = fadeIn(IosMotion.snappy()),
        exit = fadeOut(tween(140))
    ) {
        if (widgetId != null) {
            var text by remember(widgetId) { mutableStateOf(initialText) }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.18f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    ),
                contentAlignment = Alignment.Center
            ) {
                LiquidGlassSurface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .imePadding()
                        .padding(horizontal = 24.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        ),
                    shape = RoundedCornerShape(30.dp),
                    intensity = 0.85f,
                    lightBackdrop = true,
                    elevation = 22.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Editar nota rápida",
                            color = DarkGlassInk,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 100.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(DarkGlassInk.copy(alpha = 0.10f))
                                .padding(14.dp)
                        ) {
                            BasicTextField(
                                value = text,
                                onValueChange = { text = it.take(220) },
                                cursorBrush = SolidColor(Color(0xFFFF9F0A)),
                                textStyle = TextStyle(
                                    color = DarkGlassInk,
                                    fontSize = 15.sp,
                                    lineHeight = 20.sp
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Text(
                                text = "Cancelar",
                                color = DarkGlassInk.copy(alpha = 0.72f),
                                fontSize = 14.5.sp,
                                modifier = Modifier
                                    .clickable(onClick = onDismiss)
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(GlassPalette.AccentBlue)
                                    .clickable { onSave(text) }
                                    .padding(horizontal = 18.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "Guardar",
                                    color = Color.White,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.SemiBold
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
private fun SizeSlider(title: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        SectionLabel(title)
        Text(
            "${(value * 100).roundToInt()}%", color = GlassPalette.AccentBlue, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clickable { onChange(1f) }
        )
    }
    // Steps of 5 %, so it is easy to come back to the same size
    LiquidGlassSlider(value = value, onValueChange = { onChange((it * 20).roundToInt() / 20f) }, valueRange = range)
}

@Composable
private fun ScenesTab(
    scenes: List<HomeScene>, sceneId: String?, onSave: (String) -> Unit, onUse: (String) -> Unit, onDelete: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf<String?>(null) }
    Text(
        if (scenes.isEmpty()) "Guarda tu inicio completo: apps, Dock, widgets, estilo y fondo. Luego cambias de uno a otro con un toque."
        else "Lo que cambies se queda en la pantalla que estés usando. Doble toque en un espacio vacío del inicio abre esta lista.",
        color = DarkGlassInk.copy(alpha = 0.7f), fontSize = 13.sp, lineHeight = 17.sp
    )
    scenes.forEach { scene ->
        val using = scene.id == sceneId
        val apps = scene.dockAppKeys.size + scene.pages.flatten().sumOf { if (it is HomeItem.FolderSlot) it.appKeys.size else 1 }
        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                .background(if (using) GlassPalette.AccentBlue.copy(alpha = 0.16f) else DarkGlassInk.copy(alpha = 0.08f))
                .border(if (using) 1.2.dp else 0.7.dp, if (using) GlassPalette.AccentBlue else DarkGlassInk.copy(alpha = 0.16f), RoundedCornerShape(18.dp))
                .clickable { onUse(scene.id) }.padding(start = 16.dp, top = 6.dp, bottom = 6.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(scene.name, color = DarkGlassInk, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text(
                    (if (using) "En uso · " else "") + "$apps apps · ${scene.widgets.size} widgets",
                    color = DarkGlassInk.copy(alpha = 0.64f), fontSize = 12.5.sp
                )
            }
            Text(
                if (deleting == scene.id) "¿Borrar?" else "Borrar",
                color = Color(0xFFC81E2B), fontSize = 13.sp, fontWeight = if (deleting == scene.id) FontWeight.Bold else FontWeight.Medium,
                modifier = Modifier.clip(CircleShape).clickable {
                    if (deleting == scene.id) onDelete(scene.id) else deleting = scene.id
                }.padding(horizontal = 12.dp, vertical = 12.dp)
            )
        }
    }
    SectionLabel("GUARDAR LA PANTALLA ACTUAL COMO")
    val ideas = listOf("Trabajo", "Noche", "Casa", "Viaje").filter { idea -> scenes.none { it.name.equals(idea, ignoreCase = true) } }
    if (ideas.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { ideas.forEach { idea -> Chip(idea) { onSave(idea) } } }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f).clip(RoundedCornerShape(15.dp)).background(DarkGlassInk.copy(alpha = 0.09f)).padding(horizontal = 14.dp, vertical = 11.dp)) {
            if (name.isEmpty()) Text("Otro nombre", color = DarkGlassInk.copy(alpha = 0.5f), fontSize = 14.5.sp)
            BasicTextField(
                value = name, onValueChange = { name = it.take(24) }, singleLine = true, cursorBrush = SolidColor(GlassPalette.AccentBlue),
                textStyle = TextStyle(color = DarkGlassInk, fontSize = 14.5.sp), modifier = Modifier.fillMaxWidth()
            )
        }
        Chip("Guardar") {
            if (name.isNotBlank()) onSave(name)
            name = ""
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        color = DarkGlassInk.copy(alpha = 0.62f),
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.9.sp
    )
}

@Composable
private fun ToggleChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .liquidPress(shape = shape, onClick = onClick)
            .clip(shape)
            .background(
                if (selected) GlassPalette.AccentBlue.copy(alpha = 0.16f)
                else DarkGlassInk.copy(alpha = 0.09f)
            )
            .border(
                width = if (selected) 1.2.dp else 0.7.dp,
                color = if (selected) GlassPalette.AccentBlue else DarkGlassInk.copy(alpha = 0.16f),
                shape = shape
            )
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = DarkGlassInk,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = DarkGlassInk.copy(alpha = 0.92f),
            fontSize = 14.5.sp,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        )
        LiquidGlassSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun ActionPillButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    accentColor: Color,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liquidPress(shape = shape, onClick = onClick)
            .clip(shape)
            .background(accentColor.copy(alpha = 0.15f))
                        .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = DarkGlassInk,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            color = DarkGlassInk,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

private fun openNotificationAccessSettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    }
}

private enum class SystemWallpaperStep { IDLE, CONFIRM, WORKING, DONE, FAILED }

/** The window animation scale lives in Developer options, which are hidden until the user turns them on. */
private fun openAnimationSpeedSettings(context: Context) {
    val enabled = Settings.Global.getInt(
        context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0
    ) == 1
    val (action, hint) = if (enabled) {
        Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS to
            "Busca «Escala de animación de transición» y elige 1.5x"
    } else {
        Settings.ACTION_DEVICE_INFO_SETTINGS to
            "Toca 7 veces «Número de compilación» y vuelve a este botón"
    }
    runCatching {
        context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        Toast.makeText(context, hint, Toast.LENGTH_LONG).show()
    }
}
