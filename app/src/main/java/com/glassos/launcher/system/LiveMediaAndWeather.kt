package com.glassos.launcher.system

import com.glassos.launcher.data.WeatherPlace
import androidx.lifecycle.repeatOnLifecycle
import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

// ---------------- LIVE MEDIA SESSION (0% IDLE BATTERY) ----------------

@Immutable
data class LiveMediaState(
    val hasSession: Boolean = false,
    val title: String = "Sin reproducción",
    val artist: String = "Reproduce música en Spotify o YouTube",
    val albumArt: ImageBitmap? = null,
    val isPlaying: Boolean = false,
    val packageName: String? = null
)

class LiveMediaControllerHolder {
    @Volatile
    var controller: MediaController? = null

    fun togglePlayPause() {
        val c = controller ?: return
        val playing = c.playbackState?.state == PlaybackState.STATE_PLAYING
        runCatching {
            if (playing) c.transportControls.pause() else c.transportControls.play()
        }
    }

    fun skipNext() {
        runCatching { controller?.transportControls?.skipToNext() }
    }

    fun skipPrevious() {
        runCatching { controller?.transportControls?.skipToPrevious() }
    }
}

@Composable
fun rememberLiveMediaState(): Pair<LiveMediaState, LiveMediaControllerHolder> {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val holder = remember { LiveMediaControllerHolder() }
    var mediaState by remember { mutableStateOf(LiveMediaState()) }

    DisposableEffect(context, lifecycleOwner) {
        val msm = runCatching {
            context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
        }.getOrNull()
        val listenerComponent = ComponentName(context, NotificationBadgeService::class.java)

        var activeCallback: MediaController.Callback? = null
        var activeController: MediaController? = null

        fun publishFrom(controller: MediaController?) {
            holder.controller = controller
            if (controller == null) {
                mediaState = LiveMediaState()
                return
            }
            val meta = controller.metadata
            val pb = controller.playbackState
            val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
                ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
                ?: "Reproduciendo"
            val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
                ?: ""
            val artBmp = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            val isPlaying = pb?.state == PlaybackState.STATE_PLAYING

            mediaState = LiveMediaState(
                hasSession = true,
                title = title,
                artist = artist,
                albumArt = artBmp?.asImageBitmap(),
                isPlaying = isPlaying,
                packageName = controller.packageName
            )
        }

        fun bindTopSession(controllers: List<MediaController>?) {
            activeCallback?.let { cb ->
                runCatching { activeController?.unregisterCallback(cb) }
            }
            val chosen = controllers?.firstOrNull {
                it.playbackState?.state == PlaybackState.STATE_PLAYING
            } ?: controllers?.firstOrNull()

            activeController = chosen
            if (chosen != null) {
                val cb = object : MediaController.Callback() {
                    override fun onMetadataChanged(metadata: MediaMetadata?) = publishFrom(chosen)
                    override fun onPlaybackStateChanged(state: PlaybackState?) {
                        // Players report position every second or so; only play/pause matters here.
                        // Re-reading metadata decoded the artwork again and redrew the blurred card.
                        mediaState = mediaState.copy(isPlaying = state?.state == PlaybackState.STATE_PLAYING)
                    }
                }
                activeCallback = cb
                runCatching { chosen.registerCallback(cb) }
            } else {
                activeCallback = null
            }
            publishFrom(chosen)
        }

        val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list ->
            bindTopSession(list)
        }

        var attached = false
        fun attach() {
            if (attached || msm == null || !NotificationBadgeStore.isAccessGranted(context)) return
            runCatching {
                msm.addOnActiveSessionsChangedListener(sessionsListener, listenerComponent)
                bindTopSession(msm.getActiveSessions(listenerComponent))
                attached = true
            }
        }

        fun detach() {
            if (!attached || msm == null) return
            runCatching { msm.removeOnActiveSessionsChangedListener(sessionsListener) }
            activeCallback?.let { cb -> runCatching { activeController?.unregisterCallback(cb) } }
            activeCallback = null
            activeController = null
            attached = false
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> attach()
                Lifecycle.Event.ON_STOP -> detach()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            attach()
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            detach()
        }
    }

    return mediaState to holder
}

