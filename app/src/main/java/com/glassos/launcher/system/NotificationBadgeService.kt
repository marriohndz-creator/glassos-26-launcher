package com.glassos.launcher.system

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.glassos.launcher.search.SongHistory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Purely event-driven in-memory notification badge counter.
 * Zero polling, zero wake locks, zero battery overhead when idle.
 */
object NotificationBadgeStore {
    private val _counts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val counts: StateFlow<Map<String, Int>> = _counts.asStateFlow()

    internal fun updateFromActive(active: Array<StatusBarNotification>?) {
        if (active == null) {
            _counts.value = emptyMap()
            return
        }
        val map = HashMap<String, Int>()
        for (sbn in active) {
            if (sbn.isOngoing) continue
            val flags = sbn.notification.flags
            if ((flags and Notification.FLAG_GROUP_SUMMARY) != 0) continue
            map[sbn.packageName] = (map[sbn.packageName] ?: 0) + 1
        }
        _counts.value = map
    }

    fun isAccessGranted(context: Context): Boolean {
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ) ?: return false
        val flat = ComponentName(context, NotificationBadgeService::class.java).flattenToString()
        return enabled.contains(flat)
    }
}

class NotificationBadgeService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        runCatching { NotificationBadgeStore.updateFromActive(activeNotifications) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        runCatching { SongHistory.record(this, sbn) }
        runCatching { NotificationBadgeStore.updateFromActive(activeNotifications) }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        runCatching { NotificationBadgeStore.updateFromActive(activeNotifications) }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        NotificationBadgeStore.updateFromActive(null)
    }
}
