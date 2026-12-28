package com.glassos.launcher.ui.sheets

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
    var activeTab by remember(visible) { mutableStateOf(CustomizeTab.STYLE) }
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
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        GlassPalette.TintPresets.forEach { argb ->
                                            val isSel = settings.tintColorArgb == argb
                                            Box(
                                                modifier = Modifier
                                                    .size(30.dp)
                                                    .liquidPress(
                                                        shape = CircleShape,
                                                        onClick = { onUpdateSettings { it.copy(tintColorArgb = argb) } }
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
                                SectionLabel("CUADRÍCULA")
                                LiquidGlassSegmented(
                                    options = listOf("Cuadrícula 4×6", "Cuadrícula 5×6"),
                                    selectedIndex = if (settings.columns == 5) 1 else 0,
                                    onSelected = { idx ->
                                        onUpdateSettings { it.copy(columns = if (idx == 1) 5 else 4) }
                                    },
                                    height = 38.dp
                                )
                                SectionLabel("TAMAÑO DE ÍCONOS")
                                LiquidGlassSegmented(
                                    options = listOf("Estándar", "Grandes (sin texto)"),
                                    selectedIndex = if (settings.largeIcons) 1 else 0,
                                    onSelected = { idx ->
                                        onUpdateSettings { it.copy(largeIcons = idx == 1) }
                                    },
                                    height = 38.dp
                                )

                                SettingSwitchRow(
                                    title = "Mostrar nombres de apps",
                                    checked = settings.showLabels,
                                    onCheckedChange = { onUpdateSettings { s -> s.copy(showLabels = it) } }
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
 * iOS 26 Liquid Glass Widget Gallery bottom sheet.
 */
@Composable
fun WidgetGalleryOverlay(
    visible: Boolean,
    currentPage: Int,
    onDismiss: () -> Unit,
    onAddWidget: (BuiltInWidgetType, WidgetSize, Int) -> Unit,
    onAddAndroidWidget: (Int) -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(IosMotion.snappy()) + slideInVertically(initialOffsetY = { it / 2 }, animationSpec = IosMotion.fluid()),
        exit = fadeOut(tween(150)) + slideOutVertically(targetOffsetY = { it / 2 }, animationSpec = tween(150))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.18f))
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
                    .heightIn(max = 580.dp)
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                shape = RoundedCornerShape(34.dp),
                intensity = 0.85f,
                lightBackdrop = true,
                elevation = 24.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Widgets,
                                contentDescription = null,
                                tint = GlassPalette.AccentBlue,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Widgets 2026",
                                color = DarkGlassInk,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .background(DarkGlassInk.copy(alpha = 0.16f), CircleShape)
                                .clickable(onClick = onDismiss),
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

                    // Prominent Real Android AppWidgetHost picker button
                    ActionPillButton(
                        icon = Icons.Rounded.Widgets,
                        text = "+ Widget real de Android (Pixel, Spotify, Clima…)",
                        accentColor = GlassPalette.AccentBlue,
                        onClick = { onAddAndroidWidget(currentPage) }
                    )

                    Text(
                        text = "Widgets integrados estilo iOS 26 (0% gasto en reposo):",
                        color = DarkGlassInk.copy(alpha = 0.65f),
                        fontSize = 12.sp
                    )

                    BuiltInWidgetType.entries
                        .filter { it != BuiltInWidgetType.ANDROID_WIDGET }
                        .forEach { type ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(DarkGlassInk.copy(alpha = 0.08f))
                                    .border(0.7.dp, DarkGlassInk.copy(alpha = 0.18f), RoundedCornerShape(22.dp))
                                    .padding(14.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Column {
                                        Text(
                                            text = type.displayName,
                                            color = DarkGlassInk,
                                            fontSize = 15.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = type.subtitle,
                                            color = DarkGlassInk.copy(alpha = 0.65f),
                                            fontSize = 12.sp
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        AddWidgetSizeButton(
                                            label = "+ Pequeño (2×2)",
                                            onClick = { onAddWidget(type, WidgetSize.SMALL_2X2, currentPage) },
                                            modifier = Modifier.weight(1f)
                                        )
                                        AddWidgetSizeButton(
                                            label = "+ Mediano (4×2)",
                                            onClick = { onAddWidget(type, WidgetSize.MEDIUM_4X2, currentPage) },
                                            modifier = Modifier.weight(1f)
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

@Composable
private fun AddWidgetSizeButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .liquidPress(shape = shape, onClick = onClick)
            .clip(shape)
            .background(GlassPalette.AccentBlue.copy(alpha = 0.14f))
            .border(0.8.dp, GlassPalette.AccentBlue.copy(alpha = 0.55f), shape)
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = null,
            tint = DarkGlassInk,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label.removePrefix("+ "),
            color = DarkGlassInk,
            fontSize = 12.5.sp,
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