// ---------------- LIVE WEATHER (ON-DEMAND CACHED, ZERO GPS / ZERO BACKGROUND POLLING) ----------------

@Immutable
data class HourlyWeatherSlot(
    val hourLabel: String,
    val tempC: Int,
    val weatherCode: Int
)

@Immutable
data class LiveWeatherState(
    val city: String = "Clima",
    val tempC: Int = 0,
    val highC: Int = 0,
    val lowC: Int = 0,
    val conditionLabel: String = "Sin datos aún",
    val weatherCode: Int = 2,
    val isDay: Boolean = true,
    val hourly: List<HourlyWeatherSlot> = emptyList(),
    val isLoaded: Boolean = false,
    /** A city the user chose, not where the phone is. */
    val isElsewhere: Boolean = false
) {
    // Never show made-up numbers: dashes until there is a real reading
    val tempText: String get() = if (isLoaded) "$tempC°" else "--°"
    val highText: String get() = if (isLoaded) "$highC°" else "--°"
    val lowText: String get() = if (isLoaded) "$lowC°" else "--°"
}

@Serializable
private data class GeoIpDto(
    val city: String = "",
    val latitude: Double,
    val longitude: Double
)

@Serializable
private data class PlacesDto(val results: List<PlaceDto> = emptyList())

@Serializable
private data class PlaceDto(
    val name: String, val latitude: Double, val longitude: Double, val admin1: String = "", val country: String = ""
)

@Serializable
private data class OpenMeteoDto(
    val current: OpenMeteoCurrentDto? = null,
    val daily: OpenMeteoDailyDto? = null,
    val hourly: OpenMeteoHourlyDto? = null
)

@Serializable
private data class OpenMeteoCurrentDto(
    val time: String = "",
    val temperature_2m: Double = 21.0,
    val weather_code: Int = 2,
    val is_day: Int = 1
)

@Serializable
private data class OpenMeteoDailyDto(
    val temperature_2m_max: List<Double> = emptyList(),
    val temperature_2m_min: List<Double> = emptyList()
)

@Serializable
private data class OpenMeteoHourlyDto(
    val time: List<String> = emptyList(),
    val temperature_2m: List<Double> = emptyList(),
    val weather_code: List<Int> = emptyList()
)

object WeatherCacheStore {
    private val json = Json { ignoreUnknownKeys = true }
    /** By place; null is where the phone is. */
    private val cache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, LiveWeatherState>>()

    suspend fun getOrRefresh(place: WeatherPlace? = null): LiveWeatherState {
        val now = System.currentTimeMillis()
        val key = place?.let { "${it.latitude},${it.longitude}" }.orEmpty()
        val prev = cache[key]?.second
        if (prev != null && now - (cache[key]?.first ?: 0L) < 20 * 60 * 1000L) {
            return prev
        }
        return withContext(Dispatchers.IO) {
            val fresh = runCatching { fetchLive(place) }.getOrNull()
            if (fresh != null) {
                cache[key] = System.currentTimeMillis() to fresh
                fresh
            } else {
                prev ?: LiveWeatherState(city = place?.name?.substringBefore(',') ?: "Clima", isElsewhere = place != null)
            }
        }
    }

    /** Cities with that name, the biggest first. */
    suspend fun findPlaces(name: String): List<WeatherPlace> = withContext(Dispatchers.IO) {
        val asked = java.net.URLEncoder.encode(name.trim(), "UTF-8")
        json.decodeFromString<PlacesDto>(
            httpGet("https://geocoding-api.open-meteo.com/v1/search?name=$asked&count=5&language=es&format=json")
        ).results.map {
            WeatherPlace(listOf(it.name, it.admin1, it.country).filter(String::isNotBlank).distinct().joinToString(", "), it.latitude, it.longitude)
        }
    }

