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
    val isSystemApp: Boolean,
    val installedAt: Long = 0L,
    /** The app's own name; [label] may be one the user gave it. */
    val originalLabel: String = label,
    /** An [IconSpec] chosen by the user, or null for the app's own icon. */
    val icon: String? = null
)

/** What the user changed about one app. */
@Serializable
@Immutable
data class AppLook(val name: String? = null, val icon: String? = null)

@Immutable
data class AppShortcutItem(
    val id: String,
    val packageName: String,
    val label: String
)

/** A cell of the Home grid, counted from the top left. */
@Serializable
@Immutable
data class Spot(val col: Int, val row: Int)

@Serializable
sealed interface HomeItem {
    val id: String

    /** Null until [HomeGrid.settle] gives it a place. */
    val spot: Spot?

    @Serializable
    @SerialName("app")
    @Immutable
    data class AppSlot(
        override val id: String,
        val appKey: String,
        override val spot: Spot? = null
    ) : HomeItem

    @Serializable
    @SerialName("folder")
    @Immutable
    data class FolderSlot(
        override val id: String,
        val name: String,
        val appKeys: List<String>,
        override val spot: Spot? = null
    ) : HomeItem
}

@Serializable
enum class BuiltInWidgetType(val displayName: String, val subtitle: String) {
    SMART_STACK("Clima 26", "Pronóstico atmosférico en vivo con cielo dinámico"),
    MEDIA("Música en vivo", "Carátula real y controles de reproducción"),
    CLOCK("Reloj 26", "Esfera minimalista y hora tabular iOS 26"),
    CALENDAR("Calendario", "Fecha actual y vista mensual translúcida"),
    BATTERY("Baterías", "Indicador limpio estilo Apple Batteries"),
    NOTE("Notas", "Nota rápida con cabecera ámbar iOS"),
    ANDROID_WIDGET("Widget Android", "Widget nativo de cualquier app instalada")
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
    val noteText: String = "Toca para escribir una nota rápida…",
    val appWidgetId: Int? = null,
    /** Its top left cell. */
    val spot: Spot? = null,
    /** Cells it takes, once the user has chosen; [size] otherwise. */
    val cols: Int? = null,
    val rows: Int? = null,
    /** The other widgets of a pile. They all share this one's place and size. */
    val stack: List<HomeWidgetItem> = emptyList(),
    val tint: Long? = null,
    /** 0 = solid colour, 1 = only glass. Null = the widget's own look. */
    val clear: Float? = null,
    /** Weather of a chosen city; null = where the phone is. */
    val place: WeatherPlace? = null
) {
    /** Everything in the pile, the first one included. */
    fun members(): List<HomeWidgetItem> = listOf(copy(stack = emptyList())) + stack
}

@Serializable
@Immutable
data class WeatherPlace(val name: String, val latitude: Double, val longitude: Double)

/** The pile without [memberId], or null if nothing is left. The next one inherits the place. */
fun HomeWidgetItem.withoutMember(memberId: String): HomeWidgetItem? {
    val left = members().filter { it.id != memberId }
    return left.firstOrNull()?.inPlaceOf(this, left.drop(1))
}

fun HomeWidgetItem.inPlaceOf(other: HomeWidgetItem, stack: List<HomeWidgetItem>) = copy(
    size = other.size, cols = other.cols, rows = other.rows, spot = other.spot, pageIndex = other.pageIndex, stack = stack
)

@Serializable
enum class IconStyle(val label: String) {
    CLASSIC("Natural"),
    LIQUID_GLASS("Cristal 26"),
    DARK("Oscuro"),
    TINTED("Tintado")
}

