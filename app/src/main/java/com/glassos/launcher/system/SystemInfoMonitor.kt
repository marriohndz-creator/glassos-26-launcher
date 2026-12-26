package com.glassos.launcher.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.time.LocalDateTime

@Immutable
data class SystemSnapshot(
    val dateTime: LocalDateTime = LocalDateTime.now(),
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false
)

/**
 * Ultra-low-power system state observer.
 * Registers ACTION_TIME_TICK and ACTION_BATTERY_CHANGED ONLY while the launcher is
 * actually visible on screen (ON_START -> ON_STOP). Zero polling, zero background CPU.
 */
@Composable
fun rememberSystemSnapshot(): State<SystemSnapshot> {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state = remember { mutableStateOf(readCurrentSnapshot(context)) }

    DisposableEffect(lifecycleOwner, context) {
        var registered = false
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_BATTERY_CHANGED -> {
                        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                        val pct = if (level >= 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else state.value.batteryPercent
                        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                            status == BatteryManager.BATTERY_STATUS_FULL
                        state.value = state.value.copy(batteryPercent = pct, isCharging = charging)
                    }
                    else -> {
                        state.value = state.value.copy(dateTime = LocalDateTime.now())
                    }
                }
            }
        }

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    state.value = readCurrentSnapshot(context)
                    if (!registered) {
                        context.registerReceiver(receiver, filter)
                        registered = true
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    if (registered) {
                        runCatching { context.unregisterReceiver(receiver) }
                        registered = false
                    }
                }
                else -> Unit
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (registered) {
                runCatching { context.unregisterReceiver(receiver) }
            }
        }
    }

    return state
}

private fun readCurrentSnapshot(context: Context): SystemSnapshot {
    val batteryIntent = runCatching {
        context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }.getOrNull()

    val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, 100) ?: 100
    val scale = (batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100).coerceAtLeast(1)
    val pct = ((level * 100f) / scale).toInt().coerceIn(0, 100)
    val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
        status == BatteryManager.BATTERY_STATUS_FULL

    return SystemSnapshot(
        dateTime = LocalDateTime.now(),
        batteryPercent = pct,
        isCharging = charging
    )
}
