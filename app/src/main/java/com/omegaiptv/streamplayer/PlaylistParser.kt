package com.omegaiptv.streamplayer

import org.json.JSONArray
import org.json.JSONObject

data class ChannelItem(
    val name: String,
    val badge: String,
    val program: String,
    val quality: String,
    val url: String,
    var isFavorite: Boolean = false
)

object PlaylistParser {

    fun parseContent(raw: String, fallbackName: String = "Özel Yayın"): List<ChannelItem> {
        val trimmed = raw.trim()
        val results = mutableListOf<ChannelItem>()

        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            try {
                val arr = if (trimmed.startsWith("[")) {
                    JSONArray(trimmed)
                } else {
                    val obj = JSONObject(trimmed)
                    obj.optJSONArray("channels") ?: obj.optJSONArray("items") ?: JSONArray()
                }
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val title = item.optString("name", item.optString("title", "Kanal ${i + 1}"))
                    val streamUrl = item.optString("url", item.optString("stream_url", "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"))
                    val qual = item.optString("quality", "1080p")
                    results.add(ChannelItem(title, title.take(10).uppercase(), "Canlı Yayın", qual, streamUrl))
                }
            } catch (_: Exception) {
            }
        } else {
            var currentTitle: String? = null
            for (line in trimmed.lines()) {
                val clean = line.trim()
                if (clean.startsWith("#EXTINF:")) {
                    val comma = clean.lastIndexOf(',')
                    currentTitle = if (comma != -1) clean.substring(comma + 1).trim() else "Yeni Kanal"
                } else if (clean.startsWith("http://") || clean.startsWith("https://")) {
                    val title = currentTitle ?: fallbackName
                    results.add(ChannelItem(title, title.take(10).uppercase(), "Canlı Yayın Akışı", "1080p HD", clean))
                    currentTitle = null
                }
            }
        }

        if (results.isEmpty()) {
            results.add(
                ChannelItem(
                    fallbackName,
                    fallbackName.take(10).uppercase(),
                    "Canlı Yayın",
                    "4K HDR",
                    "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"
                )
            )
        }
        return results
    }

    fun buildXtreamM3uUrl(host: String, user: String, pass: String): String {
        val cleanHost = host.trim().removeSuffix("/")
        return "$cleanHost/get.php?username=$user&password=$pass&type=m3u_plus"
    }
}