@Serializable
@Immutable
data class LauncherSettings(
    val iconStyle: IconStyle = IconStyle.CLASSIC,
    val tintColorArgb: Long = 0xFF64D2FF,
    val showLabels: Boolean = true,
    val largeIcons: Boolean = false,
    val iconScale: Float = 1f,
    val labelScale: Float = 1f,
    /** Rows of the Home grid; null = as many as fit. */
    val rows: Int? = null,
    /** Tinted icons follow the wallpaper instead of [tintColorArgb]. */
    val wallpaperTint: Boolean = false,
    val columns: Int = 4,
    val glassIntensity: Float = 0.58f,
    val showSearchPill: Boolean = true,
    val enableBadges: Boolean = true,
    val enableHaptics: Boolean = true,
    val useIos26IconPack: Boolean = false,
    val iconPackPackage: String? = null,
    val useBuiltInIosWallpaper: Boolean = true,
    val useCustomWallpaper: Boolean = false,
    val customWallpaperVersion: Int = 0,
    val rightSwipeNotifications: Boolean = true,
    /** Off: newly installed apps only appear in the App Library, so Home stays the way the user left it. */
    val newAppsToHome: Boolean = false,
    /** Apps grow out of their icon; off = the previous circular reveal. */
    val popOpenAnimation: Boolean = true,
    val searchContacts: Boolean = false,
    val searchCalendar: Boolean = false,
    val searchMusic: Boolean = false,
    val searchWeb: Boolean = false
)

/** A whole Home kept under a name: what is on it and how it looks. */
@Serializable
@Immutable
data class HomeScene(
    val id: String,
    val name: String,
    val pages: List<List<HomeItem>>,
    val dockAppKeys: List<String>,
    val widgets: List<HomeWidgetItem>,
    val settings: LauncherSettings
)

/** Only how Home looks: switches like haptics or search sources are the same on every screen. */
fun LauncherSettings.withLookOf(o: LauncherSettings) = copy(
    iconStyle = o.iconStyle, tintColorArgb = o.tintColorArgb, wallpaperTint = o.wallpaperTint, showLabels = o.showLabels,
    largeIcons = o.largeIcons, iconScale = o.iconScale, labelScale = o.labelScale, columns = o.columns, rows = o.rows,
    glassIntensity = o.glassIntensity, useIos26IconPack = o.useIos26IconPack, iconPackPackage = o.iconPackPackage,
    useBuiltInIosWallpaper = o.useBuiltInIosWallpaper, useCustomWallpaper = o.useCustomWallpaper
)

/** A category made by the user. */
@Serializable
@Immutable
data class LibraryCategory(val id: String, val name: String)

/** What the user changed in the App Library. Categories are named by id: [AppCategory.name] or a [custom] one. */
@Serializable
@Immutable
data class LibraryPlan(
    val custom: List<LibraryCategory> = emptyList(),
    /** App key to category id, only for the apps that were moved. */
    val placed: Map<String, String> = emptyMap(),
    /** New names of the built-in categories. */
    val names: Map<String, String> = emptyMap(),
    /** App keys that only show behind the phone's lock. */
    val hidden: List<String> = emptyList()
)

@Serializable
@Immutable
data class PersistedLayout(
    val pages: List<List<HomeItem>> = emptyList(),
    val dockAppKeys: List<String> = emptyList(),
    val widgets: List<HomeWidgetItem> = emptyList(),
    val hiddenFromHomeKeys: List<String> = emptyList(),
    val recentLaunchedKeys: List<String> = emptyList(),
    val recentSearches: List<String> = emptyList(),
    /** How often each app is opened, in eight 3-hour slots of the day. Never leaves the phone. */
    val usage: Map<String, List<Int>> = emptyMap(),
    val settings: LauncherSettings = LauncherSettings(),
    val library: LibraryPlan = LibraryPlan(),
    /** By app key. */
    val looks: Map<String, AppLook> = emptyMap(),
    /** The saved screen being used, which keeps up with its changes. */
    val sceneId: String? = null,
    /** 0 = saved before the tidy Home (v1.0.20). See LayoutStore.loadOrCreateDefault. */
    val layoutVersion: Int = 0
)
