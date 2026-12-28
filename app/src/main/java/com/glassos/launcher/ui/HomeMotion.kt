package com.glassos.launcher.ui

import androidx.compose.runtime.withFrameNanos
import android.graphics.RectF
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.findRootCoordinates
import com.glassos.launcher.ui.components.CoordinatesHolder
import com.glassos.launcher.ui.theme.IosMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Home's own half of opening and closing an app. The system moves the app window; this only pushes Home
 * away behind it and lets it settle on return. Every value is an [Animatable], so launching while Home is
 * still settling continues from the current position and velocity.
 */
@Stable
class HomeMotion(private val scope: CoroutineScope) {
    /** 0 = Home in front, 1 = pushed back behind an app. */
    val appDepth = Animatable(0f)

    /** 0..1 clock of the short wave in which icons settle outwards from the app that just closed. */
    private val wave = Animatable(1f)
    private var waveOrigin: Offset? = null
    private var waveJob: Job? = null
    private var depthJob: Job? = null

    val homeScale: Float get() = 1f - 0.11f * appDepth.value

    fun push() {
        depthJob?.cancel()
        depthJob = scope.launch { appDepth.animateTo(1f, IosMotion.recede()) }
    }

    fun parkBehindApp() {
        waveJob?.cancel()
        depthJob?.cancel()
        depthJob = scope.launch {
            appDepth.snapTo(1f)
            wave.snapTo(0f)
        }
    }

    fun settle(origin: Offset?) {
        waveOrigin = origin
        waveJob?.cancel()
        depthJob?.cancel()
        depthJob = scope.launch {
            awaitFirstDraw()
            appDepth.animateTo(0f, IosMotion.comeBack())
        }
        waveJob = scope.launch {
            awaitFirstDraw()
            wave.animateTo(1f, tween(820, easing = LinearEasing))
        }
    }

    /** The first frame after a return is slow; starting before it is on screen would skip the movement. */
    private suspend fun awaitFirstDraw() = repeat(2) { withFrameNanos { } }

    /** Scale of one icon in the wave. Reads state only while drawing. */
    fun iconScale(icon: LayoutCoordinates?): Float {
        val t = wave.value
        if (t >= 1f) return 1f
        if (icon == null || !icon.isAttached) return 1f
        val root = icon.findRootCoordinates().size
        val from = waveOrigin ?: Offset(root.width / 2f, root.height / 2f)
        val center = icon.positionInRoot() + Offset(icon.size.width / 2f, icon.size.height / 2f)
        val distance = ((center - from).getDistance() / root.height.coerceAtLeast(1)).coerceIn(0f, 1f)
        val p = ((t - distance * 0.34f) / 0.66f).coerceIn(0f, 1f)
        val left = 1f - p
        return 1f - 0.16f * left * left * left
    }

    /** The Dock arrives last. */
    fun dockDrop(): Float {
        val p = ((wave.value - 0.30f) / 0.70f).coerceIn(0f, 1f)
        val left = 1f - p
        return left * left * left
    }
}

val LocalHomeMotion = staticCompositionLocalOf<HomeMotion?> { null }

/**
 * Every place an app can be seen right now: a page, the Dock, an open folder, the App Library. The same app
 * may be in several, so lookups return the one that is actually on screen.
 */
class IconRegistry {
    private val places = HashMap<String, LinkedHashSet<CoordinatesHolder>>()

    fun add(key: String, holder: CoordinatesHolder) {
        places.getOrPut(key) { LinkedHashSet() }.add(holder)
    }

    fun remove(key: String, holder: CoordinatesHolder) {
        places[key]?.let { set ->
            set.remove(holder)
            if (set.isEmpty()) places.remove(key)
        }
    }

    fun visibleRect(key: String): android.graphics.Rect? =
        places[key]?.toList()?.asReversed()?.firstNotNullOfOrNull { it.fullyVisibleRect() }

    /**
     * Where the icon will rest once Home is back in front. While an app is open Home is scaled around its
     * centre, so that scale is undone here; the size comes from layout, which ignores transforms.
     */
    fun restingRect(key: String, homeScale: Float): RectF? {
        val coords = places[key]?.toList()?.asReversed()
            ?.firstOrNull { it.fullyVisibleRect() != null }?.coordinates ?: return null
        val now = coords.takeIf { it.isAttached }?.let { c ->
            c.localToRoot(Offset(c.size.width / 2f, c.size.height / 2f))
        } ?: return null
        val root = coords.findRootCoordinates().size
        val middle = Offset(root.width / 2f, root.height / 2f)
        val center = middle + (now - middle) / homeScale.coerceAtLeast(0.5f)
        val halfW = coords.size.width / 2f
        val halfH = coords.size.height / 2f
        return RectF(center.x - halfW, center.y - halfH, center.x + halfW, center.y + halfH)
    }
}
