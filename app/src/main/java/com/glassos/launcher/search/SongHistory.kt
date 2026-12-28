package com.glassos.launcher.search

import android.app.Notification
import android.content.Context
import android.service.notification.StatusBarNotification
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.concurrent.thread

@Serializable
data class HeardSong(val title: String, val artist: String, val packageName: String, val at: Long)

/**
 * Songs that have played on this phone, so they can be found again without signing in anywhere.
 * Event-driven: written when a player posts its notification. Off until the user turns it on, kept out of
 * backups, and erased when turned off.
 */
object SongHistory {
    private const val LIMIT = 500
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(HeardSong.serializer())
    private var songs: List<HeardSong>? = null

    private fun file(context: Context) = File(context.noBackupFilesDir, "songs.json")
    private fun flag(context: Context) = File(context.noBackupFilesDir, "songs.on")

    @Synchronized
    fun setEnabled(context: Context, enabled: Boolean) {
        runCatching {
            if (enabled) {
                flag(context).createNewFile()
            } else {
                flag(context).delete()
                file(context).delete()
                songs = null
            }
        }
    }

    @Synchronized
    fun all(context: Context): List<HeardSong> = songs ?: runCatching {
        json.decodeFromString(serializer, file(context).readText())
    }.getOrDefault(emptyList()).also { songs = it }

    fun record(context: Context, sbn: StatusBarNotification?) {
        val extras = sbn?.notification?.extras ?: return
        if (!extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val artist = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        if (title.isEmpty() || artist.isEmpty()) return
        val song = HeardSong(title, artist, sbn.packageName, System.currentTimeMillis())
        thread { add(context, song) }
    }

    @Synchronized
    private fun add(context: Context, song: HeardSong) {
        if (!flag(context).exists()) return
        val known = all(context)
        val same = { s: HeardSong -> s.title == song.title && s.artist == song.artist && s.packageName == song.packageName }
        // Players repost the same notification on every pause and seek
        if (known.firstOrNull()?.let(same) == true) return
        val next = (listOf(song) + known.filterNot(same)).take(LIMIT)
        songs = next
        runCatching { file(context).writeText(json.encodeToString(serializer, next)) }
    }
}
