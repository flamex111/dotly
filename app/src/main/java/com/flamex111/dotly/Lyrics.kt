package com.flamex111.dotly

import org.json.JSONObject
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.abs

/**
 * Lyrics, lrc.red first — reference: Krishna's own Wavr repo
 * (shared/.../data/lyrics/LrcRed.kt + TtmlLyrics.kt + LyricLine.kt).
 * lrc.red files Apple TTML by ISRC at /s/{ISRC}.ttml; without an ISRC its
 * /search.json is matched strictly (core title + version words + shared
 * artist + duration within 6s) so a wrong edit never scrolls. TTML spans
 * are syllables; whitespace separates words, adjacent spans are one word.
 * Fallback: LRCLIB (line-synced / plain). Attribution: lrc.red credited in UI.
 */
data class LyricSyllable(val startMs: Long, val endMs: Long, val startChar: Int, val endChar: Int)
data class LyricWord(val startMs: Long, val endMs: Long, val text: String, val syllables: List<LyricSyllable> = emptyList()) {
    fun charsSungAt(pos: Long): Float {
        if (pos <= startMs) return 0f
        if (pos >= endMs) return text.length.toFloat()
        if (syllables.isEmpty()) return (pos - startMs).toFloat() / (endMs - startMs).coerceAtLeast(1) * text.length
        for (s in syllables) {
            if (pos < s.startMs) return s.startChar.toFloat()
            if (pos < s.endMs) return s.startChar + (pos - s.startMs).toFloat() / (s.endMs - s.startMs).coerceAtLeast(1) * (s.endChar - s.startChar)
        }
        return text.length.toFloat()
    }
}
data class LyricLine(val timeMs: Long, val text: String, val words: List<LyricWord> = emptyList(),
                     val endMs: Long? = null, val background: LyricLine? = null) {
    val wordSynced get() = words.isNotEmpty()
}
data class LyricsResult(val lines: List<LyricLine>, val provider: String, val synced: Boolean, val plain: String? = null)

object Lyrics {
    private const val UA = "Dotly/0.7 (https://github.com/flamex111/dotly; krishnaxvijay@gmail.com)"
    private val cache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, LyricsResult?>>()
    private val ISRC = Regex("[A-Z]{2}[A-Z0-9]{3}\\d{7}")
    private val VERSION_WORDS = setOf("live", "remix", "acoustic", "instrumental", "karaoke", "sped", "slowed", "reverb", "cover", "demo", "unplugged", "remaster", "remastered")

    fun fetch(title: String, artist: String, album: String, durationMs: Long, isrc: String?): LyricsResult? {
        val key = "$title|$artist|$durationMs|$isrc".lowercase(Locale.ROOT)
        cache[key]?.let { if (System.currentTimeMillis() - it.first < 12 * 3600_000L) return it.second }
        val result = lrcRed(title, artist, durationMs, isrc) ?: lrclib(title, artist, album, durationMs)
            ?: artist.substringBefore(",").trim().takeIf { it.isNotBlank() && it != artist }?.let { lrclib(title, it, album, durationMs) }
        if (result != null) { if (cache.size > 36) cache.clear(); cache[key] = System.currentTimeMillis() to result }
        return result
    }

    private fun get(url: String): String? = try {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.setRequestProperty("User-Agent", UA); conn.setRequestProperty("X-Client-ID", UA)
        conn.connectTimeout = 3300; conn.readTimeout = 4000; conn.instanceFollowRedirects = true
        if (conn.responseCode in 200..299) conn.inputStream.bufferedReader().use { it.readText() } else null
    } catch (e: Exception) { null }

    private fun lrcRed(title: String, artist: String, durationMs: Long, isrc: String?): LyricsResult? {
        val known = isrc?.trim()?.uppercase(Locale.ROOT)?.takeIf { ISRC.matches(it) }
        if (known != null) document("https://lrc.red/s/$known.ttml")?.let { return it }
        for (q in listOf("$title $artist".trim(), title.trim()).distinct()) {
            if (q.isEmpty()) continue
            val body = get("https://lrc.red/search.json?q=" + URLEncoder.encode(q, "UTF-8")) ?: continue
            val hits = try { JSONObject(body).optJSONArray("hits") } catch (e: Exception) { null } ?: continue
            var bestIsrc: String? = null; var bestDist = Double.MAX_VALUE
            for (i in 0 until hits.length()) {
                val h = hits.optJSONObject(i) ?: continue
                val name = h.optString("title"); val code = h.optString("isrc").uppercase(Locale.ROOT)
                if (!ISRC.matches(code) || code == known) continue
                if (coreOf(name) != coreOf(title) || versionOf(name) != versionOf(title)) continue
                val wanted = artistsOf(artist); val credited = artistsOf(h.optString("artist"))
                if (wanted.isNotEmpty() && credited.none { c -> wanted.any { w -> c.contains(w) || w.contains(c) } }) continue
                val dur = h.optDouble("duration", -1.0)
                val dist = if (durationMs > 0 && dur > 0) abs(dur - durationMs / 1000.0) else 0.0
                if (dist > 6.0) continue
                if (dist < bestDist) { bestDist = dist; bestIsrc = code }
            }
            if (bestIsrc != null) document("https://lrc.red/s/$bestIsrc.ttml")?.let { return it }
        }
        return null
    }

