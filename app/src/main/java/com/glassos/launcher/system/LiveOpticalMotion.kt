package com.glassos.launcher.system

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
import kotlin.math.hypot

/**
 * Zero-recomposition Draw-phase holder for live physical optics:
 * - [lightDirX], [lightDirY]: normalized specular light vector rotated gently by Pixel tilt.
 * - [tiltX], [tiltY]: smoothed normalized roll/pitch (-1..1) driving prismatic dispersion shift.
 * - [wallpaperShiftPx], [wallpaperScale]: live horizontal parallax & scale of the wallpaper so
 *   AGSL Snell refraction aligns sub-pixel and flows dynamically at 120Hz while swiping pages.
 */
@Stable
class LiveOpticalMotionState {
    val lightDirX = mutableFloatStateOf(-0.7071f)
    val lightDirY = mutableFloatStateOf(-0.7071f)
    val tiltX = mutableFloatStateOf(0f)
    val tiltY = mutableFloatStateOf(0f)
    val wallpaperShiftPx = mutableFloatStateOf(0f)
    val wallpaperScale = mutableFloatStateOf(1.12f)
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

    DisposableEffect(context, lifecycleOwner) {
        val sensorManager = runCatching {
            context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        }.getOrNull()
        val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        var smoothX = 0f
        var smoothY = 0f
        var registered = false

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                // Portrait phone coordinates: values[0] = right/left tilt, values[1] = upright pitch (~7..9.8)
                val rawRoll = (event.values[0] / 9.81f).coerceIn(-1f, 1f)
                // Neutral handheld pitch is ~45 deg (gy ~ 6.5 m/s^2)
                val rawPitch = ((event.values[1] - 6.2f) / 9.81f).coerceIn(-1f, 1f)

                smoothX += (rawRoll - smoothX) * 0.14f
                smoothY += (rawPitch - smoothY) * 0.14f

                // Deadband prevents micro-jitter redraws when resting on a desk
                if (abs(smoothX - state.tiltX.floatValue) < 0.005f &&
                    abs(smoothY - state.tiltY.floatValue) < 0.005f
                ) {
                    return
                }

                state.tiltX.floatValue = smoothX
                state.tiltY.floatValue = smoothY

                // Base upper-left 45-degree Apple key light rotated smoothly by handheld tilt
                val lx = -0.7071f + smoothX * 0.68f
                val ly = -0.7071f + smoothY * 0.55f
                val len = hypot(lx, ly).coerceAtLeast(0.001f)
                state.lightDirX.floatValue = lx / len
                state.lightDirY.floatValue = ly / len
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
