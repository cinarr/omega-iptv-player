package com.omegaiptv.streamplayer

import android.content.Context
import android.os.Environment
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Basit yayın kaydedici. HLS (m3u8) yayınlarında segmentleri sırayla indirip tek dosyaya ekler,
 * doğrudan TS/MP4 yayınlarında akışı olduğu gibi dosyaya yazar.
 * Not: Şifreli (AES/DRM) HLS yayınları kaydedilemez.
 */
class Recorder(private val context: Context) {

    @Volatile private var running = false
    private var thread: Thread? = null
    var currentFile: File? = null
        private set

    val isRecording get() = running

    fun dir(): File = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "Kayitlar").apply { mkdirs() }

    fun list(): List<File> = dir().listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() } ?: emptyList()

    /** onDone ana iş parçacığında DEĞİL, kayıt iş parçacığında çağrılır. */
    fun start(ch: ChannelItem, onDone: (File?, String?) -> Unit) {
        if (running) return
        running = true
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val safe = ch.name.replace(Regex("[^\\p{L}\\p{N}]+"), "_").take(40)
        thread = Thread {
            var err: String? = null
            var file: File? = null
            try {
                val isHls = ch.url.contains(".m3u8", true) || ch.url.contains("m3u8", true)
                file = File(dir(), "${safe}_$stamp.ts")
                currentFile = file
                FileOutputStream(file).use { out -> if (isHls) recordHls(ch, out) else recordRaw(ch, out) }
                if (file.length() == 0L) { file.delete(); file = null; err = "Kayıt boş kaldı" }
            } catch (e: Exception) {
                err = e.message ?: e.javaClass.simpleName
                if (file != null && file.length() == 0L) { file.delete(); file = null }
            } finally {
                running = false
                currentFile = null
            }
            onDone(file, err)
        }.apply { isDaemon = true; start() }
    }

    fun stop() { running = false }

    private fun open(url: String, ch: ChannelItem): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 30000
        c.setRequestProperty("User-Agent", ch.userAgent ?: SourceRepository.USER_AGENT)
        ch.referrer?.let { c.setRequestProperty("Referer", it) }
        return c
    }

    private fun recordRaw(ch: ChannelItem, out: OutputStream) {
        val c = open(ch.url, ch)
        try {
            c.inputStream.use { input ->
                val buf = ByteArray(64 * 1024)
                while (running) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                }
            }
        } finally { c.disconnect() }
    }

    private fun fetchText(url: String, ch: ChannelItem): Pair<String, String> {
        val c = open(url, ch)
        try {
            val text = c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
            return text to c.url.toString() // yönlendirme sonrası gerçek adres
        } finally { c.disconnect() }
    }

    private fun copyTo(url: String, ch: ChannelItem, out: OutputStream) {
        val c = open(url, ch)
        try { c.inputStream.use { it.copyTo(out) } } finally { c.disconnect() }
    }

    private fun recordHls(ch: ChannelItem, out: OutputStream) {
        var (text, base) = fetchText(ch.url, ch)

        // Ana (master) liste ise en yüksek bant genişliğine sahip varyantı seç
        if (text.contains("#EXT-X-STREAM-INF")) {
            val lines = text.lines()
            var best = -1L
            var bestUrl: String? = null
            lines.forEachIndexed { i, l ->
                if (l.startsWith("#EXT-X-STREAM-INF")) {
                    val bw = Regex("BANDWIDTH=(\\d+)").find(l)?.groupValues?.get(1)?.toLongOrNull() ?: 0
                    val next = lines.drop(i + 1).firstOrNull { it.isNotBlank() && !it.startsWith("#") }
                    if (next != null && bw > best) { best = bw; bestUrl = next.trim() }
                }
            }
            val variant = URL(URL(base), bestUrl ?: throw IllegalStateException("HLS varyantı bulunamadı")).toString()
            val r = fetchText(variant, ch); text = r.first; base = r.second
        }
        if (text.contains("#EXT-X-KEY") && !text.contains("METHOD=NONE")) {
            throw IllegalStateException("Şifreli yayın kaydedilemez")
        }

        val seen = LinkedHashSet<String>()
        var initWritten = false
        while (running) {
            var target = 6
            val lines = text.lines()
            for (l in lines) {
                val line = l.trim()
                if (line.startsWith("#EXT-X-TARGETDURATION:")) target = line.substringAfter(':').toIntOrNull() ?: 6
                if (line.startsWith("#EXT-X-MAP:") && !initWritten) {
                    Regex("URI=\"([^\"]+)\"").find(line)?.groupValues?.get(1)?.let {
                        copyTo(URL(URL(base), it).toString(), ch, out); initWritten = true
                    }
                }
                if (line.isEmpty() || line.startsWith("#")) continue
                val seg = URL(URL(base), line).toString()
                if (seen.add(seg)) {
                    if (!running) break
                    copyTo(seg, ch, out)
                }
            }
            while (seen.size > 500) seen.remove(seen.first())
            if (text.contains("#EXT-X-ENDLIST")) break
            // Canlı liste: yeni segmentler için bekle
            var waited = 0
            while (running && waited < target * 500) { Thread.sleep(100); waited += 100 }
            if (!running) break
            val r = fetchText(base, ch); text = r.first
        }
    }
}
