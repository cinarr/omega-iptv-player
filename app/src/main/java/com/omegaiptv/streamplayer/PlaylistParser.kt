package com.omegaiptv.streamplayer

import org.json.JSONArray
import org.json.JSONObject

data class ChannelItem(
    val name: String,
    val url: String,
    val group: String = "",
    val logo: String = "",
    val userAgent: String? = null,
    val referrer: String? = null,
    var isFavorite: Boolean = false
) {
    val badge: String get() = if (name.length > 16) name.take(15) + "…" else name
}

object PlaylistParser {

    private val attrRegex = Regex("""([\w-]+)="([^"]*)"""")
    private val streamPrefixes = listOf("http://", "https://", "rtmp://", "rtmps://", "rtsp://", "udp://", "rtp://", "content://", "file://")

    /** M3U/M3U8 veya JSON içeriğini kanal listesine çevirir. Boş liste dönebilir (sahte kanal eklenmez). */
    fun parseContent(raw: String): List<ChannelItem> {
        val trimmed = raw.trim().removePrefix("﻿")
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) return parseJson(trimmed)
        return parseM3u(trimmed)
    }

    private fun parseM3u(text: String): List<ChannelItem> {
        val results = mutableListOf<ChannelItem>()
        var title: String? = null
        var group = ""
        var logo = ""
        var ua: String? = null
        var ref: String? = null

        for (line in text.lines()) {
            val clean = line.trim()
            when {
                clean.isEmpty() -> Unit
                clean.startsWith("#EXTINF", ignoreCase = true) -> {
                    val attrs = attrRegex.findAll(clean).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                    // Başlık, tırnak dışındaki son virgülden sonra gelir
                    val comma = lastCommaOutsideQuotes(clean)
                    val t = if (comma != -1) clean.substring(comma + 1).trim() else ""
                    title = t.ifEmpty { attrs["tvg-name"] ?: "Kanal" }
                    group = attrs["group-title"] ?: group
                    logo = attrs["tvg-logo"] ?: ""
                    ua = attrs["user-agent"] ?: attrs["http-user-agent"]
                    ref = attrs["referrer"] ?: attrs["http-referrer"]
                }
                clean.startsWith("#EXTGRP:", ignoreCase = true) -> group = clean.substringAfter(':').trim()
                clean.startsWith("#EXTVLCOPT:", ignoreCase = true) -> {
                    val opt = clean.substringAfter(':')
                    when {
                        opt.startsWith("http-user-agent=") -> ua = opt.substringAfter('=')
                        opt.startsWith("http-referrer=") -> ref = opt.substringAfter('=')
                    }
                }
                clean.startsWith("#") -> Unit
                streamPrefixes.any { clean.startsWith(it, ignoreCase = true) } -> {
                    // URL|User-Agent=...&Referer=... (Kodi biçimi)
                    var url = clean
                    var lineUa = ua
                    var lineRef = ref
                    if (clean.contains('|')) {
                        url = clean.substringBefore('|')
                        clean.substringAfter('|').split('&').forEach { kv ->
                            val k = kv.substringBefore('=').lowercase()
                            val v = kv.substringAfter('=', "")
                            if (k == "user-agent") lineUa = v
                            if (k == "referer" || k == "referrer") lineRef = v
                        }
                    }
                    results.add(ChannelItem(title ?: "Kanal ${results.size + 1}", url, group, logo, lineUa, lineRef))
                    title = null; logo = ""; ua = null; ref = null
                }
            }
        }
        return results
    }

    private fun lastCommaOutsideQuotes(s: String): Int {
        var inQuote = false
        var last = -1
        s.forEachIndexed { i, c ->
            if (c == '"') inQuote = !inQuote
            else if (c == ',' && !inQuote) last = i
        }
        return last
    }

    private fun parseJson(text: String): List<ChannelItem> {
        val results = mutableListOf<ChannelItem>()
        try {
            val arr = if (text.startsWith("[")) JSONArray(text) else {
                val obj = JSONObject(text)
                obj.optJSONArray("channels") ?: obj.optJSONArray("items") ?: obj.optJSONArray("streams") ?: JSONArray()
            }
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val url = item.optString("url").ifEmpty { item.optString("stream_url").ifEmpty { item.optString("link") } }
                if (url.isEmpty()) continue
                val name = item.optString("name").ifEmpty { item.optString("title", "Kanal ${i + 1}") }
                val group = item.optString("group").ifEmpty { item.optString("category").ifEmpty { item.optString("group-title") } }
                val logo = item.optString("logo").ifEmpty { item.optString("tvg-logo") }
                results.add(ChannelItem(name, url, group, logo,
                    item.optString("user_agent").ifEmpty { null },
                    item.optString("referrer").ifEmpty { null }))
            }
        } catch (_: Exception) {
        }
        return results
    }
}