    private fun document(url: String): LyricsResult? {
        val body = get(url) ?: return null
        val lines = parseTtml(body)
        return if (lines.isEmpty()) null else LyricsResult(lines, "lrc.red", true)
    }

    private fun lrclib(title: String, artist: String, album: String, durationMs: Long): LyricsResult? {
        val q = "artist_name=${enc(artist)}&track_name=${enc(title)}&album_name=${enc(album)}&duration=${durationMs / 1000}"
        val body = get("https://lrclib.net/api/get?$q") ?: return null
        val o = try { JSONObject(body) } catch (e: Exception) { return null }
        val synced = o.optString("syncedLyrics")
        if (synced.isNotBlank()) {
            val lines = parseLrc(synced)
            if (lines.isNotEmpty()) return LyricsResult(lines, "LRCLIB", true)
        }
        val plain = if (o.isNull("plainLyrics")) "" else o.optString("plainLyrics")
        return if (plain.isNotBlank()) LyricsResult(emptyList(), "LRCLIB", false, plain) else null
    }
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    fun parseLrc(lrc: String): List<LyricLine> {
        val stamp = Regex("""\[(\d{1,4}):(\d{1,2}(?:\.\d{1,3})?)]""")
        val offset = Regex("""(?i)\[offset:\s*([+-]?\d+)\s*]""").find(lrc)
            ?.groupValues?.get(1)?.toLongOrNull()?.coerceIn(-60000,60000) ?: 0L
        return lrc.lineSequence().flatMap { line ->
            val text = stamp.replace(line, "").trim()
            if (text.isBlank()) emptySequence() else stamp.findAll(line).map { hit ->
                val ms = hit.groupValues[1].toLong() * 60000 +
                    Math.round(hit.groupValues[2].toDouble() * 1000)
                LyricLine((ms - offset).coerceAtLeast(0L),text)
            }
        }.sortedBy { it.timeMs }.toList()
    }

