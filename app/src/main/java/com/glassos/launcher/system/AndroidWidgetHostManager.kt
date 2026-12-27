package com.glassos.launcher.system

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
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

    fun buildPickIntent(appWidgetId: Int): Intent {
        return Intent(AppWidgetManager.ACTION_APPWIDGET_PICK).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            putParcelableArrayListExtra(AppWidgetManager.EXTRA_CUSTOM_INFO, ArrayList<AppWidgetProviderInfo>())
            putParcelableArrayListExtra(AppWidgetManager.EXTRA_CUSTOM_EXTRAS, ArrayList<android.os.Bundle>())
        }
    }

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
