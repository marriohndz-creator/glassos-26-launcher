package com.glassos.launcher.system

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.runtime.compositionLocalOf

/**
 * Native Android AppWidgetHost manager for hosting real Pixel / Play Store widgets
 * (Google Weather, Spotify, At a Glance, WhatsApp, Keep, etc.) inside iOS 26 rounded cards.
 * Lifecycle-bound to MainActivity ON_START / ON_STOP -> 0% idle battery drain!
 */
class AndroidWidgetHostManager(context: Context) {

    companion object {
        private const val APPWIDGET_HOST_ID = 2601
    }

    private val appContext = context.applicationContext
    val widgetManager: AppWidgetManager = AppWidgetManager.getInstance(appContext)
    val widgetHost: AppWidgetHost = AppWidgetHost(appContext, APPWIDGET_HOST_ID)

    fun startListening() {
        runCatching { widgetHost.startListening() }
    }

    fun stopListening() {
        runCatching { widgetHost.stopListening() }
    }

    fun allocateAppWidgetId(): Int = widgetHost.allocateAppWidgetId()

    fun deleteAppWidgetId(appWidgetId: Int) {
        runCatching { widgetHost.deleteAppWidgetId(appWidgetId) }
    }

    fun getWidgetInfo(appWidgetId: Int): AppWidgetProviderInfo? {
        return runCatching { widgetManager.getAppWidgetInfo(appWidgetId) }.getOrNull()
    }

    class Provider(val info: AppWidgetProviderInfo, val label: String, val cols: Int, val rows: Int)
    class AppWidgets(val packageName: String, val label: String, val widgets: List<Provider>)

    /** Cells a widget asks for, about 86 x 88 dp each. */
    fun cellsOf(info: AppWidgetProviderInfo): Pair<Int, Int> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && info.targetCellWidth > 0 && info.targetCellHeight > 0) {
            return info.targetCellWidth.coerceIn(1, 4) to info.targetCellHeight.coerceIn(1, 5)
        }
        val density = appContext.resources.displayMetrics.density.coerceAtLeast(1f)
        fun cells(px: Int, cell: Float) = kotlin.math.ceil((px / density + 12f) / cell - 0.15f).toInt()
        return cells(info.minWidth, 86f).coerceIn(1, 4) to cells(info.minHeight, 88f).coerceIn(1, 5)
    }

    /** Everything installed that can go on Home. Slow: loads names from every app. */
    fun widgetsByApp(): List<AppWidgets> {
        val packages = appContext.packageManager
        return runCatching { widgetManager.installedProviders }.getOrDefault(emptyList())
            .filter { it.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0 }
            .groupBy { it.provider.packageName }
            .map { (name, infos) ->
                val label = runCatching { packages.getApplicationLabel(packages.getApplicationInfo(name, 0)).toString() }.getOrDefault(name)
                AppWidgets(name, label, infos.map {
                    val (cols, rows) = cellsOf(it)
                    Provider(it, runCatching { it.loadLabel(packages) }.getOrNull() ?: label, cols, rows)
                })
            }
            .sortedBy { it.label.lowercase() }
    }

    /** Android asks the user once whether this launcher may add widgets. */
    fun buildBindIntent(appWidgetId: Int, info: AppWidgetProviderInfo): Intent =
        Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)

    fun bind(appWidgetId: Int, info: AppWidgetProviderInfo): Boolean =
        runCatching { widgetManager.bindAppWidgetIdIfAllowed(appWidgetId, info.profile, info.provider, null) }.getOrDefault(false)

    fun createHostView(context: Context, appWidgetId: Int): AppWidgetHostView? {
        val info = getWidgetInfo(appWidgetId) ?: return null
        return runCatching {
            widgetHost.createView(context, appWidgetId, info).apply {
                setAppWidget(appWidgetId, info)
            }
        }.getOrNull()
    }
}

val LocalAppWidgetHostManager = compositionLocalOf<AndroidWidgetHostManager?> { null }
