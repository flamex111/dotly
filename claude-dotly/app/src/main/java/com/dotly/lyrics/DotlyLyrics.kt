package com.dotly.lyrics // apne package se badlo

import android.media.session.PlaybackState
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.net.HttpURLConnection
import java.net.URL
import javax.xml.parsers.DocumentBuilderFactory

data class Word(val text: String, val start: Long, val end: Long)
data class Line(val start: Long, val end: Long, val text: String, val words: List<Word>)

// ---------- LRC.RED ----------
suspend fun fetchLyrics(isrc: String): List<Line>? = withContext(Dispatchers.IO) {
    runCatching {
        val c = URL("https://lrc.red/s/$isrc.ttml").openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 8000
        c.setRequestProperty("User-Agent", "Dotly/0.1")
        try {
            if (c.responseCode != 200) null
            else parseTtml(c.inputStream.bufferedReader().readText()).ifEmpty { null }
        } finally { c.disconnect() }
    }.getOrNull()
}

// ---------- TTML ----------
private fun time(s: String): Long =
    (s.removeSuffix("s").split(":")
        .fold(0.0) { acc, p -> acc * 60 + (p.toDoubleOrNull() ?: 0.0) } * 1000).toLong()

fun parseTtml(xml: String): List<Line> {
    val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        .parse(xml.byteInputStream())
    val ps = doc.getElementsByTagName("p")
    return (0 until ps.length).mapNotNull { i ->
        val p = ps.item(i) as Element
        if (!p.hasAttribute("begin")) return@mapNotNull null
        val words = mutableListOf<Word>()
        val plain = StringBuilder()
        val kids = p.childNodes
        for (k in 0 until kids.length) {
            val n = kids.item(k)
            if (n.nodeType == Node.TEXT_NODE) {
                val t = n.textContent
                plain.append(t)
                if (t.isNotEmpty() && t.isBlank() && words.isNotEmpty()) {
                    val last = words.last()
                    words[words.lastIndex] = last.copy(text = last.text.trimEnd() + " ")
                }
            } else if (n is Element && !n.hasAttribute("ttm:role")) {
                // background vocals / translation skip
                plain.append(n.textContent)
                if (n.hasAttribute("begin")) words += Word(
                    n.textContent, time(n.getAttribute("begin")), time(n.getAttribute("end"))
                )
            }
        }
        val text = plain.toString().trim()
        if (text.isEmpty()) null
        else Line(time(p.getAttribute("begin")), time(p.getAttribute("end")), text, words)
    }
}

// ---------- Playback position ----------
@Composable
fun rememberPosition(state: PlaybackState?): State<Long> =
    produceState(state?.position ?: 0L, state) {
        val s = state ?: return@produceState
        while (true) {
            value = if (s.state == PlaybackState.STATE_PLAYING)
                s.position + ((SystemClock.elapsedRealtime() - s.lastPositionUpdateTime) * s.playbackSpeed).toLong()
            else s.position
            if (s.state != PlaybackState.STATE_PLAYING) break
            withFrameMillis { }
        }
    }

// ---------- UI ----------
private val Cyan = Color(0xFF35F2F2)

@Composable
fun LyricsIsland(
    lines: List<Line>,
    positionMs: Long,
    albumColor: Color,          // Palette se album art ka colour
    onSeek: (Long) -> Unit,     // controller.transportControls.seekTo(it)
    modifier: Modifier = Modifier
) {
    val list = rememberLazyListState()
    val active = lines.indexOfLast { it.start <= positionMs }

    LaunchedEffect(lines, active) {
        if (!list.isScrollInProgress) list.animateScrollToItem((active - 1).coerceAtLeast(0))
    }

    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(36.dp))
            .background(
                Brush.verticalGradient(
                    listOf(lerp(albumColor, Color.Black, 0.65f), lerp(albumColor, Color.Black, 0.2f))
                )
            )
            .padding(20.dp)
    ) {
        if (active < 0) BasicText("• • •", style = TextStyle(Color.White.copy(alpha = .6f), 22.sp))
        LazyColumn(
            state = list,
            modifier = Modifier.height(150.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 100.dp)
        ) {
            itemsIndexed(lines) { i, line ->
                val isActive = i == active
                BasicText(
                    text = karaoke(line, if (isActive) positionMs else null),
                    style = TextStyle(
                        fontSize = if (isActive) 19.sp else 15.sp,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (isActive) 1f else if (i < active) 0.4f else 0.7f)
                        .clickable { onSeek(line.start) }
                )
            }
        }
    }
}

private fun karaoke(line: Line, pos: Long?): AnnotatedString = buildAnnotatedString {
    if (pos == null || line.words.isEmpty()) {
        // word timing nahi hai to poori line highlight, fake timing nahi
        withStyle(SpanStyle(color = if (pos == null) Color.White else Cyan)) { append(line.text) }
    } else line.words.forEach { w ->
        val f = ((pos - w.start).toFloat() / (w.end - w.start).coerceAtLeast(1)).coerceIn(0f, 1f)
        withStyle(SpanStyle(color = lerp(Color.White, Cyan, f))) { append(w.text) }
    }
}
