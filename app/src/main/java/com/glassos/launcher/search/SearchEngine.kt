package com.glassos.launcher.search

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Process
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import com.glassos.launcher.data.AppInfo
import com.glassos.launcher.data.AppShortcutItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext
import kotlin.math.ln

/**
 * Everything Spotlight can find, on the phone and without the network. Private data is read when Spotlight
 * opens, only from the sources the user allowed, and dropped when it closes.
 */
class SearchEngine(private val context: Context) {

    private class Person(
        val id: Long, val lookup: String, val name: String, val label: SearchText.Label,
        val photo: String?, val numbers: List<String>
    )

    private class Meeting(val id: Long, val title: String, val label: SearchText.Label, val begin: Long, val end: Long, val allDay: Boolean)
    private class InApp(val item: AppShortcutItem, val label: SearchText.Label, val appName: String)
    private class Song(val song: HeardSong, val label: SearchText.Label)

    private class Loaded(
        val people: List<Person>, val whatsApp: Map<Long, Long>, val meetings: List<Meeting>,
        val shortcuts: List<InApp>, val songs: List<Song>
    )

    @Volatile
    private var loaded: Loaded? = null
    private val labels = ConcurrentHashMap<String, SearchText.Label>()

    fun canRead(permission: String): Boolean =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    /** Hidden apps are not offered anywhere. */
    @Volatile
    var hiddenPackages: Set<String> = emptySet()

    fun isInstalled(packageName: String): Boolean =
        packageName !in hiddenPackages && context.packageManager.getLaunchIntentForPackage(packageName) != null

    // ---- Apps: answered at once, on every letter ----

    fun rankApps(query: String, apps: List<AppInfo>, usage: Map<String, List<Int>>): List<Pair<AppInfo, Int>> {
        val q = SearchText.fold(query)
        if (q.isEmpty()) return emptyList()
        val found = apps.mapNotNull { app ->
            val label = labels.getOrPut(app.label) { SearchText.Label(app.label) }
            var score = SearchText.score(q, label)
            // What people call it, whatever the app calls itself
            if (score < 700 && q.length >= 3) {
                val alias = appAliases.firstOrNull { (pkg, _) -> pkg in app.packageName }?.second
                    ?.maxOfOrNull { SearchText.score(q, it) }?.takeIf { it >= 700 } ?: 0
                score = maxOf(score, alias - 110)
            }
            if (score <= 0) return@mapNotNull null
            val opened = usage[app.key]?.sum() ?: 0
            app to score + (ln(1.0 + opened) * 14).toInt().coerceAtMost(60)
        }.sortedWith(compareByDescending<Pair<AppInfo, Int>> { it.second }.thenBy { it.first.label.length })
        // Loose matches are only worth showing when there is nothing better
        val best = found.firstOrNull()?.second ?: return emptyList()
        return found.filter { it.second >= best - 480 }.take(9)
    }

    /** Apps usually opened around this time of day, then the most recent ones. */
    fun suggest(apps: List<AppInfo>, recentKeys: List<String>, usage: Map<String, List<Int>>, hour: Int): List<AppInfo> {
        val byKey = apps.associateBy { it.key }
        val slot = hour / 3
        val habitual = usage.entries.mapNotNull { (key, slots) ->
            val app = byKey[key] ?: return@mapNotNull null
            val near = (slots.getOrElse((slot + 7) % 8) { 0 } + slots.getOrElse((slot + 1) % 8) { 0 })
            val now = slots.getOrElse(slot) { 0 }
            if (now + near < 2) return@mapNotNull null
            app to now * 3f + near + slots.sum() * 0.2f
        }.sortedByDescending { it.second }.map { it.first }.take(6)
        return (habitual + recentKeys.mapNotNull { byKey[it] } + apps).distinctBy { it.key }.take(8)
    }

    // ---- Everything else ----

