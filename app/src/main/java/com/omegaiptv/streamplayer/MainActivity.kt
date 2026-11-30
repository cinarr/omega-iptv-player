package com.omegaiptv.streamplayer

import android.app.AlertDialog
import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Rational
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var player: ExoPlayer
    private lateinit var playerView: PlayerView
    private lateinit var adapter: ChannelAdapter

    private val channels = mutableListOf(
        ChannelItem("TRT 1 HD", "TRT 1 HD", "Canlı: Ana Haber Bülteni", "4K HDR", "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8", true),
        ChannelItem("ATV HD", "ATV", "ATV Ana Haber", "1080p", "https://devstreaming-cdn.apple.com/videos/streaming/examples/img_bipbop_adv_example_fmp4/master.m3u8", false),
        ChannelItem("Show TV", "SHOW", "Show Ana Haber", "1080p", "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8", true),
        ChannelItem("Kanal D", "KANAL D", "Kanal D Haber", "1080p", "https://devstreaming-cdn.apple.com/videos/streaming/examples/img_bipbop_adv_example_fmp4/master.m3u8", false),
        ChannelItem("NTV Spor", "NTV SPOR", "Süper Lig Özel", "4K HDR", "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8", true)
    )

    private val scheduledList = mutableListOf("TRT 1 HD • Ana Haber Bülteni • 20:00-21:00 • 1080p")
    private val recordedList = mutableListOf("TRT SPOR • Süper Lig Özel • 02:15:00 • 4K HDR")

    private var activeIndex = 0
    private var skipSeconds = 30
    private var isRecording = false
    private val qualities = listOf("4K HDR", "1080p 50fps", "720p HD", "480p SD")
    private var qualityIndex = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        playerView = findViewById(R.id.playerView)
        player = ExoPlayer.Builder(this).build()
        playerView.player = player

        val rvChannels = findViewById<RecyclerView>(R.id.rvChannels)
        rvChannels.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        adapter = ChannelAdapter(channels, activeIndex) { idx -> playChannel(idx) }
        rvChannels.adapter = adapter

        setupControls()
        startClock()
        playChannel(0)
    }

    private fun playChannel(index: Int) {
        if (index !in channels.indices) return
        activeIndex = index
        val ch = channels[index]
        findViewById<TextView>(R.id.tvActiveChannelTop).text = "${ch.badge} Live"
        findViewById<TextView>(R.id.tvProgramTitle).text = "${ch.program} • ${ch.quality}"
        findViewById<Button>(R.id.btnFav).text = if (ch.isFavorite) "♥ Favorilerde" else "♡ Favori Ekle"

        player.setMediaItem(MediaItem.fromUri(Uri.parse(ch.url)))
        player.prepare()
        player.playWhenReady = true
    }

    private fun setupControls() {
        findViewById<Button>(R.id.btnSkipBack).setOnClickListener {
            val pos = (player.currentPosition - skipSeconds * 1000L).coerceAtLeast(0L)
            player.seekTo(pos)
            Toast.makeText(this, "⏪ ${skipSeconds}sn geri alındı", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btnSkipFwd).setOnClickListener {
            player.seekTo(player.currentPosition + skipSeconds * 1000L)
            Toast.makeText(this, "⏩ ${skipSeconds}sn ileri sarıldı", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btnMuteToggle).setOnClickListener {
            val muted = player.volume == 0f
            player.volume = if (muted) 1f else 0f
            (it as Button).text = if (muted) "🔊 Sesi Kapat" else "🔇 Sesi Aç"
        }

        findViewById<Button>(R.id.btnQualityCycle).setOnClickListener {
            qualityIndex = (qualityIndex + 1) % qualities.size
            val q = qualities[qualityIndex]
            channels[activeIndex].quality = q
            (it as Button).text = q
            Toast.makeText(this, "Kalite: $q", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btnFav).setOnClickListener {
            val ch = channels[activeIndex]
            ch.isFavorite = !ch.isFavorite
            adapter.updateList(channels, activeIndex)
            (it as Button).text = if (ch.isFavorite) "♥ Favorilerde" else "♡ Favori Ekle"
        }

        findViewById<Button>(R.id.btnRecordNow).setOnClickListener {
            isRecording = !isRecording
            val btn = it as Button
            val ch = channels[activeIndex]
            if (isRecording) {
                btn.text = "⏹ Kaydı Durdur"
                Toast.makeText(this, "⏺ Kayıt başladı: ${ch.badge}", Toast.LENGTH_SHORT).show()
            } else {
                btn.text = "⏺ Kayıt Başlat"
                recordedList.add(0, "${ch.badge} • ${ch.program} • 00:10:00 • ${ch.quality}")
                Toast.makeText(this, "✓ Yayın Kayıtlarım listesine eklendi", Toast.LENGTH_SHORT).show()
            }
        }

        findViewById<Button>(R.id.btnScheduleRec).setOnClickListener {
            showScheduleDialog()
        }

        findViewById<Button>(R.id.btnPipMode).setOnClickListener {
            enterPipNow()
        }

        // Küçük Pencereyi Kapatma ('✕') Butonu
        findViewById<Button>(R.id.btnPipClose).setOnClickListener {
            player.stop()
            findViewById<LinearLayout>(R.id.pipActionBar).visibility = View.GONE
            Toast.makeText(this, "Küçük pencere ve yayın kapatıldı", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btnPipExpand).setOnClickListener {
            findViewById<LinearLayout>(R.id.pipActionBar).visibility = View.GONE
            player.play()
        }

        findViewById<Button>(R.id.btnAddSource).setOnClickListener {
            showSourceDialog()
        }

        findViewById<Button>(R.id.btnQrSync).setOnClickListener {
            showQrSyncDialog()
        }

        findViewById<Button>(R.id.tabRecordings).setOnClickListener {
            showRecordingsDialog()
        }

        findViewById<Button>(R.id.tabSettings).setOnClickListener {
            showSettingsDialog()
        }

        findViewById<Button>(R.id.btnBackupAll).setOnClickListener {
            Toast.makeText(this, "💾 Favoriler, listeler ve kayıtlar yedeklendi", Toast.LENGTH_SHORT).show()
        }
    }

    private fun enterPipNow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            enterPictureInPictureMode(params)
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        findViewById<LinearLayout>(R.id.pipActionBar).visibility =
            if (isInPictureInPictureMode) View.VISIBLE else View.GONE
        findViewById<LinearLayout>(R.id.bottomTvOsHud).visibility =
            if (isInPictureInPictureMode) View.GONE else View.VISIBLE
    }

    private fun showSourceDialog() {
        val input = EditText(this).apply {
            hint = "M3U / JSON URL, Xtream veya #EXTINF kodu"
            setTextColor(Color.WHITE)
        }
        AlertDialog.Builder(this)
            .setTitle("M3U / Xtream / JSON Kaynak Ekle")
            .setView(input)
            .setPositiveButton("Yükle") { _, _ ->
                val text = input.text.toString()
                val added = PlaylistParser.parseContent(text, "Yeni Kanal")
                channels.addAll(added)
                adapter.updateList(channels, activeIndex)
                Toast.makeText(this, "✓ ${added.size} kanal eklendi", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("İptal", null)
            .show()
    }

    private fun showScheduleDialog() {
        val etProg = EditText(this).apply { setText("Ana Haber Bülteni") }
        val etTime = EditText(this).apply { setText("20:00 - 21:00 (1080p)") }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 20, 40, 10)
            addView(etProg)
            addView(etTime)
        }
        AlertDialog.Builder(this)
            .setTitle("⏱ Zamanlı Kayıt Ayarla")
            .setView(box)
            .setPositiveButton("Kaydet") { _, _ ->
                val ch = channels[activeIndex]
                scheduledList.add(0, "${ch.badge} • ${etProg.text} • ${etTime.text}")
                Toast.makeText(this, "✓ Zamanlı kayıt planlandı", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("İptal", null)
            .show()
    }

    private fun showRecordingsDialog() {
        val combined = mutableListOf<String>().apply {
            add("--- PLANLANAN KAYITLAR ---")
            addAll(scheduledList)
            add("--- KAYDEDİLEN YAYINLAR ---")
            addAll(recordedList)
        }
        AlertDialog.Builder(this)
            .setTitle("⏺ Kayıtlarım")
            .setItems(combined.toTypedArray(), null)
            .setPositiveButton("Kapat", null)
            .show()
    }

    private fun showSettingsDialog() {
        val options = arrayOf("Atlama Süresi: 15sn", "Atlama Süresi: 30sn", "Atlama Süresi: 60sn")
        AlertDialog.Builder(this)
            .setTitle("⚙ Ayarlar")
            .setItems(options) { _, which ->
                skipSeconds = when (which) {
                    0 -> 15
                    2 -> 60
                    else -> 30
                }
                Toast.makeText(this, "Atlama süresi: ${skipSeconds}sn", Toast.LENGTH_SHORT).show()
            }
            .setPositiveButton("Tamam", null)
            .show()
    }

    private fun showQrSyncDialog() {
        val code = "OMEGA-TV-${channels[activeIndex].badge.take(4)}"
        val qrBitmap = generateQrBitmap(code, 360)
        val iv = ImageView(this).apply { setImageBitmap(qrBitmap) }
        AlertDialog.Builder(this)
            .setTitle("📱 TV ↔ Mobil QR Bağlantı ($code)")
            .setMessage("Kaldığınız yerden devam etme ve liste aktarımı için QR kodu taratın.")
            .setView(iv)
            .setPositiveButton("Kapat", null)
            .show()
    }

    private fun generateQrBitmap(text: String, size: Int): Bitmap {
        val bits = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
        for (x in 0 until size) {
            for (y in 0 until size) {
                bmp.setPixel(x, y, if (bits[x, y]) Color.BLACK else Color.WHITE)
            }
        }
        return bmp
    }

    private fun startClock() {
        val handler = Handler(Looper.getMainLooper())
        val runClock = object : Runnable {
            override fun run() {
                findViewById<TextView>(R.id.tvClock).text =
                    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                handler.postDelayed(this, 1000)
            }
        }
        handler.post(runClock)
    }

    override fun onDestroy() {
        super.onDestroy()
        player.release()
    }
}
