package com.dotly.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import java.net.URLEncoder

// Response format abhi confirm nahi: JSON mein pehla matching "isrc" dhoondta hai
suspend fun findIsrc(title: String, artist: String): String? = withContext(Dispatchers.IO) {
    runCatching {
        val c = URL("https://lrc.red/search.json?q=" + URLEncoder.encode("$title $artist", "UTF-8")).openConnection()
        c.setRequestProperty("User-Agent", "Dotly/0.1")
        c.connectTimeout = 8000; c.readTimeout = 8000
        val body = c.getInputStream().bufferedReader().readText().trim()
        walk(if (body.startsWith("[")) JSONArray(body) else JSONObject(body), title)
    }.getOrNull()
}

private fun walk(n: Any?, title: String): String? {
    if (n is JSONObject) {
        val isrc = n.optString("isrc")
        val name = n.optString("title", n.optString("name"))
        if (isrc.isNotEmpty() && name.startsWith(title.substringBefore(" ("), true)) return isrc
        return n.keys().asSequence().firstNotNullOfOrNull { walk(n.opt(it), title) }
    }
    if (n is JSONArray) return (0 until n.length()).firstNotNullOfOrNull { walk(n.opt(it), title) }
    return null
}
