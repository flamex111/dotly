package com.flamex111.dotly

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import kotlinx.coroutines.*

data class NowPlaying(
    val title: String, val artist: String, val album: String, val art: Bitmap?,
    val playing: Boolean, val positionMs: Long, val durationMs: Long, val pkg: String,
    val isrc: String?
)

/** Real MediaSession integration. Needs notification-listener access. */
object Music {
    @Volatile var now: NowPlaying? = null
    @Volatile var lyrics: LyricsResult? = null
    @Volatile var lyricsLoading = false
    private var controller: MediaController? = null
    private var lastKey = ""
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun poll(c: Context) {
        try {
            val mgr = c.getSystemService(MediaSessionManager::class.java) ?: return
            val sessions = mgr.getActiveSessions(ComponentName(c, DotlyNotificationListener::class.java))
            val best = sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
                ?: sessions.firstOrNull { it.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE) != null }
            if (best == null) {
                if (now != null) { now = null; lyrics = null; lastKey = ""; IslandBus.clear("music"); IslandBus.clear("lyrics") }
                controller = null; return
            }
            controller = best
            val md = best.metadata; val state = best.playbackState
            val title = md?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: return
            val artist = md.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST) ?: ""
            val album = md.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: ""
            val duration = md.getLong(MediaMetadata.METADATA_KEY_DURATION)
            val art = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
            val playing = state?.state == PlaybackState.STATE_PLAYING
            var pos = state?.position ?: 0
            if (playing && state != null) {
                pos += ((SystemClock.elapsedRealtime() - state.lastPositionUpdateTime) * state.playbackSpeed).toLong()
            }
            val isrc = try { md.getString("android.media.metadata.ISRC") } catch (e: Exception) { null }
            now = NowPlaying(title, artist, album, art, playing, pos.coerceAtLeast(0), duration, best.packageName, isrc)
            val key = "$title|$artist|$duration"
            if (key != lastKey) {
                lastKey = key; lyrics = null
                if (Prefs.feature("lyrics")) {
                    lyricsLoading = true
                    scope.launch {
                        val r = Lyrics.fetch(title, artist, album, duration, isrc)
                        if (lastKey == key) { lyrics = r; lyricsLoading = false; IslandBus.notifyChanged() }
                    }
                }
            }
            publish()
        } catch (e: SecurityException) {
            // Notification access not granted yet — settings screen explains it.
        } catch (e: Exception) { }
    }

    private var lastPublishSig = ""
    fun publish() {
        val n = now ?: return
        val lines = lyrics?.lines.orEmpty()
        val idx = if (lines.isNotEmpty()) Lyrics.currentIndex(lines, n.positionMs) else -1
        val cur = lines.getOrNull(idx); val next = lines.getOrNull(idx + 1)
        val showLyrics = Prefs.feature("lyrics") && cur != null && IslandBus.mode == IslandMode.EXPANDED
        // Poll runs every 400ms; notifying every time rebuilt overlay views
        // and swallowed taps. Only notify on material change; progress is
        // refreshed in place by the service tick.
        val sig = listOf(n.title, n.artist, n.playing, cur?.text, showLyrics, IslandBus.mode).joinToString("|")
        val material = sig != lastPublishSig; lastPublishSig = sig
        val item = ActivityItem(
            kind = if (showLyrics) "lyrics" else "music",
            icon = "music",
            title = n.title, subtitle = n.artist,
            value = "",
            accent = 0xFFFF9F0A, priority = 40, pkg = n.pkg, art = n.art,
            lyric = cur?.text, nextLyric = next?.text,
            progress = if (n.durationMs > 0) (n.positionMs.toFloat() / n.durationMs).coerceIn(0f, 1f) else null,
            actions = listOf(
                "prev" to { prev() }, (if (n.playing) "pause" else "play") to { toggle() }, "next" to { next() }
            )
        )
        if (material) IslandBus.show(item)
        else if (IslandBus.current?.kind == item.kind) IslandBus.current = item
    }
    fun toggle() { val c = controller ?: return; if (now?.playing == true) c.transportControls.pause() else c.transportControls.play() }
    fun next() { controller?.transportControls?.skipToNext() }
    fun prev() { controller?.transportControls?.skipToPrevious() }
    fun seekTo(ms: Long) { controller?.transportControls?.seekTo(ms) }
}
