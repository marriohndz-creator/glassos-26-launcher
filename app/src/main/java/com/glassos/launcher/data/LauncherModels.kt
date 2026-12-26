package com.glassos.launcher.data

import androidx.compose.runtime.Immutable
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

enum class AppCategory(val displayName: String, val order: Int) {
    SOCIAL("Redes sociales", 0),
    PRODUCTIVITY("Productividad", 1),
    ENTERTAINMENT("Entretenimiento", 2),
    CREATIVITY("Foto y video", 3),
    INFORMATION("Información", 4),
    UTILITIES("Utilidades", 5),
    TRAVEL("Viajes y mapas", 6),
    SHOPPING("Compras y finanzas", 7),
    GAMES("Juegos", 8),
    OTHER("Otras", 9)
}

@Immutable
data class AppInfo(
    val key: String,
    val packageName: String,
    val activityName: String,
    val label: String,
    val category: AppCategory,
    val isSystemApp: Boolean
)

@Immutable
data class AppShortcutItem(
    val id: String,
    val packageName: String,
    val label: String
)

@Serializable
sealed interface HomeItem {
    val id: String

    @Serializable
    @SerialName("app")
    @Immutable
    data class AppSlot(
        override val id: String,
        val appKey: String
    ) : HomeItem

    @Serializable
    @SerialName("folder")
    @Immutable
    data class FolderSlot(
        override val id: String,
        val name: String,
        val appKeys: List<String>
    ) : HomeItem
}

@Serializable
enum class BuiltInWidgetType(val displayName: String, val subtitle: String) {
    SMART_STACK("Resumen Glass 26", "Hora, fecha y batería en un solo módulo"),
    CLOCK("Reloj", "Reloj analógico y digital estilo iOS 26"),
    CALENDAR("Calendario", "Día actual y vista mensual rápida"),
    BATTERY("Batería Pixel", "Nivel de carga con aro Liquid Glass"),
    NOTE("Nota rápida", "Recordatorio fijado en tu pantalla")
}

@Serializable
enum class WidgetSize {
    SMALL_2X2,
    MEDIUM_4X2
}

@Serializable
@Immutable
data class HomeWidgetItem(
    val id: String,
    val type: BuiltInWidgetType,
    val size: WidgetSize,
    val pageIndex: Int = 0,
    val noteText: String = "Toca para escribir una nota rápida…"
)

@Serializable
enum class IconStyle(val label: String) {
    LIQUID_GLASS("Cristal 26"),
    CLASSIC("Clásico"),
    DARK("Oscuro"),
    TINTED("Tintado")
}

@Serializable
enum class LaunchAnimMode(val label: String) {
    GLASS_POPUP("Pop-up Cristal 26"),
    ILAUNCHER_NATIVE("Nativa iLauncher")
}

@Serializable
enum class AnimFeelPreset(
    val label: String,
    val openDurationMs: Int,
    val launchTriggerProgress: Float,
    val returnStiffness: Float,
    val returnDamping: Float
) {
    FAST("Rápida", 250, 0.74f, 320f, 0.88f),
    IOS_BALANCED("iOS 26", 335, 0.78f, 235f, 0.86f),
    SMOOTH("Suave", 420, 0.82f, 180f, 0.85f)
}

@Serializable
@Immutable
data class LauncherSettings(
    val iconStyle: IconStyle = IconStyle.LIQUID_GLASS,
    val tintColorArgb: Long = 0xFF64D2FF,
    val showLabels: Boolean = true,
    val largeIcons: Boolean = false,
    val columns: Int = 4,
    val glassIntensity: Float = 0.55f,
    val showSearchPill: Boolean = true,
    val enableBadges: Boolean = true,
    val enableHaptics: Boolean = true,
    val useIos26IconPack: Boolean = true,
    val useBuiltInIosWallpaper: Boolean = false,
    val launchAnimMode: LaunchAnimMode = LaunchAnimMode.GLASS_POPUP,
    val animFeelPreset: AnimFeelPreset = AnimFeelPreset.IOS_BALANCED
)

@Serializable
@Immutable
data class PersistedLayout(
    val pages: List<List<HomeItem>> = emptyList(),
    val dockAppKeys: List<String> = emptyList(),
    val widgets: List<HomeWidgetItem> = emptyList(),
    val recentLaunchedKeys: List<String> = emptyList(),
    val recentSearches: List<String> = emptyList(),
    val settings: LauncherSettings = LauncherSettings()
)
