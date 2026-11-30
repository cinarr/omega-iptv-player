package com.omegaiptv.streamplayer

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.zip.GZIPInputStream

/** Kaydedilen bir kaynak: M3U/JSON adresi, Xtream hesabı veya yapıştırılan/dosyadan gelen içerik. */
data class Source(
    val type: String,          // "url" | "xtream" | "file" | "text"
    val name: String,
    val url: String = "",
    val user: String = "",
    val pass: String = "",
    val content: String = ""
) {
    fun toJson(): JSONObject = JSONObject()
        .put("type", type).put("name", name).put("url", url)
        .put("user", user).put("pass", pass).put("content", content)

    companion object {
        fun fromJson(o: JSONObject) = Source(
            o.optString("type"), o.optString("name"), o.optString("url"),
            o.optString("user"), o.optString("pass"), o.optString("content")
        )
    }
}

class SourceRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences("omega", Context.MODE_PRIVATE)

    // ---- Kalıcı ayarlar ----
    var sources: List<Source>
        get() = parseSources(prefs.getString("sources", "[]") ?: "[]")
        set(value) = prefs.edit().putString("sources", JSONArray(value.map { it.toJson() }).toString()).apply()

    var favorites: Set<String>
        get() = prefs.getStringSet("favorites", emptySet())!!.toSet()
        set(value) = prefs.edit().putStringSet("favorites", value).apply()

    var lastChannelUrl: String?
        get() = prefs.getString("last_url", null)
        set(value) = prefs.edit().putString("last_url", value).apply()

    var skipSeconds: Int
        get() = prefs.getInt("skip", 30)
        set(value) = prefs.edit().putInt("skip", value).apply()

    /** Varsayılan en yüksek görüntü yüksekliği (0 = Otomatik). */
    var maxQuality: Int
        get() = prefs.getInt("max_quality", 0)
        set(value) = prefs.edit().putInt("max_quality", value).apply()

    /** "Kaldığın yerden devam et" için son izlenen kanal adresleri (en yeni başta). */
    var history: List<String>
        get() = JSONArray(prefs.getString("history", "[]")).let { a -> List(a.length()) { a.getString(it) } }
        set(value) = prefs.edit().putString("history", JSONArray(value.take(8)).toString()).apply()

    fun pushHistory(url: String) { history = listOf(url) + history.filter { it != url } }


    private fun parseSources(s: String): List<Source> = try {
        val a = JSONArray(s)
        List(a.length()) { Source.fromJson(a.getJSONObject(it)) }
    } catch (_: Exception) { emptyList() }

    fun addSource(src: Source) { sources = sources + src }
    fun removeSource(index: Int) { sources = sources.filterIndexed { i, _ -> i != index } }

    // ---- Yedekleme ----
    fun exportBackup(): String = JSONObject()
        .put("sources", JSONArray(sources.map { it.toJson() }))
        .put("favorites", JSONArray(favorites.toList()))
        .put("skip", skipSeconds)
        .toString(2)

    fun importBackup(json: String) {
        val o = JSONObject(json)
        sources = parseSources(o.optJSONArray("sources")?.toString() ?: "[]")
        val fav = o.optJSONArray("favorites")
        if (fav != null) favorites = List(fav.length()) { fav.getString(it) }.toSet()
        skipSeconds = o.optInt("skip", 30)
    }

    // ---- Yükleme (arka plan iş parçacığında çağrılmalı) ----
    fun loadChannels(src: Source): List<ChannelItem> = when (src.type) {
        "xtream" -> loadXtream(src)
        "url" -> PlaylistParser.parseContent(download(src.url))
        "file" -> PlaylistParser.parseContent(java.io.File(src.url).readText())
        else -> PlaylistParser.parseContent(src.content)
    }

    fun readUri(uri: Uri): String =
        context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""

    private fun loadXtream(src: Source): List<ChannelItem> {
        val host = normalizeHost(src.url)
        val u = URLEncoder.encode(src.user, "UTF-8")
        val p = URLEncoder.encode(src.pass, "UTF-8")
        val base = "$host/player_api.php?username=$u&password=$p"

        val info = JSONObject(download(base))
        val userInfo = info.optJSONObject("user_info")
        if (userInfo == null || userInfo.optInt("auth", 0) != 1) {
            throw IllegalStateException("Xtream girişi başarısız (kullanıcı adı/şifre hatalı ya da hesap pasif)")
        }
        val formats = userInfo.optJSONArray("allowed_output_formats")?.toString() ?: ""
        val ext = if (formats.contains("m3u8") || formats.isEmpty()) "m3u8" else "ts"

        val cats = mutableMapOf<String, String>()
        runCatching {
            val ca = JSONArray(download("$base&action=get_live_categories"))
            for (i in 0 until ca.length()) {
                val c = ca.getJSONObject(i)
                cats[c.optString("category_id")] = c.optString("category_name")
            }
        }

        val streams = JSONArray(download("$base&action=get_live_streams"))
        return List(streams.length()) { i ->
            val s = streams.getJSONObject(i)
            ChannelItem(
                name = s.optString("name", "Kanal ${i + 1}"),
                url = "$host/live/${src.user}/${src.pass}/${s.optString("stream_id")}.$ext",
                group = cats[s.optString("category_id")] ?: "",
                logo = s.optString("stream_icon")
            )
        }
    }

    companion object {
        const val USER_AGENT = "OmegaIPTV/1.0 (Linux; Android) ExoPlayer"

        fun normalizeHost(h: String): String {
            var host = h.trim().removeSuffix("/")
            if (!host.startsWith("http://") && !host.startsWith("https://")) host = "http://$host"
            return host
        }

        fun download(address: String, redirects: Int = 5): String {
            val conn = URL(address).openConnection() as HttpURLConnection
            conn.connectTimeout = 15000
            conn.readTimeout = 30000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", USER_AGENT)
            conn.setRequestProperty("Accept-Encoding", "gzip")
            try {
                val code = conn.responseCode
                // HttpURLConnection http<->https yönlendirmesini kendisi izlemez
                if (code in 301..308 && redirects > 0) {
                    val loc = conn.getHeaderField("Location") ?: throw IllegalStateException("HTTP $code")
                    return download(URL(URL(address), loc).toString(), redirects - 1)
                }
                if (code !in 200..299) throw IllegalStateException("Sunucu HTTP $code döndürdü")
                var input: InputStream = conn.inputStream
                if ("gzip".equals(conn.contentEncoding, true)) input = GZIPInputStream(input)
                return input.use { it.readBytes().toString(Charsets.UTF_8) }
            } finally {
                conn.disconnect()
            }
        }
    }
}