    suspend fun load(sources: SearchSources, apps: List<AppInfo>) = withContext(Dispatchers.IO) {
        val names = apps.associate { it.packageName to it.label }
        val next = Loaded(
            people = if (sources.contacts && canRead(Manifest.permission.READ_CONTACTS)) readPeople() else emptyList(),
            whatsApp = if (sources.contacts && canRead(Manifest.permission.READ_CONTACTS)) readWhatsApp() else emptyMap(),
            meetings = if (sources.calendar && canRead(Manifest.permission.READ_CALENDAR)) readMeetings() else emptyList(),
            shortcuts = readShortcuts(names),
            songs = if (sources.music) SongHistory.all(context).map { Song(it, SearchText.Label("${it.title} ${it.artist}")) } else emptyList()
        )
        coroutineContext.ensureActive()
        loaded = next
    }

    fun forget() {
        loaded = null
    }

    suspend fun search(query: String): List<SearchHit> = withContext(Dispatchers.Default) {
        val q = SearchText.fold(query)
        if (q.isEmpty()) return@withContext emptyList()
        val hits = ArrayList<SearchHit>()
        addActions(query, q, hits)
        for (setting in phoneSettings) {
            val best = setting.labels.withIndex().maxOf { (i, l) -> SearchText.score(q, l) - if (i > 0) 60 else 0 }
            if (q.length >= 2 && best >= 400) hits += SearchHit(
                "set:" + setting.title, HitKind.SETTING, setting.title, "Ajustes", best - 90,
                HitIcon.Symbol(HitSymbol.SETTING),
                HitAction.Open((setting.actions.toList() + Settings.ACTION_SETTINGS).map { Intent(it) })
            )
        }
        loaded?.let { data ->
            coroutineContext.ensureActive()
            if (q.length >= 2) {
                data.people.scored(q) { it.label }.take(4).forEach { (p, s) -> hits += personHit(p, s, data.whatsApp[p.id]) }
                data.songs.scored(q) { it.label }.take(4).forEach { (s, score) -> hits += songHit(s.song, score) }
                addMeetings(q, data.meetings, hits)
            }
            if (q.length >= 3) {
                data.shortcuts.scored(q) { it.label }.take(4).forEach { (s, score) ->
                    hits += SearchHit(
                        "sc:${s.item.packageName}:${s.item.id}", HitKind.SHORTCUT, s.item.label, s.appName, score - 80,
                        HitIcon.App(s.item.packageName), HitAction.Shortcut(s.item)
                    )
                }
            }
        }
        hits.sortedByDescending { it.score }
    }

    /** Shortcuts of the best app, offered right under it. */
    fun shortcutsOf(packageName: String): List<AppShortcutItem> =
        loaded?.shortcuts.orEmpty().filter { it.item.packageName == packageName }.map { it.item }.take(3)

    private inline fun <T> List<T>.scored(q: String, label: (T) -> SearchText.Label): List<Pair<T, Int>> =
        mapNotNull { item -> SearchText.score(q, label(item)).takeIf { it >= 400 }?.let { item to it } }
            .sortedByDescending { it.second }

