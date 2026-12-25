package com.dotly.app

import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.PlaybackState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dotly.lyrics.*

@Composable
fun Island(c: MediaController, m: MediaMetadata?, s: PlaybackState?, expanded: Boolean, setExpanded: (Boolean) -> Unit) {
    val title = m?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
    val artist = m?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
    val art = m?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: m?.getBitmap(MediaMetadata.METADATA_KEY_ART)
    val color = remember(art) {
        art?.let { Color(Bitmap.createScaledBitmap(it.copy(Bitmap.Config.ARGB_8888, false), 1, 1, true).getPixel(0, 0)) }
            ?: Color(0xFF17657A)
    }
    val playing = s?.state == PlaybackState.STATE_PLAYING
    var lyrics by remember { mutableStateOf<List<Line>?>(null) }
    var showLyrics by remember { mutableStateOf(false) }
    LaunchedEffect(title, artist) {
        lyrics = null
        if (title.isNotEmpty()) lyrics = findIsrc(title, artist)?.let { fetchLyrics(it) }
    }
    val pos by rememberPosition(s)

    Column(
        Modifier
            .animateContentSize(spring(dampingRatio = 0.75f, stiffness = 380f))
            .width(if (expanded) 370.dp else 190.dp)
            .clip(RoundedCornerShape(if (expanded) 40.dp else 22.dp))
            .background(Color.Black)
            .clickable { setExpanded(!expanded) }
            .padding(if (expanded) 18.dp else 6.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val size = if (expanded) 56.dp else 26.dp
            if (art != null) Image(art.asImageBitmap(), null, Modifier.size(size).clip(RoundedCornerShape(size / 4)))
            else Text("🎵")
            if (expanded) Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(title, color = Color.White, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(artist, color = Color.Gray, fontSize = 13.sp, maxLines = 1)
            } else Spacer(Modifier.weight(1f))
            Equalizer(playing, color)
        }
        if (expanded) {
            val length = m?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
            if (showLyrics) lyrics?.let {
                Spacer(Modifier.height(10.dp))
                LyricsIsland(it, pos, color, { t -> c.transportControls.seekTo(t) })
            } ?: Text("Lyrics nahi mile (ya load ho rahe hain) 🥲", color = Color.Gray)
            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color.DarkGray)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(if (length > 0) (pos.toFloat() / length).coerceIn(0f, 1f) else 0f).background(Color.White))
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
                Key("💬") { showLyrics = !showLyrics }
                Key("⏮️") { c.transportControls.skipToPrevious() }
                Key(if (playing) "⏸️" else "▶️") { if (playing) c.transportControls.pause() else c.transportControls.play() }
                Key("⏭️") { c.transportControls.skipToNext() }
            }
        }
    }
}

@Composable
private fun Key(icon: String, onClick: () -> Unit) =
    Text(icon, Modifier.clickable(onClick = onClick).padding(10.dp), fontSize = 28.sp)

@Composable
private fun Equalizer(playing: Boolean, color: Color) {
    val t = rememberInfiniteTransition(label = "eq")
    Row(Modifier.height(20.dp), Arrangement.spacedBy(2.dp), Alignment.CenterVertically) {
        listOf(420, 300, 520, 360).forEach { ms ->
            val h = if (playing) t.animateFloat(5f, 18f, infiniteRepeatable(tween(ms), RepeatMode.Reverse), label = "bar").value else 5f
            Box(Modifier.width(3.dp).height(h.dp).background(lerp(color, Color.White, 0.45f), RoundedCornerShape(2.dp)))
        }
    }
}
