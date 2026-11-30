package com.omegaiptv.streamplayer

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.View
import android.widget.ImageView
import java.net.HttpURLConnection
import java.net.URL
import java.util.Collections
import java.util.concurrent.Executors

/** Kanal logoları için küçük, bağımlılıksız görsel yükleyici (bellek önbellekli). */
object LogoLoader {
    private val cache = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val failed = Collections.synchronizedSet(HashSet<String>())
    private val pool = Executors.newFixedThreadPool(4)
    private val main = Handler(Looper.getMainLooper())

    /** Logo yüklenirse [image] görünür olur ve [fallback] gizlenir. */
    fun load(url: String, image: ImageView, fallback: View) {
        image.tag = url
        val cached = if (url.isEmpty()) null else cache.get(url)
        if (cached != null) {
            image.setImageBitmap(cached); image.visibility = View.VISIBLE; fallback.visibility = View.GONE
            return
        }
        image.setImageDrawable(null); image.visibility = View.GONE; fallback.visibility = View.VISIBLE
        if (url.isEmpty() || !url.startsWith("http") || url in failed) return
        pool.execute {
            val bmp = try { fetch(url) } catch (_: Exception) { null }
            if (bmp == null) { failed += url; return@execute }
            cache.put(url, bmp)
            main.post {
                if (image.tag == url) {
                    image.setImageBitmap(bmp); image.visibility = View.VISIBLE; fallback.visibility = View.GONE
                }
            }
        }
    }

    private fun fetch(url: String): Bitmap? {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 10000
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", SourceRepository.USER_AGENT)
        try {
            if (c.responseCode !in 200..299) return null
            val bytes = c.inputStream.use { it.readBytes() }
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            var sample = 1
            while (opts.outWidth / (sample * 2) >= 240 && opts.outHeight / (sample * 2) >= 120) sample *= 2
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        } finally { c.disconnect() }
    }
}