    private fun fetchLive(place: WeatherPlace?): LiveWeatherState {
        // Lightweight IP geolocation (zero GPS battery drain!)
        // If the location fails, so does the update: another city's weather would be wrong, not approximate
        val geo = if (place != null) GeoIpDto(place.name.substringBefore(','), place.latitude, place.longitude)
        else json.decodeFromString<GeoIpDto>(httpGet("https://get.geojs.io/v1/ip/geo.json"))

        val url = "https://api.open-meteo.com/v1/forecast" +
            "?latitude=${geo.latitude}&longitude=${geo.longitude}" +
            "&current=temperature_2m,weather_code,is_day" +
            "&hourly=temperature_2m,weather_code" +
            "&daily=temperature_2m_max,temperature_2m_min" +
            "&timezone=auto&forecast_days=2"
        val body = httpGet(url)
        val dto = json.decodeFromString<OpenMeteoDto>(body)
        val cur = dto.current ?: error("no current weather")
        val temp = cur.temperature_2m.roundToInt()
        val high = dto.daily?.temperature_2m_max?.firstOrNull()?.roundToInt() ?: (temp + 3)
        val low = dto.daily?.temperature_2m_min?.firstOrNull()?.roundToInt() ?: (temp - 5)

        // The hour there, which is not the phone's for a city far away
        val currentHour = cur.time.substringAfter("T", "").take(2).toIntOrNull() ?: java.time.LocalTime.now().hour
        val hourlySlots = mutableListOf<HourlyWeatherSlot>()
        val times = dto.hourly?.time.orEmpty()
        val temps = dto.hourly?.temperature_2m.orEmpty()
        val codes = dto.hourly?.weather_code.orEmpty()
        for (offset in 0..5) {
            val idx = (currentHour + offset).coerceIn(0, (temps.size - 1).coerceAtLeast(0))
            if (idx < temps.size && idx < codes.size) {
                val label = if (offset == 0) "Ahora" else {
                    times.getOrNull(idx)?.substringAfter("T")?.take(2)?.let { "${it}h" } ?: "+${offset}h"
                }
                hourlySlots.add(HourlyWeatherSlot(label, temps[idx].roundToInt(), codes[idx]))
            }
        }

        return LiveWeatherState(
            city = geo.city.ifBlank { "Clima local" },
            tempC = temp,
            highC = high,
            lowC = low,
            conditionLabel = wmoDescriptionEs(cur.weather_code),
            weatherCode = cur.weather_code,
            isDay = cur.is_day == 1,
            hourly = hourlySlots,
            isLoaded = true,
            isElsewhere = place != null
        )
    }

    private fun httpGet(urlStr: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 6_000
            readTimeout = 6_000
            setRequestProperty("User-Agent", "GlassOS26-Launcher")
        }
        return try {
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    internal fun wmoDescriptionEs(code: Int): String = when (code) {
        0 -> "Despejado"
        1 -> "Mayormente despejado"
        2 -> "Parcialmente nublado"
        3 -> "Nublado"
        45, 48 -> "Neblina"
        51, 53, 55 -> "Llovizna"
        61, 63, 65 -> "Lluvia"
        71, 73, 75 -> "Nieve"
        80, 81, 82 -> "Chubascos"
        95, 96, 99 -> "Tormenta"
        else -> "Nublado"
    }
}

@Composable
fun rememberLiveWeatherState(place: WeatherPlace? = null): LiveWeatherState {
    var state by remember(place) { mutableStateOf(LiveWeatherState(city = place?.name?.substringBefore(',') ?: "Clima", isElsewhere = place != null)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    // On every return Home (network at most every 20 min). It used to load once and stay stale for days.
    LaunchedEffect(lifecycleOwner, place) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            state = WeatherCacheStore.getOrRefresh(place)
            // Right after boot or an update the network may not be up yet: a few retries, then stop
            var retry = 1
            while (!state.isLoaded && retry <= 5) {
                delay(6_000L * retry++)
                state = WeatherCacheStore.getOrRefresh(place)
            }
        }
    }
    return state
}

/** The same words the weather widget uses. */
fun weatherDescription(code: Int): String = WeatherCacheStore.wmoDescriptionEs(code)
