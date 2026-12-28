package com.glassos.launcher.search

import android.content.Context
import android.net.Uri
import android.text.Html
import androidx.compose.runtime.Immutable
import com.glassos.launcher.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.roundToInt

@Immutable
data class WebVideo(val id: String, val title: String, val channel: String, val thumbnail: String)

@Immutable
data class WebArticle(val title: String, val summary: String, val image: String?, val url: String)

@Immutable
data class WebWeather(val place: String, val now: Int, val high: Int, val low: Int, val sky: String)

@Immutable
data class WebResults(
    val query: String = "",
    val money: QuickFacts.Fact? = null,
    val weather: WebWeather? = null,
    val article: WebArticle? = null,
    val videos: List<WebVideo> = emptyList(),
    /** Something the user should know, such as today's YouTube searches being used up. */
    val notice: String? = null
)

/**
 * The part of Spotlight that uses the internet. Off until the user turns it on, asked only after typing
 * stops, and never with words that match a contact or an appointment.
 */
class WebLookup(private val context: Context) {
    private class HttpError(val code: Int, val body: String) : Exception("HTTP $code")

    private val json = Json { ignoreUnknownKeys = true }
    private val remembered = object : LinkedHashMap<String, WebResults>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, WebResults>?) = size > 30
    }
    private val rates = HashMap<String, Pair<Long, Double>>()

    // ---- The user's own YouTube key: kept on this phone, out of backups ----

    private val keyFile get() = File(context.noBackupFilesDir, "youtube.key")
    private val _hasKey = MutableStateFlow(runCatching { keyFile.exists() }.getOrDefault(false))
    val hasYouTubeKey: StateFlow<Boolean> = _hasKey.asStateFlow()

    /** Null when it works; otherwise what went wrong, in words for the user. */
    suspend fun connectYouTube(pasted: String): String? = withContext(Dispatchers.IO) {
        val key = pasted.trim()
        if (!Regex("[A-Za-z0-9_.\\-]{20,120}").matches(key)) return@withContext "Eso no parece una clave. Cópiala y vuelve a intentar"
        try {
            // The cheapest call there is, only to know whether the key works
            get("https://www.googleapis.com/youtube/v3/i18nRegions?part=snippet&fields=items(id)", key)
            keyFile.writeText(key)
            synchronized(remembered) { remembered.clear() }
            _hasKey.value = true
            null
        } catch (e: HttpError) {
            if (e.code == 403) "La clave existe, pero falta activar «YouTube Data API v3»" else "YouTube no aceptó esa clave"
        } catch (e: Exception) {
            "No hay conexión a internet"
        }
    }

    fun disconnectYouTube() {
        runCatching { keyFile.delete() }
        _hasKey.value = false
    }

    // ---- Asking ----

    suspend fun ask(raw: String): WebResults {
        val q = SearchText.fold(raw)
        synchronized(remembered) { remembered[q] }?.let { return it.copy(query = raw) }
        val answer = withContext(Dispatchers.IO) { look(raw.trim(), q) }.copy(query = raw)
        // A failure is worth another try later; an answer is not worth asking twice
        if (answer != WebResults(query = raw)) synchronized(remembered) { remembered[q] = answer }
        return answer
    }

    private suspend fun look(raw: String, q: String): WebResults = coroutineScope {
        QuickFacts.money(q, localCurrency())?.let { return@coroutineScope WebResults(money = quiet { convert(it) }) }
        QuickFacts.weatherPlace(q)?.let { return@coroutineScope WebResults(weather = quiet { weather(it) }) }
        if (q.length < 3) return@coroutineScope WebResults()
        val wanted = raw.replace(Regex("^(videos?|youtube)\\s+(de\\s+)?(?=\\S)", RegexOption.IGNORE_CASE), "")
        val article = async { quiet { article(wanted) } }
        var notice: String? = null
        val videos = async {
            if (!_hasKey.value || q.length < 4) return@async emptyList()
            try {
                videos(wanted)
            } catch (e: HttpError) {
                if (e.code == 403 || e.code == 429) notice = "YouTube: se acabaron las búsquedas de hoy"
                emptyList()
            } catch (e: Exception) {
                emptyList()
            }
        }
        WebResults(article = article.await(), videos = videos.await(), notice = notice)
    }

    private inline fun <T> quiet(block: () -> T?): T? = runCatching(block).getOrNull()

    fun localCurrency(): String =
        runCatching { java.util.Currency.getInstance(Locale.getDefault()).currencyCode }.getOrNull()?.takeIf { it != "USD" } ?: "MXN"

    private fun convert(m: QuickFacts.Money): QuickFacts.Fact? {
        val pair = "${m.from}/${m.to}"
        val now = System.currentTimeMillis()
        val rate = rates[pair]?.takeIf { now - it.first < 6 * 3_600_000L }?.second
            ?: (quiet { find(json.parseToJsonElement(get("https://api.frankfurter.dev/v2/rate/$pair")), "rate").number() }
                ?: quiet {
                    val v1 = json.parseToJsonElement(get("https://api.frankfurter.dev/v1/latest?base=${m.from}&symbols=${m.to}"))
                    find(v1, m.to).number()
                })?.also { rates[pair] = now to it }
            ?: return null
        val digits = java.text.DecimalFormat("#,##0.00", java.text.DecimalFormatSymbols(Locale.US))
        return QuickFacts.Fact("${digits.format(m.amount)} ${m.from} · tipo de cambio de referencia", "${digits.format(m.amount * rate)} ${m.to}")
    }

    private fun weather(asked: String): WebWeather? {
        // The way people write it, which no map knows
        val place = if (asked in listOf("cdmx", "df", "d.f.", "mexico df", "mexico city")) "Ciudad de México" else asked
        val found = json.parseToJsonElement(
            get("https://geocoding-api.open-meteo.com/v1/search?name=${Uri.encode(place)}&count=1&language=es&format=json")
        )
        val spot = (find(found, "results") as? JsonArray)?.firstOrNull() as? JsonObject ?: return null
        val lat = spot["latitude"].number() ?: return null
        val lon = spot["longitude"].number() ?: return null
        val sky = json.parseToJsonElement(
            get(
                "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code" +
                    "&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1"
            )
        ) as JsonObject
        val current = sky["current"] as? JsonObject ?: return null
        val daily = sky["daily"] as? JsonObject ?: return null
        fun first(name: String) = (daily[name] as? JsonArray)?.firstOrNull().number()?.roundToInt()
        return WebWeather(
            place = listOfNotNull(spot["name"].text(), spot["admin1"].text()).distinct().joinToString(", "),
            now = current["temperature_2m"].number()?.roundToInt() ?: return null,
            high = first("temperature_2m_max") ?: return null,
            low = first("temperature_2m_min") ?: return null,
            sky = com.glassos.launcher.system.weatherDescription(current["weather_code"].number()?.toInt() ?: 2)
        )
    }

    private fun article(wanted: String): WebArticle? {
        val answer = json.parseToJsonElement(
            get(
                "https://es.wikipedia.org/w/api.php?action=query&format=json&formatversion=2&generator=search&gsrlimit=1" +
                    "&gsrsearch=${Uri.encode(wanted)}&prop=extracts%7Cpageimages%7Cinfo&exintro=1&explaintext=1&exsentences=2" +
                    "&piprop=thumbnail&pithumbsize=240&inprop=url"
            )
        )
        val page = (find(answer, "pages") as? JsonArray)?.firstOrNull() as? JsonObject ?: return null
        val title = page["title"].text() ?: return null
        val summary = page["extract"].text()?.trim().orEmpty()
        // The best page Wikipedia has is not always about what was typed
        if (summary.length < 20 || SearchText.score(SearchText.fold(wanted), SearchText.Label(title)) < 400) return null
        return WebArticle(title, summary, find(page["thumbnail"], "source").text(), page["fullurl"].text() ?: return null)
    }

    private fun videos(wanted: String): List<WebVideo> {
        val key = keyFile.readText()
        val locale = Locale.getDefault()
        val region = locale.country.takeIf { it.length == 2 }?.let { "&regionCode=$it" }.orEmpty()
        val answer = json.parseToJsonElement(
            get(
                "https://www.googleapis.com/youtube/v3/search?part=snippet&type=video&maxResults=8&relevanceLanguage=${locale.language}" +
                    "$region&q=${Uri.encode(wanted)}&fields=items(id/videoId,snippet(title,channelTitle,thumbnails/medium/url))", key
            )
        )
        return (find(answer, "items") as? JsonArray).orEmpty().mapNotNull { item ->
            val snippet = find(item, "snippet") as? JsonObject ?: return@mapNotNull null
            WebVideo(
                id = find(find(item, "id"), "videoId").text() ?: return@mapNotNull null,
                title = plain(snippet["title"].text().orEmpty()),
                channel = plain(snippet["channelTitle"].text().orEmpty()),
                thumbnail = find(find(snippet["thumbnails"], "medium"), "url").text() ?: return@mapNotNull null
            )
        }
    }

    private fun plain(html: String) = Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY).toString()

    /** The first value under [name], wherever it is nested. */
    private fun find(from: JsonElement?, name: String): JsonElement? = when (from) {
        is JsonObject -> from[name] ?: from.values.firstNotNullOfOrNull { find(it, name) }
        is JsonArray -> from.firstNotNullOfOrNull { find(it, name) }
        else -> null
    }

    private fun JsonElement?.text(): String? = (this as? JsonPrimitive)?.contentOrNull
    private fun JsonElement?.number(): Double? = (this as? JsonPrimitive)?.doubleOrNull

    private fun get(address: String, key: String? = null): String {
        val c = (URL(address).openConnection() as HttpURLConnection).apply {
            connectTimeout = 5_000
            readTimeout = 6_000
            setRequestProperty("User-Agent", "GlassOS26/${BuildConfig.VERSION_NAME} (https://github.com/marriohndz-creator/glassos-26-launcher)")
            // In a header, so the key never ends up in an address or a log
            if (key != null) setRequestProperty("X-Goog-Api-Key", key)
        }
        try {
            if (c.responseCode !in 200..299) throw HttpError(c.responseCode, c.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty())
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }
}