    // ---- TTML (adapted from Wavr TtmlLyrics) ----
    private data class Piece(val start: Long, val end: Long, val text: String)
    fun parseTtml(ttml: String): List<LyricLine> = try {
        require(!ttml.contains("<!DOCTYPE", ignoreCase = true))
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            listOf("http://apache.org/xml/features/disallow-doctype-decl").forEach { runCatching { setFeature(it, true) } }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { isExpandEntityReferences = false }
        }
        val doc = factory.newDocumentBuilder().parse(InputSource(StringReader(ttml)))
        val ps = doc.getElementsByTagName("p")
        val out = mutableListOf<LyricLine>()
        for (i in 0 until ps.length) {
            val p = ps.item(i) as? Element ?: continue
            val lead = mutableListOf<Piece>(); val bg = mutableListOf<Piece>()
            collect(p, lead, bg)
            val words = mergeWords(lead)
            if (words.isEmpty()) {
                val text = p.textContent?.trim().orEmpty(); val begin = time(p.getAttribute("begin")) ?: continue
                if (text.isNotEmpty()) out.add(LyricLine(begin, text, endMs = time(p.getAttribute("end"))?.takeIf { it > begin }))
            } else {
                val bgWords = mergeWords(bg)
                val background = if (bgWords.isEmpty()) null else
                    LyricLine(bgWords.first().startMs, bgWords.joinToString(" ") { it.text }, bgWords)
                val begin = time(p.getAttribute("begin")) ?: words.first().startMs
                out.add(LyricLine(minOf(begin, words.first().startMs), words.joinToString(" ") { it.text }, words,
                    endMs = time(p.getAttribute("end")), background = background))
            }
        }
        out.sortedBy { it.timeMs }
    } catch (e: Exception) { emptyList() }

    private fun collect(node: Node, out: MutableList<Piece>, bg: MutableList<Piece>) {
        val kids = node.childNodes
        for (i in 0 until kids.length) {
            val child = kids.item(i)
            when {
                child is Element -> {
                    val role = qualified(child, "ttm:role")
                    when {
                        role == "x-translation" || role == "x-roman" -> {}
                        role == "x-bg" -> collect(child, bg, bg)
                        else -> {
                            val begin = time(child.getAttribute("begin")); val end = time(child.getAttribute("end"))
                            val hasElementKids = (0 until child.childNodes.length).any { child.childNodes.item(it) is Element }
                            if (begin != null && !hasElementKids) {
                                out.add(Piece(begin, end ?: begin, child.textContent ?: ""))
                            } else collect(child, out, bg)
                        }
                    }
                }
                child.nodeType == Node.TEXT_NODE -> {
                    val t = child.nodeValue ?: ""
                    if (t.isNotEmpty() && out.isNotEmpty()) out.add(Piece(-1, -1, t))
                }
            }
        }
    }
    private fun qualified(e: Element, name: String): String {
        e.getAttribute(name).takeIf { it.isNotEmpty() }?.let { return it }
        val local = name.substringAfter(':')
        val attrs = e.attributes ?: return ""
        for (i in 0 until attrs.length) {
            val a = attrs.item(i)
            if (a.nodeName == name || a.nodeName == local || a.localName == local) return a.nodeValue.orEmpty()
        }
        return ""
    }
    /** Adjacent spans with no whitespace between them are syllables of one word. */
    private fun mergeWords(pieces: List<Piece>): List<LyricWord> {
        val words = mutableListOf<LyricWord>()
        var cur = mutableListOf<Piece>()
        fun flush() {
            val timed = cur.filter { it.start >= 0 }
            if (timed.isNotEmpty()) {
                val text = timed.joinToString("") { it.text }.trim()
                if (text.isNotEmpty()) {
                    var pos = 0; val syllables = mutableListOf<LyricSyllable>()
                    // Rebuild char offsets against the trimmed text.
                    val raw = timed.joinToString("") { it.text }; val lead = raw.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
                    for (p in timed) {
                        val start = (pos - lead).coerceIn(0, text.length)
                        pos += p.text.length
                        val end = (pos - lead).coerceIn(start, text.length)
                        if (end > start) syllables.add(LyricSyllable(p.start, maxOf(p.start, p.end), start, end))
                    }
                    words.add(LyricWord(timed.first().start, timed.maxOf { it.end }, text,
                        if (syllables.size > 1) syllables else emptyList()))
                }
            }
            cur = mutableListOf()
        }
        for (p in pieces) {
            if (p.start < 0) { if (p.text.any { it.isWhitespace() }) flush() }
            else {
                if (p.text.startsWith(" ") && cur.isNotEmpty()) flush()
                cur.add(p)
                if (p.text.endsWith(" ")) flush()
            }
        }
        flush()
        return words
    }
    private fun time(v: String): Long? {
        if (v.isBlank()) return null
        return try {
            val parts = v.trim().removeSuffix("s").split(":")
            when (parts.size) {
                1 -> (parts[0].toDouble() * 1000).toLong()
                2 -> parts[0].toLong() * 60000 + (parts[1].toDouble() * 1000).toLong()
                3 -> parts[0].toLong() * 3600000 + parts[1].toLong() * 60000 + (parts[2].toDouble() * 1000).toLong()
                else -> null
            }
        } catch (e: Exception) { null }
    }

    // ---- matching helpers (Wavr LrcRed rules) ----
    private fun normalized(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
            .lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N} ,&]"), " ").replace(Regex("\\s+"), " ").trim()
    private fun coreOf(title: String): String =
        normalized(title.replace(Regex("\\([^)]*\\)|\\[[^]]*]"), " ").substringBefore(" - "))
            .ifEmpty { normalized(title) }
    private fun versionOf(title: String): Set<String> {
        val extras = Regex("\\(([^)]*)\\)|\\[([^]]*)]").findAll(title).joinToString(" ") { it.value } +
            " " + title.substringAfter(" - ", "")
        return normalized(extras).split(' ').filter { it in VERSION_WORDS && it != "remaster" && it != "remastered" }.toSet()
    }
    private fun artistsOf(artist: String): Set<String> =
        normalized(artist).split(Regex("\\b(feat|ft|with|and)\\b|&|,")).map { it.trim() }.filter { it.length > 1 }.toSet()

    fun currentIndex(lines: List<LyricLine>, posMs: Long): Int {
        var idx = -1
        for (i in lines.indices) { if (lines[i].timeMs <= posMs) idx = i else break }
        return idx
    }
}
