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
import androidx.compose.runtime.*
import android.media.session.MediaSession

data class NowPlaying(
    val title: String, val artist: String, val album: String, val art: Bitmap?,
    val playing: Boolean, val positionMs: Long, val durationMs: Long, val pkg: String,
    val isrc: String?
)

object Music {
    var now by mutableStateOf<NowPlaying?>(null)
        private set
    var lyrics by mutableStateOf<LyricsResult?>(null)
        private set
    var lyricsLoading by mutableStateOf(false)
        private set
    var queue by mutableStateOf<List<MediaSession.QueueItem>>(emptyList())
        private set
    var activeId by mutableLongStateOf(-1L)
    var launch by mutableStateOf<android.app.PendingIntent?>(null)
        private set
    var canQueue by mutableStateOf(false)
    var canSeek by mutableStateOf(false)
    var canPrev by mutableStateOf(false)
    var canNext by mutableStateOf(false)
    var canToggle by mutableStateOf(false)
    var canRate by mutableStateOf(false)
    var loved by mutableStateOf(false)
    private var controller: MediaController? = null
    private var track = ""
    private var loading: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var sampledAt = 0L
    private var speed = 1f

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) { update() }
        override fun onPlaybackStateChanged(state: PlaybackState?) { update() }
        override fun onQueueChanged(value: MutableList<MediaSession.QueueItem>?) { readQueue() }
        override fun onSessionDestroyed() { stop() }
    }
    fun stop() {
        controller?.let { runCatching { it.unregisterCallback(callback) } }
        controller = null
        launch = null
        loading?.cancel()
        lyricsLoading = false
        now = null
        lyrics = null
        track = ""
        queue = emptyList()
        IslandBus.clear("music")
    }
    fun poll(c: Context) {
        if (!Prefs.enabled || !Prefs.feature("music") || !notificationAccessGranted(c)) {
            if (controller != null) stop()
            return
        }
        try {
            val sessions = c.getSystemService(MediaSessionManager::class.java)
                .getActiveSessions(ComponentName(c, DotlyNotificationListener::class.java))
                .filter { it.metadata?.description?.title?.isNotBlank() == true && Prefs.bool("app_" + it.packageName) }
            val best = sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
                ?: sessions.firstOrNull { it.sessionToken == controller?.sessionToken }
                ?: sessions.firstOrNull()
            if (best == null) { if (controller != null) stop(); return }
            if (best.sessionToken != controller?.sessionToken) {
                stop()
                controller = best
                best.registerCallback(callback, android.os.Handler(android.os.Looper.getMainLooper()))
                readQueue()
            }
            update()
        } catch (_: SecurityException) { stop() }
        catch (_: RuntimeException) { IslandBus.error = "Media session unavailable. Reconnect notification access." }
    }
    private fun readQueue() {
        queue = runCatching { controller?.queue.orEmpty().toList() }.getOrDefault(emptyList())
    }
    private fun update() {
        val ctl = controller ?: return
        val md = ctl.metadata ?: return
        val title = md.getString(MediaMetadata.METADATA_KEY_TITLE) ?: md.description.title?.toString() ?: return
        val artist = md.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST) ?: md.description.subtitle?.toString().orEmpty()
        val album = md.getString(MediaMetadata.METADATA_KEY_ALBUM).orEmpty()
        val duration = md.getLong(MediaMetadata.METADATA_KEY_DURATION)
        val art = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: md.description.iconBitmap
        launch = ctl.sessionActivity
        val state = ctl.playbackState
        val actions = state?.actions ?: 0L
        canPrev = actions and PlaybackState.ACTION_SKIP_TO_PREVIOUS != 0L
        canNext = actions and PlaybackState.ACTION_SKIP_TO_NEXT != 0L
        val toggle = if (state?.state == PlaybackState.STATE_PLAYING) PlaybackState.ACTION_PAUSE else PlaybackState.ACTION_PLAY
        canToggle = actions and (PlaybackState.ACTION_PLAY_PAUSE or toggle) != 0L
        activeId = state?.activeQueueItemId ?: -1
        canQueue = actions and PlaybackState.ACTION_SKIP_TO_QUEUE_ITEM != 0L
        canSeek = actions and PlaybackState.ACTION_SEEK_TO != 0L
        canRate = actions and PlaybackState.ACTION_SET_RATING != 0L && ctl.ratingType == android.media.Rating.RATING_HEART
        loved = md.getRating(MediaMetadata.METADATA_KEY_USER_RATING)?.hasHeart() == true
        speed = state?.playbackSpeed ?: 1f
        val playing = state?.state == PlaybackState.STATE_PLAYING
        sampledAt = state?.lastPositionUpdateTime?.takeIf { it > 0 } ?: SystemClock.elapsedRealtime()
        val n = NowPlaying(title,artist,album,art,playing,(state?.position ?: 0).coerceAtLeast(0),duration,
            ctl.packageName,md.getString("android.media.metadata.ISRC"))
        val key = "${n.pkg}|$title|$artist|$duration|${n.isrc}"
        now = n
        if (key != track) {
            track = key
            lyrics = null
            retry()
        }
        IslandBus.show(ActivityItem("music","music",title,artist,priority=if (playing) 75 else 38,
            pkg=n.pkg,art=art,source=ctl.packageName.substringAfterLast('.')),ttl=0)
    }
    fun position(): Long {
        val n = now ?: return 0L
        val elapsed = if (n.playing) ((SystemClock.elapsedRealtime()-sampledAt)*speed).toLong() else 0L
        return (n.positionMs + elapsed).coerceIn(0,n.durationMs.takeIf { it>0 } ?: Long.MAX_VALUE)
    }
    fun onlineLyricsChanged(enabled: Boolean) {
        if (lyrics?.provider == "Local file") return
        if (enabled) retry() else {
            loading?.cancel()
            lyricsLoading = false
            lyrics = null
        }
    }
    fun retry() {
        loading?.cancel()
        lyricsLoading = false
        val n = now ?: return
        if (!Prefs.feature("lyrics")) return
        lyricsLoading = true
        loading = scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { Lyrics.fetch(n.title,n.artist,n.album,n.durationMs,n.isrc) }.getOrNull()
            }
            lyrics = result
            lyricsLoading = false
        }
    }
    fun importLyrics(data: String) {
        val lines = runCatching { if (data.trimStart().startsWith("<")) Lyrics.parseTtml(data) else Lyrics.parseLrc(data) }
            .getOrDefault(emptyList())
        if (lines.isEmpty()) { IslandBus.error = "No timed lines found in this file."; return }
        loading?.cancel()
        lyricsLoading = false
        lyrics = LyricsResult(lines,"Local file",true)
    }
    private fun control(f: (MediaController.TransportControls) -> Unit) {
        runCatching { controller?.transportControls?.let(f) }.onFailure { IslandBus.error = "Player declined this action." }
    }
    fun toggle() = control { if (now?.playing==true) it.pause() else it.play() }
    fun next() = control { it.skipToNext() }
    fun prev() = control { it.skipToPrevious() }
    fun seekTo(ms: Long) { if (canSeek) control { it.seekTo(ms) } }
    fun jump(id: Long) { if (canQueue) control { it.skipToQueueItem(id) } }
    fun heart() { if (canRate) control { it.setRating(android.media.Rating.newHeartRating(!loved)) } }
}