    private fun addActions(raw: String, q: String, hits: MutableList<SearchHit>) {
        QuickAnswers.alarm(q)?.let { a ->
            val time = "%d:%02d".format(Locale.US, a.hour, a.minute)
            hits += SearchHit(
                "act:alarm", HitKind.ACTION, "Poner alarma a las $time", a.label.ifEmpty { "Reloj" }, 1200,
                HitIcon.Symbol(HitSymbol.ALARM),
                HitAction.Open(
                    Intent(AlarmClock.ACTION_SET_ALARM)
                        .putExtra(AlarmClock.EXTRA_HOUR, a.hour)
                        .putExtra(AlarmClock.EXTRA_MINUTES, a.minute)
                        .apply { if (a.label.isNotEmpty()) putExtra(AlarmClock.EXTRA_MESSAGE, a.label) }
                )
            )
        }
        QuickAnswers.timer(q)?.let { seconds ->
            val text = when {
                seconds % 3600 == 0 -> "${seconds / 3600} h"
                seconds % 60 == 0 -> "${seconds / 60} min"
                else -> "$seconds s"
            }
            hits += SearchHit(
                "act:timer", HitKind.ACTION, "Iniciar temporizador de $text", "Reloj", 1200,
                HitIcon.Symbol(HitSymbol.TIMER),
                HitAction.Open(Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, seconds))
            )
        }
        if (context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)) {
            val score = maxOf(SearchText.score(q, torch), SearchText.score(q, torch2))
            if (q.length >= 3 && score >= 700) hits += SearchHit(
                "act:torch", HitKind.ACTION, "Linterna", "Encender o apagar", score,
                HitIcon.Symbol(HitSymbol.TORCH), HitAction.ToggleTorch
            )
        }
        QuickAnswers.phone(raw)?.let { number ->
            hits += SearchHit(
                "act:phone", HitKind.ACTION, "Llamar al $number", "Teléfono", 1200, HitIcon.Symbol(HitSymbol.PHONE),
                HitAction.Open(dial(number)), listOf(HitButton(HitButtonKind.MESSAGE, HitAction.Open(sms(number))))
            )
        }
        eventWords.find(q)?.let {
            val title = raw.trim().split(Regex("\\s+"), 2).getOrNull(1).orEmpty()
            if (title.length >= 2) hits += SearchHit(
                "act:event", HitKind.ACTION, "Crear evento «$title»", "Calendario", 1100, HitIcon.Symbol(HitSymbol.EVENT),
                HitAction.Open(
                    Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
                        .putExtra(CalendarContract.Events.TITLE, title)
                )
            )
        }
        QuickFacts.translation(raw)?.let { text ->
            val language = if (Locale.getDefault().language == "es") "en" else "es"
            hits += SearchHit(
                "act:translate", HitKind.ACTION, "Traducir «$text»", "Google Traductor", 1100, HitIcon.Symbol(HitSymbol.TRANSLATE),
                HitAction.Open(view("https://translate.google.com/?sl=auto&tl=$language&op=translate&text=" + Uri.encode(text)))
            )
        }
        playWords.find(q)?.let {
            val wanted = raw.trim().split(Regex("\\s+"), 2).getOrNull(1).orEmpty()
            if (wanted.length >= 2) hits += playHit(wanted, 1150)
        }
    }

    /** True when the words belong to the user's own people or plans, so they must stay on the phone. */
    fun isPrivate(hits: List<SearchHit>): Boolean = hits.any { it.kind == HitKind.CONTACT || it.kind == HitKind.EVENT }

    private fun playHit(wanted: String, score: Int): SearchHit {
        val spotify = isInstalled(SPOTIFY)
        return SearchHit(
            "act:play", HitKind.MUSIC, "Reproducir «$wanted»", if (spotify) "Spotify" else "Música", score,
            if (spotify) HitIcon.App(SPOTIFY) else HitIcon.Symbol(HitSymbol.MUSIC),
            HitAction.Open(playIntents(wanted, if (spotify) SPOTIFY else null))
        )
    }

    private fun playIntents(wanted: String, packageName: String?): List<Intent> = buildList {
        add(
            Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
                .putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
                .putExtra(android.app.SearchManager.QUERY, wanted)
                .setPackage(packageName)
        )
        if (packageName == SPOTIFY) add(view("spotify:search:" + Uri.encode(wanted)).setPackage(SPOTIFY))
        packageName?.let { p -> context.packageManager.getLaunchIntentForPackage(p)?.let(::add) }
    }

    private fun songHit(song: HeardSong, score: Int) = SearchHit(
        "song:${song.packageName}:${song.title}:${song.artist}", HitKind.MUSIC, song.title, song.artist, score - 70,
        HitIcon.App(song.packageName), HitAction.Open(playIntents("${song.title} ${song.artist}", song.packageName))
    )

    private fun personHit(p: Person, score: Int, whatsApp: Long?): SearchHit {
        val number = p.numbers.firstOrNull()
        val card = HitAction.Open(view(ContactsContract.Contacts.getLookupUri(p.id, p.lookup)))
        return SearchHit(
            "person:${p.id}", HitKind.CONTACT, p.name, number.orEmpty(), score - 30, HitIcon.Person(p.name, p.photo), card,
            buildList {
                if (number != null) {
                    add(HitButton(HitButtonKind.CALL, HitAction.Open(dial(number))))
                    add(HitButton(HitButtonKind.MESSAGE, HitAction.Open(sms(number))))
                }
                if (whatsApp != null) add(
                    HitButton(
                        HitButtonKind.WHATSAPP,
                        HitAction.Open(
                            Intent(Intent.ACTION_VIEW)
                                .setDataAndType(ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI, whatsApp), WHATSAPP_CHAT)
                                .setPackage(WHATSAPP)
                        )
                    )
                )
            }
        )
    }

    private fun addMeetings(q: String, meetings: List<Meeting>, hits: MutableList<SearchHit>) {
        val now = System.currentTimeMillis()
        meetings.scored(q) { it.label }
            // What is coming first, then the most recent past
            .sortedWith(compareBy({ it.first.end < now }, { kotlin.math.abs(it.first.begin - now) }))
            .distinctBy { it.first.id }.take(3)
            .forEach { (m, score) ->
                hits += SearchHit(
                    "event:${m.id}", HitKind.EVENT, m.title, whenText(m), score - 60 - if (m.end < now) 80 else 0,
                    HitIcon.Symbol(HitSymbol.EVENT),
                    HitAction.Open(
                        view(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, m.id))
                            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, m.begin)
                            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, m.end)
                    )
                )
            }
    }

    private fun whenText(m: Meeting): String {
        val spanish = Locale("es", "MX")
        val date = SimpleDateFormat("EEE d MMM", spanish)
        // All-day events are stored in UTC
        if (m.allDay) return date.apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(Date(m.begin)) + " · Todo el día"
        return date.format(Date(m.begin)) + " · " + SimpleDateFormat("H:mm", spanish).format(Date(m.begin))
    }

    // ---- Where else to look for the same words ----

    fun places(query: String): List<SearchPlace> {
        val words = Uri.encode(query.trim())
        val mexico = Locale.getDefault().country == "MX"
        fun app(name: String, pkg: String, uri: String) =
            if (isInstalled(pkg)) SearchPlace(name, pkg, listOf(view(uri).setPackage(pkg), view(uri))) else null
        return listOfNotNull(
            SearchPlace(
                "Google", GOOGLE.takeIf(::isInstalled),
                listOf(view("https://www.google.com/search?q=$words"))
            ),
            app("Spotify", SPOTIFY, "spotify:search:$words"),
            app("YouTube", "com.google.android.youtube", "https://www.youtube.com/results?search_query=$words"),
            app("Maps", "com.google.android.apps.maps", "geo:0,0?q=$words"),
            app("Play Store", "com.android.vending", "market://search?q=$words&c=apps"),
            app("YT Music", "com.google.android.apps.youtube.music", "https://music.youtube.com/search?q=$words"),
            app("Amazon", "com.amazon.mShop.android.shopping", "https://www.amazon.com${if (mexico) ".mx" else ""}/s?k=$words"),
            if (mexico) app("Mercado Libre", "com.mercadolibre", "https://listado.mercadolibre.com.mx/$words") else null,
            app("Netflix", "com.netflix.mediaclient", "https://www.netflix.com/search?q=$words"),
            app("TikTok", "com.zhiliaoapp.musically", "https://www.tiktok.com/search?q=$words"),
            app("X", "com.twitter.android", "https://x.com/search?q=$words")
        )
    }

    // ---- Reading ----

    private fun readPeople(): List<Person> = runCatching {
        val columns = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        class Row(val lookup: String, val name: String, val photo: String?, val numbers: MutableList<String>)
        val rows = LinkedHashMap<Long, Row>()
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI, columns, null, null,
            ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY + " DESC"
        )?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(2)?.trim().orEmpty()
                if (name.isEmpty()) continue
                val row = rows.getOrPut(c.getLong(0)) { Row(c.getString(1).orEmpty(), name, c.getString(3), mutableListOf()) }
                c.getString(4)?.let { row.numbers += it }
            }
        }
        rows.map { (id, r) -> Person(id, r.lookup, r.name, SearchText.Label(r.name), r.photo, r.numbers) }
    }.getOrDefault(emptyList())

    /** Contact id -> the row that opens its WhatsApp chat. */
    private fun readWhatsApp(): Map<Long, Long> = runCatching {
        if (!isInstalled(WHATSAPP)) return emptyMap()
        val out = HashMap<Long, Long>()
        context.contentResolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.Data._ID, ContactsContract.Data.CONTACT_ID),
            ContactsContract.Data.MIMETYPE + "=?", arrayOf(WHATSAPP_CHAT), null
        )?.use { c -> while (c.moveToNext()) out.putIfAbsent(c.getLong(1), c.getLong(0)) }
        out
    }.getOrDefault(emptyMap())

    private fun readMeetings(): List<Meeting> = runCatching {
        val now = Calendar.getInstance().timeInMillis
        val day = 86_400_000L
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .appendPath((now - 90 * day).toString()).appendPath((now + 365 * day).toString()).build()
        val out = ArrayList<Meeting>()
        context.contentResolver.query(
            uri,
            arrayOf(
                CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.EVENT_LOCATION
            ),
            CalendarContract.Instances.VISIBLE + "=1", null, null
        )?.use { c ->
            while (c.moveToNext()) {
                val title = c.getString(1)?.trim().orEmpty()
                if (title.isEmpty()) continue
                out += Meeting(
                    c.getLong(0), title, SearchText.Label(title + " " + c.getString(5).orEmpty()),
                    c.getLong(2), c.getLong(3), c.getInt(4) == 1
                )
            }
        }
        out
    }.getOrDefault(emptyList())

    private fun readShortcuts(names: Map<String, String>): List<InApp> = runCatching {
        val service = context.getSystemService(LauncherApps::class.java) ?: return emptyList()
        if (!service.hasShortcutHostPermission()) return emptyList()
        val query = LauncherApps.ShortcutQuery().setQueryFlags(
            LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST
        )
        service.getShortcuts(query, Process.myUserHandle()).orEmpty().mapNotNull { sc ->
            val text = (sc.shortLabel ?: sc.longLabel)?.toString()?.trim().orEmpty()
            val app = names[sc.`package`] ?: return@mapNotNull null
            if (text.isEmpty() || !sc.isEnabled) return@mapNotNull null
            InApp(AppShortcutItem(sc.id, sc.`package`, text), SearchText.Label("$text ${sc.longLabel ?: ""}"), app)
        }
    }.getOrDefault(emptyList())

    companion object {
        const val SPOTIFY = "com.spotify.music"
        private const val WHATSAPP = "com.whatsapp"
        private const val WHATSAPP_CHAT = "vnd.android.cursor.item/vnd.com.whatsapp.profile"
        private const val GOOGLE = "com.google.android.googlequicksearchbox"

        private val torch = SearchText.Label("Linterna")
        private val torch2 = SearchText.Label("Flash lampara")
        private val eventWords = Regex("^(evento|cita|agendar|reunion)\\s+\\S")
        private val playWords = Regex("^(reproducir|reproduce|pon|play|escuchar)\\s+(?!una?\\s+(alarma|temporizador))(?!alarma|temporizador)\\S")

        private fun view(uri: String) = Intent(Intent.ACTION_VIEW, Uri.parse(uri))
        private fun view(uri: Uri?) = Intent(Intent.ACTION_VIEW, uri)
        private fun dial(number: String) = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null))
        private fun sms(number: String) = Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null))

        private val appAliases: List<Pair<String, List<SearchText.Label>>> = listOf(
            "dialer" to "telefono,llamadas,marcador", "incallui" to "telefono", "messaging" to "mensajes,sms",
            "deskclock" to "reloj,alarma,cronometro", "clockpackage" to "reloj,alarma", "calculator" to "calculadora",
            "com.android.settings" to "ajustes,configuracion", "calendar" to "calendario,agenda", "contacts" to "contactos",
            "android.gm" to "correo,email", "outlook" to "correo,email", "camera" to "camara,foto", "photos" to "fotos,galeria",
            "gallery" to "galeria,fotos", "chrome" to "navegador,internet", "com.android.vending" to "tienda,play store",
            "apps.maps" to "mapas,gps", "waze" to "mapas,trafico", "spotify" to "musica", "youtube.music" to "musica",
            "nbu.files" to "archivos,descargas", "documentsui" to "archivos,descargas", "myfiles" to "archivos",
            "keep" to "notas", "weather" to "clima,tiempo", "recorder" to "grabadora", "translate" to "traductor"
        ).map { (pkg, words) -> pkg to words.split(',').map { SearchText.Label(it) } }
    }
}
