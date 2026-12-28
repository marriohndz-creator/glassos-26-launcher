package com.glassos.launcher.system

import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.rememberCoroutineScope
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.abs

/**
 * Zero-recomposition Draw-phase holder for live physical optics:
 * - [tiltX], [tiltY]: how far the phone is tilted, which moves the lamp.
 * - [wallpaperShiftProvider]: read-only lambda invoked inside onDrawBehind so pager parallax
 *   flows into AGSL at 120Hz with ZERO state mutations during draw and ZERO recompositions!
 */
@Stable
class LiveOpticalMotionState {
    val tiltX = mutableFloatStateOf(0f)
    val tiltY = mutableFloatStateOf(0f)

    /** 0..1 across the home pages; the lamp crosses the screen with it. */
    @Volatile
    var pageProvider: () -> Float = { 0f }

    /** Where the one lamp that lights every pane is, in root px. Read only while drawing. */
    fun lampPosition(rootWidth: Float, rootHeight: Float, density: Float): Offset = Offset(
        rootWidth * (-0.15f + 1.5f * pageProvider() + 0.90f * tiltX.floatValue),
        -46f * density + rootHeight * 0.28f * tiltY.floatValue
    )

    @Volatile
    var wallpaperShiftProvider: () -> Float = { 0f }

    @Volatile
    var wallpaperScaleProvider: () -> Float = { 1.20f }
}

val LocalOpticalMotion = compositionLocalOf { LiveOpticalMotionState() }

/**
 * Lifecycle-bound Pixel gravity/tilt tracker:
 * - Registers ONLY while the launcher is resumed (ON_RESUME) and unregisters on ON_PAUSE.
 * - Uses low-pass filtering + deadband so a stationary phone triggers ZERO GPU redraws (0% idle battery).
 */
@Composable
fun rememberLiveOpticalMotion(): LiveOpticalMotionState {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state = remember { LiveOpticalMotionState() }
    val scope = rememberCoroutineScope()

    DisposableEffect(context, lifecycleOwner) {
        val sensorManager = runCatching {
            context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        }.getOrNull()
        val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        var targetX = 0f
        var targetY = 0f
        var lightX = 0f
        var lightY = 0f
        var follow: Job? = null
        var registered = false

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.values.size < 2) return
                val roll = (event.values[0] / 9.81f).coerceIn(-1f, 1f)
                val pitch = ((event.values[1] - 6.2f) / 9.81f).coerceIn(-1f, 1f)
                targetX += (roll - targetX) * 0.25f
                targetY += (pitch - targetY) * 0.25f

                // The light glides only after a deliberate tilt and then stops: hand tremor redraws nothing
                if (follow?.isActive == true) return
                if (abs(targetX - lightX) < 0.05f && abs(targetY - lightY) < 0.05f) return
                follow = scope.launch {
                    while (abs(targetX - lightX) > 0.004f || abs(targetY - lightY) > 0.004f) {
                        withFrameNanos { }
                        lightX += (targetX - lightX) * 0.10f
                        lightY += (targetY - lightY) * 0.10f
                        state.tiltX.floatValue = lightX
                        state.tiltY.floatValue = lightY
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        fun start() {
            if (registered || sensorManager == null || sensor == null) return
            runCatching {
                registered = sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
            }
        }

        fun stop() {
            if (!registered || sensorManager == null) return
            runCatching { sensorManager.unregisterListener(listener) }
            follow?.cancel()
            registered = false
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> start()
                Lifecycle.Event.ON_PAUSE -> stop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            start()
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            stop()
        }
    }

    return state
}
