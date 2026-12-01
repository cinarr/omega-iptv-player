package com.omegaiptv.streamplayer

import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.text.InputType
import android.util.Rational
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.*
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.omegaiptv.streamplayer.UiKit.add
import com.omegaiptv.streamplayer.UiKit.dp
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

@OptIn(UnstableApi::class)
class MainActivity : AppCompatActivity() {

    private lateinit var player: ExoPlayer
    private lateinit var playerView: PlayerView
    private lateinit var adapter: ChannelAdapter
    private lateinit var rvChannels: RecyclerView
    private lateinit var topHud: View
    private lateinit var bottomHud: View
    private lateinit var overlay: FrameLayout
    private lateinit var tvTop: TextView
    private lateinit var tvTitle: TextView
    private lateinit var tvSub: TextView
    private lateinit var tvQuality: TextView
    private lateinit var tvAudio: TextView
    private lateinit var pbPosition: ProgressBar
    private lateinit var tvPosition: TextView
    private lateinit var qualityChips: LinearLayout
    private lateinit var tabs: List<TextView>

    private lateinit var repo: SourceRepository
    private lateinit var recorder: Recorder
    private val io = Executors.newSingleThreadExecutor()
    private val ui = Handler(Looper.getMainLooper())

    private var allChannels: List<ChannelItem> = emptyList()
    private var visible: List<ChannelItem> = emptyList()
    private var currentGroup = GROUP_ALL
    private var active: ChannelItem? = null
    private var hudVisible = true
    private var qualityHeights: List<Int> = emptyList()
    private var selectedHeight = 0 // 0 = Otomatik
    private var triedHls = false
    private val scheduled = mutableListOf<Scheduled>()
    private var sourceNameInput: EditText? = null

    private data class Scheduled(val channel: ChannelItem, val at: Long, val minutes: Int, val runnable: Runnable)

    private val hideHudRunnable = Runnable { hideHud() }

    // ---- Dosya seçiciler (izin gerektirmez: Storage Access Framework) ----
    private val pickPlaylist = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@registerForActivityResult
        val name = sourceNameInput?.text?.toString()?.trim().orEmpty().ifEmpty { displayName(uri) ?: "Dosya" }
        runBg("Dosya okunuyor…", { repo.readUri(uri) }) { text -> addTextSource(name, text) }
    }
    private val createBackup = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri ?: return@registerForActivityResult
        runBg("Yedekleniyor…", {
            contentResolver.openOutputStream(uri)?.use { it.write(repo.exportBackup().toByteArray()) }
        }) { toast("Kaynaklar, favoriler ve ayarlar yedeklendi") }
    }
    private val restoreBackup = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@registerForActivityResult
        runBg("Yedek yükleniyor…", { repo.importBackup(repo.readUri(uri)) }) {
            toast("Yedek geri yüklendi"); closeOverlay(); reloadAll()
        }
    }

    /**
     * Arayüz TV için tasarlandı (yatayda ~540dp yükseklik). Telefonda yükseklik ~390-410dp olduğundan
     * kartlar/yazılar ekranı kaplıyordu; küçük ekranlarda yoğunluğu düşürüp TV oranıyla aynı görünümü veriyoruz.
     */
    override fun attachBaseContext(newBase: android.content.Context) {
        val cfg = Configuration(newBase.resources.configuration)
        val sw = cfg.smallestScreenWidthDp
        if (sw in 1 until DESIGN_HEIGHT_DP) {
            val k = DESIGN_HEIGHT_DP.toFloat() / sw
            cfg.densityDpi = (newBase.resources.displayMetrics.densityDpi / k).toInt()
            cfg.screenWidthDp = (cfg.screenWidthDp * k).toInt()
            cfg.screenHeightDp = (cfg.screenHeightDp * k).toInt()
            cfg.smallestScreenWidthDp = DESIGN_HEIGHT_DP
            super.attachBaseContext(newBase.createConfigurationContext(cfg))
        } else super.attachBaseContext(newBase)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        repo = SourceRepository(this)
        recorder = Recorder(this)

        playerView = findViewById(R.id.playerView)
        rvChannels = findViewById(R.id.rvChannels)
        topHud = findViewById(R.id.topHudBar)
        bottomHud = findViewById(R.id.bottomTvOsHud)
        overlay = findViewById(R.id.overlayContainer)
        tvTop = findViewById(R.id.tvActiveChannelTop)
        tvTitle = findViewById(R.id.tvProgramTitle)
        tvSub = findViewById(R.id.tvProgramSub)
        tvQuality = findViewById(R.id.tvQualityBadge)
        tvAudio = findViewById(R.id.tvAudioBadge)
        pbPosition = findViewById(R.id.pbPosition)
        tvPosition = findViewById(R.id.tvPosition)
        qualityChips = findViewById(R.id.qualityChips)
        tabs = listOf(R.id.tabLive, R.id.tabGuide, R.id.tabRecordings, R.id.tabAddSource, R.id.tabMobile, R.id.tabSettings)
            .map { findViewById(it) }

        // Cihazın donanımı çözemediği sesleri (AC3/DTS vb.) FFmpeg çözer; donanım çözücü açılamazsa yedeğine geçilir
        val renderers = DefaultRenderersFactory(this)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setEnableDecoderFallback(true)
        player = ExoPlayer.Builder(this, renderers).build()
        playerView.player = player
        playerView.useController = false // Kendi tvOS paneli kullanılıyor
        playerView.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
        player.addListener(playerListener)

        rvChannels.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        // Kanala/filme tıklanınca tüm menü ve düğmeler gizlenir, yalnızca yayın kalır
        adapter = ChannelAdapter(onSelect = { playChannel(it); hideHud() }, onFocus = { scheduleHideHud() })
        rvChannels.adapter = adapter
        rvChannels.itemAnimator = null

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    overlay.visibility == View.VISIBLE -> closeOverlay()
                    hudVisible && allChannels.isNotEmpty() -> hideHud()
                    else -> finish()
                }
            }
        })

        setupControls()
        rebuildQualityChips()
        startTicker()
        setTitleTexts(getString(R.string.app_name), "", "")
        selectTab(R.id.tabLive)
        reloadAll()
    }

    // =====================================================================
    // Kaynak yükleme
    // =====================================================================

    private fun reloadAll() {
        val sources = repo.sources
        if (sources.isEmpty()) {
            allChannels = emptyList()
            applyGroup(GROUP_ALL)
            setTitleTexts("OMEGA IPTV", "Henüz kaynak eklenmedi", "Kaynak Ekle ile M3U, Xtream veya dosya yükleyin")
            showHud(autoHide = false)
            showSourcePanel()
            return
        }
        runBg("Kanallar yükleniyor…", {
            val errors = mutableListOf<String>()
            val list = sources.flatMap { src ->
                try { repo.loadChannels(src) } catch (e: Exception) {
                    errors += "${src.name}: ${e.message}"; emptyList()
                }
            }.distinctBy { it.url }
            list to errors
        }) { (list, errors) ->
            val favs = repo.favorites
            list.forEach { it.isFavorite = it.url in favs }
            allChannels = list
            applyGroup(if (currentGroup == GROUP_ALL || currentGroup == GROUP_FAV || list.any { it.group == currentGroup }) currentGroup else GROUP_ALL)
            if (errors.isNotEmpty()) toast("Bazı kaynaklar yüklenemedi:\n" + errors.joinToString("\n"), long = true)
            if (list.isEmpty()) {
                setTitleTexts("OMEGA IPTV", "Kanal bulunamadı", "Kaynak adresini veya Xtream hesabını kontrol edin")
                showHud(autoHide = false)
                return@runBg
            }
            toast("${list.size} kanal yüklendi")
            val last = list.firstOrNull { it.url == repo.lastChannelUrl } ?: list.first()
            playChannel(last)
            showHud()
        }
    }

    private fun applyGroup(group: String) {
        currentGroup = group
        visible = when (group) {
            GROUP_ALL -> allChannels
            GROUP_FAV -> allChannels.filter { it.isFavorite }
            else -> allChannels.filter { it.group == group }
        }
        adapter.submit(visible, active?.url)
        val idx = adapter.indexOf(active?.url)
        rvChannels.scrollToPosition(if (idx >= 0) idx else 0)
    }

    /** Test edip başarılıysa kaydeder. */
    private fun tryAddSource(src: Source) {
        runBg("Kaynak kontrol ediliyor…", { repo.loadChannels(src) }) { list ->
            if (list.isEmpty()) {
                toast("Kaynakta oynatılabilir kanal bulunamadı. Adresin M3U/JSON döndürdüğünden emin olun.", long = true)
            } else {
                repo.addSource(src)
                toast("${src.name}: ${list.size} kanal bulundu")
                closeOverlay()
                reloadAll()
            }
        }
    }

    private fun addTextSource(name: String, text: String) {
        // Büyük listeler SharedPreferences yerine dosyada tutulur
        val f = File(filesDir, "playlist_${System.currentTimeMillis()}.m3u")
        f.writeText(text)
        tryAddSource(Source("file", name, url = f.absolutePath))
    }

    // =====================================================================
    // Oynatma
    // =====================================================================

    private fun setTitleTexts(top: String, title: String, sub: String) {
        tvTop.text = top
        tvTitle.text = title
        tvSub.text = sub
    }

    private fun playChannel(ch: ChannelItem, remember: Boolean = true, forceHls: Boolean = false) {
        active = ch
        triedHls = forceHls
        setTitleTexts(ch.name, "Canlı: ${ch.name}", listOf(ch.group, "Bağlanıyor…").filter { it.isNotEmpty() }.joinToString("  •  "))
        updateFavButton()
        tvQuality.visibility = View.GONE
        tvAudio.visibility = View.GONE
        adapter.setActive(ch.url)
        if (remember) { repo.lastChannelUrl = ch.url; repo.pushHistory(ch.url) }

        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(ch.userAgent ?: SourceRepository.USER_AGENT)
            .setAllowCrossProtocolRedirects(true) // IPTV sunucuları sık sık http<->https yönlendirir
            .setConnectTimeoutMs(15000)
            .setReadTimeoutMs(20000)
        ch.referrer?.let { http.setDefaultRequestProperties(mapOf("Referer" to it)) }

        val builder = MediaItem.Builder().setUri(Uri.parse(ch.url))
        val lower = ch.url.lowercase()
        when {
            forceHls || lower.contains(".m3u8") || lower.contains("type=m3u8") || lower.contains("output=m3u8") ->
                builder.setMimeType(MimeTypes.APPLICATION_M3U8)
            lower.contains(".mpd") -> builder.setMimeType(MimeTypes.APPLICATION_MPD)
        }
        // IPTV TS yayınlarında anahtar kare/erişim birimi tespiti ve uzantısız/bozuk başlıklı dosyalarda ileri sarma
        val extractors = DefaultExtractorsFactory()
            .setTsExtractorFlags(DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS)
            .setConstantBitrateSeekingEnabled(true)
        val source = DefaultMediaSourceFactory(DefaultDataSource.Factory(this, http), extractors).createMediaSource(builder.build())

        qualityHeights = emptyList()
        applyQuality(repo.maxQuality)
        player.setMediaSource(source)
        player.prepare()
        player.playWhenReady = true
    }

    private fun zap(step: Int) {
        if (visible.isEmpty()) return
        val idx = adapter.indexOf(active?.url)
        val next = ((if (idx < 0) 0 else idx + step) % visible.size + visible.size) % visible.size
        playChannel(visible[next])
        rvChannels.scrollToPosition(next)
        showHud()
    }

    private fun applyQuality(height: Int) {
        selectedHeight = height
        val b = player.trackSelectionParameters.buildUpon()
        if (height == 0) b.clearVideoSizeConstraints() else b.setMaxVideoSize(Int.MAX_VALUE, height)
        player.trackSelectionParameters = b.build()
        rebuildQualityChips()
    }

    private fun qualityLabel(h: Int) = when {
        h >= 2160 -> "4K"
        h > 0 -> "${h}p"
        else -> "Otomatik"
    }

    private fun rebuildQualityChips() {
        qualityChips.removeAllViews()
        val options = listOf(0) + qualityHeights
        options.forEach { h ->
            val chip = UiKit.pill(this, qualityLabel(h)) { applyQuality(h) }
            chip.isSelected = h == selectedHeight
            qualityChips.add(chip, startDp = 8)
        }
    }

    private fun updateBadges() {
        val v = player.videoFormat
        if (v != null && v.height > 0) {
            val hdr = v.colorInfo?.colorTransfer.let { it == C.COLOR_TRANSFER_ST2084 || it == C.COLOR_TRANSFER_HLG }
            tvQuality.text = qualityLabel(v.height) + if (hdr) " HDR" else ""
            tvQuality.visibility = View.VISIBLE
        }
        val a = player.audioFormat
        if (a != null && a.channelCount > 0) {
            tvAudio.text = when (a.channelCount) { 1 -> "Mono"; 2 -> "Stereo"; 6 -> "5.1"; 8 -> "7.1"; else -> "${a.channelCount}ch" }
            tvAudio.visibility = View.VISIBLE
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(state: Int) {
            val ch = active ?: return
            val st = when (state) {
                Player.STATE_BUFFERING -> "Yükleniyor…"
                Player.STATE_READY -> { updateBadges(); if (player.isCurrentMediaItemLive) "Canlı yayın" else "Oynatılıyor" }
                Player.STATE_ENDED -> "Yayın bitti"
                else -> return
            }
            tvSub.text = listOf(ch.group, st).filter { it.isNotEmpty() }.joinToString("  •  ")
        }

        override fun onTracksChanged(tracks: Tracks) {
            qualityHeights = tracks.groups
                .filter { it.type == C.TRACK_TYPE_VIDEO }
                .flatMap { g -> (0 until g.length).map { g.getTrackFormat(it).height } }
                .filter { it > 0 }.distinct().sortedDescending()
            rebuildQualityChips()
            updateBadges()
        }

        override fun onPlayerError(error: PlaybackException) {
            if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                player.seekToDefaultPosition(); player.prepare(); return
            }
            // Uzantısı olmayan HLS adresleri (ör. .../index?token=) düz dosya sanılıp "biçim desteklenmiyor" verir: bir kez HLS olarak dene
            val ch = active
            if (ch != null && !triedHls && error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED) {
                playChannel(ch, remember = false, forceHls = true); return
            }
            val reason = when (error.errorCode) {
                PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
                PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES -> "Cihaz bu görüntü biçimini çözemiyor (ör. HEVC/4K)"
                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> "Sunucu yayını reddetti (HTTP hatası)"
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "Bağlantı kurulamadı"
                PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
                PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED -> "Yayın biçimi desteklenmiyor"
                PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED -> "HTTP yayına izin verilmedi"
                else -> error.errorCodeName
            }
            tvSub.text = "Yayın açılamadı: $reason"
            showHud()
        }
    }

    // =====================================================================
    // Kontroller
    // =====================================================================

    private fun setupControls() {
        findViewById<TextView>(R.id.btnSkipBack).setOnClickListener {
            player.seekTo((player.currentPosition - repo.skipSeconds * 1000L).coerceAtLeast(0L))
        }
        findViewById<TextView>(R.id.btnSkipFwd).setOnClickListener {
            player.seekTo(player.currentPosition + repo.skipSeconds * 1000L)
        }
        updateSkipLabels()

        findViewById<TextView>(R.id.btnMuteToggle).setOnClickListener {
            val muted = player.volume == 0f
            player.volume = if (muted) 1f else 0f
            (it as TextView).text = if (muted) "Sesi Kapat" else "Sesi Aç"
            it.setCompoundDrawablesRelativeWithIntrinsicBounds(if (muted) R.drawable.ic_volume else R.drawable.ic_mute, 0, 0, 0)
        }

        findViewById<TextView>(R.id.btnFav).setOnClickListener {
            val ch = active ?: return@setOnClickListener
            ch.isFavorite = !ch.isFavorite
            repo.favorites = if (ch.isFavorite) repo.favorites + ch.url else repo.favorites - ch.url
            updateFavButton()
            if (currentGroup == GROUP_FAV) applyGroup(GROUP_FAV) else adapter.notifyDataSetChanged()
        }

        findViewById<TextView>(R.id.btnRecordNow).setOnClickListener { toggleRecording() }
        findViewById<TextView>(R.id.btnScheduleRec).setOnClickListener { showScheduleForm() }
        findViewById<TextView>(R.id.btnBackupAll).setOnClickListener { createBackup.launch("omega_yedek.json") }
        findViewById<TextView>(R.id.btnPipMode).setOnClickListener { enterPipNow() }
        findViewById<TextView>(R.id.btnFullscreen).setOnClickListener { hideHud() }

        findViewById<TextView>(R.id.tabLive).setOnClickListener { closeOverlay(); focusActiveCard() }
        findViewById<TextView>(R.id.tabGuide).setOnClickListener { showGuidePanel() }
        findViewById<TextView>(R.id.tabRecordings).setOnClickListener { showRecordingsPanel() }
        findViewById<TextView>(R.id.tabAddSource).setOnClickListener { showSourcePanel() }
        findViewById<TextView>(R.id.tabMobile).setOnClickListener { showMobilePanel() }
        findViewById<TextView>(R.id.tabSettings).setOnClickListener { showSettingsPanel() }
    }

    private fun updateFavButton() {
        val fav = active?.isFavorite == true
        findViewById<TextView>(R.id.btnFav).apply {
            text = if (fav) "Favorilerde" else "Favori Ekle"
            setCompoundDrawablesRelativeWithIntrinsicBounds(if (fav) R.drawable.ic_fav_on else R.drawable.ic_fav, 0, 0, 0)
        }
    }

    private fun updateSkipLabels() {
        val s = repo.skipSeconds
        findViewById<TextView>(R.id.btnSkipBack).text = "${s}sn Geri"
        findViewById<TextView>(R.id.btnSkipFwd).text = "${s}sn İleri"
    }

    private fun updateRecordButton() {
        findViewById<TextView>(R.id.btnRecordNow).apply {
            val rec = recorder.isRecording
            text = if (rec) "Kaydı Durdur" else "Kayıt Başlat"
            setCompoundDrawablesRelativeWithIntrinsicBounds(if (rec) R.drawable.ic_stop else R.drawable.ic_record, 0, 0, 0)
        }
    }

    private fun toggleRecording() {
        if (recorder.isRecording) { recorder.stop(); updateRecordButton(); return }
        val ch = active ?: return toast("Önce bir kanal açın")
        startRecording(ch)
    }

    private fun startRecording(ch: ChannelItem, durationMin: Int = 0) {
        if (recorder.isRecording) return toast("Zaten bir kayıt sürüyor")
        toast("Kayıt başladı: ${ch.name}")
        recorder.start(ch) { file, err ->
            ui.post {
                updateRecordButton()
                if (file != null) toast("Kaydedildi: ${file.name} (${file.length() / 1_048_576} MB)", long = true)
                else toast("Kayıt başarısız: $err", long = true)
            }
        }
        updateRecordButton()
        if (durationMin > 0) ui.postDelayed({ recorder.stop() }, durationMin * 60_000L)
    }

    // =====================================================================
    // Paneller (forumdaki tvOS ekranlarına göre)
    // =====================================================================

    private fun selectTab(id: Int) = tabs.forEach { it.isSelected = it.id == id }

    private fun showOverlay(content: View, tabId: Int, focus: View? = null) {
        ui.removeCallbacks(hideHudRunnable)
        overlay.removeAllViews()
        // Küçük/yatay telefon ekranında panel sığmazsa alttaki düğmeler (Kaydet vb.) kaybolmasın: kaydırılabilir
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            addView(content, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        overlay.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        overlay.visibility = View.VISIBLE
        // Panel açıkken alttaki canlı TV paneli gizlenir (arkadan yazı karışmasın)
        topHud.visibility = View.GONE
        bottomHud.visibility = View.GONE
        hudVisible = false
        selectTab(tabId)
        (focus ?: content).post { (focus ?: content.focusSearch(View.FOCUS_DOWN))?.requestFocus() }
    }

    private fun closeOverlay() {
        if (overlay.visibility != View.VISIBLE) return
        overlay.visibility = View.GONE
        overlay.removeAllViews()
        sourceNameInput = null
        selectTab(R.id.tabLive)
        showHud()
    }

    private fun panelHeader(panel: LinearLayout, title: String) {
        val row = UiKit.hbox(this)
        row.add(UiKit.space(this, w = 40))
        row.add(UiKit.label(this, title, 22f, bold = true).apply { gravity = Gravity.CENTER }, weight = 1f)
        row.add(UiKit.pill(this, "", R.drawable.ic_close) { closeOverlay() }.apply {
            setPadding(dp(8), 0, dp(0), 0); compoundDrawablePadding = 0
        }, widthDp = 40)
        panel.add(row)
    }

    // ---- Kaynak & Playlist Ekle ----
    private fun showSourcePanel(tab: Int = 0) {
        val panel = UiKit.panel(this, 640)
        panelHeader(panel, "Kaynak & Playlist Ekle")

        val tabNames = listOf("M3U / JSON URL", "Xtream Codes", "Cihazdan Dosya Yükle", "Ham Kod")
        val tabRow = UiKit.hbox(this)
        tabNames.forEachIndexed { i, n ->
            tabRow.add(UiKit.pill(this, n) { showSourcePanel(i) }.apply { isSelected = i == tab }, startDp = if (i == 0) 0 else 8)
        }
        panel.add(UiKit.hscroll(this, tabRow), topDp = 18)

        val name = UiKit.input(this, "Oynatma listesi için bir ad girin (Örn: Şanlı Playlist)")
        sourceNameInput = name
        panel.add(UiKit.label(this, "Playlist Adı", 15f, alpha = .85f), topDp = 18)
        panel.add(name, topDp = 6)

        var onSave: () -> Unit = {}
        var lastInput: EditText? = null
        when (tab) {
            0 -> {
                val url = UiKit.input(this, "http://example.com/playlist.m3u", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
                panel.add(UiKit.label(this, "M3U / M3U8 / JSON URL", 15f, alpha = .85f), topDp = 14)
                panel.add(url, topDp = 6)
                lastInput = url
                onSave = {
                    val u = url.text.toString().trim()
                    if (u.isEmpty()) toast("Liste adresini girin") else {
                        val full = SourceRepository.normalizeHost(u)
                        tryAddSource(Source("url", name.text.toString().trim().ifEmpty { Uri.parse(full).host ?: "Liste" }, url = full))
                    }
                }
            }
            1 -> {
                val host = UiKit.input(this, "http://sunucu.com:8080", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
                val user = UiKit.input(this, "Kullanıcı adı")
                val pass = UiKit.input(this, "Şifre", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
                panel.add(UiKit.label(this, "Xtream Sunucu Adresi", 15f, alpha = .85f), topDp = 14)
                panel.add(host, topDp = 6)
                val row = UiKit.hbox(this)
                row.add(user, weight = 1f)
                row.add(pass, weight = 1f, startDp = 10)
                panel.add(row, topDp = 10)
                lastInput = pass
                onSave = {
                    val h = host.text.toString().trim(); val u = user.text.toString().trim(); val p = pass.text.toString().trim()
                    if (h.isEmpty() || u.isEmpty() || p.isEmpty()) toast("Sunucu, kullanıcı adı ve şifreyi girin") else {
                        val full = SourceRepository.normalizeHost(h)
                        tryAddSource(Source("xtream", name.text.toString().trim().ifEmpty { "${Uri.parse(full).host} ($u)" }, url = full, user = u, pass = p))
                    }
                }
            }
            2 -> {
                onSave = { pickPlaylist.launch(arrayOf("*/*")) }
            }
            3 -> {
                val code = UiKit.input(this, "#EXTM3U\n#EXTINF:-1,Kanal\nhttp://…", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE).apply {
                    minLines = 4; maxLines = 6; gravity = Gravity.TOP
                }
                panel.add(UiKit.label(this, "#EXTM3U veya JSON içeriğini yapıştırın", 15f, alpha = .85f), topDp = 14)
                panel.add(code, topDp = 6)
                onSave = {
                    val t = code.text.toString()
                    if (t.isBlank()) toast("İçerik boş") else addTextSource(name.text.toString().trim().ifEmpty { "Yapıştırılan liste" }, t)
                }
            }
        }

        if (tab == 2) {
            val drop = TextView(this).apply {
                text = "Dosya Seç (.m3u, .m3u8, .json, .txt)"
                setTextColor(Color.parseColor("#D9FFFFFF"))
                textSize = 15f
                gravity = Gravity.CENTER
                setBackgroundResource(R.drawable.bg_dashed)
                setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.ic_folder, 0)
                compoundDrawablePadding = dp(10)
                setPadding(dp(16), 0, dp(16), 0)
                isFocusable = true; isClickable = true
                setOnClickListener { pickPlaylist.launch(arrayOf("*/*")) }
            }
            panel.add(drop, topDp = 16, heightDp = 120)
        }

        // Klavyedeki "Bitti/Git" tuşu da kaydeder (düğme klavyenin altında kalsa bile)
        lastInput?.apply {
            imeOptions = imeOptions or EditorInfo.IME_ACTION_DONE
            setOnEditorActionListener { _, id, ev ->
                val enter = ev?.keyCode == KeyEvent.KEYCODE_ENTER && ev.action == KeyEvent.ACTION_DOWN
                if (id == EditorInfo.IME_ACTION_DONE || id == EditorInfo.IME_ACTION_GO || enter) { hideKeyboard(this); onSave(); true } else false
            }
        }

        val buttons = UiKit.hbox(this)
        val save = UiKit.primaryButton(this, if (tab == 2) "Dosya Seç ve Kaydet" else "Listeyi Yükle ve Kaydet") { onSave() }
        buttons.add(save, weight = 2f, heightDp = 50)
        buttons.add(UiKit.pill(this, "Vazgeç") { closeOverlay() }.apply { textSize = 17f }, weight = 1f, startDp = 12, heightDp = 50)
        panel.add(buttons, topDp = 20)

        showOverlay(FrameLayout(this).apply { addView(panel) }, R.id.tabAddSource, if (tab == 2) save else name)
    }

    // ---- Rehber (kategoriler) ----
    private fun showGuidePanel() {
        if (allChannels.isEmpty()) return toast("Önce bir kaynak ekleyin")
        val panel = UiKit.panel(this, 820, 470)
        panelHeader(panel, "Rehber")
        val groups = listOf(GROUP_ALL to allChannels.size, GROUP_FAV to allChannels.count { it.isFavorite }) +
            allChannels.filter { it.group.isNotEmpty() }.groupingBy { it.group }.eachCount().toList()
        val grid = UiKit.vbox(this)
        var focus: View? = null
        groups.chunked(3).forEach { rowItems ->
            val row = UiKit.hbox(this)
            rowItems.forEachIndexed { i, (g, n) ->
                val p = UiKit.pill(this, "$g  ($n)") {
                    applyGroup(g); closeOverlay(); focusActiveCard()
                }.apply { isSelected = g == currentGroup; ellipsize = android.text.TextUtils.TruncateAt.END }
                if (g == currentGroup) focus = p
                row.add(p, weight = 1f, startDp = if (i == 0) 0 else 10, heightDp = 44)
            }
            repeat(3 - rowItems.size) { row.add(UiKit.space(this), weight = 1f, startDp = 10) }
            grid.add(row, topDp = 10)
        }
        panel.add(ScrollView(this).apply { addView(grid); isVerticalScrollBarEnabled = false }, topDp = 10, heightDp = 0, weight = 1f)
        showOverlay(FrameLayout(this).apply { addView(panel) }, R.id.tabGuide, focus)
    }

    // ---- Kayıtlarım ----
    private fun showRecordingsPanel() {
        val root = UiKit.vbox(this).apply {
            setPadding(dp(48), dp(56), dp(48), dp(24))
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        val close = UiKit.pill(this, "Kapat", R.drawable.ic_close) { closeOverlay() }
        val head = UiKit.hbox(this)
        head.add(UiKit.label(this, "Planlanan Kayıtlar", 22f, bold = true), weight = 1f)
        head.add(close)
        root.add(head)

        val planned = UiKit.hbox(this)
        val newCard = card(widthDp = 250) {
            it.add(UiKit.label(this, "+  Yeni Zamanlı Kayıt", 18f).apply { gravity = Gravity.CENTER }, topDp = 30)
        }.apply { setOnClickListener { showScheduleForm() } }
        planned.add(newCard)
        if (recorder.isRecording) {
            planned.add(card(widthDp = 300) {
                it.add(UiKit.label(this, recorder.currentFile?.nameWithoutExtension ?: "Kayıt", 16f, bold = true))
                it.add(dotLabel("Şu an kaydediliyor"), topDp = 8)
                it.add(UiKit.label(this, "Durdurmak için dokunun", 13f, alpha = .7f), topDp = 6)
            }.apply { setOnClickListener { recorder.stop(); updateRecordButton(); showRecordingsPanel() } }, startDp = 14)
        }
        val fmt = SimpleDateFormat("dd.MM HH:mm", Locale.getDefault())
        scheduled.forEach { s ->
            planned.add(card(widthDp = 300) {
                it.add(UiKit.label(this, s.channel.name, 16f, bold = true).apply { isSingleLine = true })
                it.add(UiKit.label(this, "${fmt.format(Date(s.at))}  •  ${s.minutes} dk", 14f, alpha = .8f), topDp = 4)
                it.add(dotLabel("Zamanlandı  (iptal için dokunun)"), topDp = 8)
            }.apply {
                setOnClickListener { ui.removeCallbacks(s.runnable); scheduled.remove(s); toast("Planlı kayıt iptal edildi"); showRecordingsPanel() }
            }, startDp = 14)
        }
        root.add(UiKit.hscroll(this, planned), topDp = 14)

        root.add(UiKit.label(this, "Kaydedilen Yayınlar", 22f, bold = true), topDp = 28)
        val files = recorder.list()
        val rec = UiKit.hbox(this)
        if (files.isEmpty()) rec.add(UiKit.label(this, "Henüz kayıt yok. Canlı yayında Kayıt Başlat düğmesini kullanın.", 15f, alpha = .7f))
        files.forEach { f ->
            val c = card(widthDp = 320, focusable = false) {
                it.add(UiKit.label(this, f.nameWithoutExtension, 17f, bold = true).apply { isSingleLine = true; ellipsize = android.text.TextUtils.TruncateAt.END })
                it.add(UiKit.label(this, "Boyut: ${"%.1f".format(f.length() / 1_048_576.0)} MB  •  ${fmt.format(Date(f.lastModified()))}", 13f, alpha = .8f), topDp = 4)
                val actions = UiKit.hbox(this)
                actions.add(UiKit.pill(this, "İzle", R.drawable.ic_play) {
                    closeOverlay(); playChannel(ChannelItem(f.nameWithoutExtension, Uri.fromFile(f).toString(), "Kayıt"), remember = false); hideHud()
                })
                actions.add(UiKit.pill(this, "Sil", R.drawable.ic_delete) { f.delete(); toast("Kayıt silindi"); showRecordingsPanel() }, startDp = 8)
                it.add(actions, topDp = 14)
            }
            rec.add(c, startDp = if (rec.childCount == 0) 0 else 14)
        }
        root.add(UiKit.hscroll(this, rec), topDp = 14)
        root.add(UiKit.label(this, "Kayıt klasörü: ${recorder.dir().absolutePath}", 12f, alpha = .55f), topDp = 18)
        showOverlay(root, R.id.tabRecordings, newCard)
    }

    private fun card(widthDp: Int, focusable: Boolean = true, build: (LinearLayout) -> Unit): LinearLayout =
        UiKit.vbox(this, dp(16)).apply {
            setBackgroundResource(R.drawable.bg_card_panel)
            isFocusable = focusable; isClickable = focusable
            layoutParams = LinearLayout.LayoutParams(dp(widthDp), dp(130))
            build(this)
        }

    private fun dotLabel(text: String) = UiKit.label(this, text, 13f).apply {
        setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.dot_red, 0, 0, 0)
        compoundDrawablePadding = dp(6)
    }

    private fun showScheduleForm() {
        val ch = active ?: return toast("Önce kaydedilecek kanalı açın")
        val panel = UiKit.panel(this, 560)
        panelHeader(panel, "Zamanlı Kayıt")
        panel.add(UiKit.label(this, "Kanal: ${ch.name}", 16f), topDp = 14)
        val now = Calendar.getInstance().apply { add(Calendar.MINUTE, 5) }
        val start = UiKit.input(this, "Başlangıç (SS:dd)").apply { setText(SimpleDateFormat("HH:mm", Locale.getDefault()).format(now.time)) }
        val dur = UiKit.input(this, "Süre (dakika)", InputType.TYPE_CLASS_NUMBER).apply { setText("60") }
        val row = UiKit.hbox(this)
        row.add(UiKit.vbox(this).apply {
            add(UiKit.label(this@MainActivity, "Başlangıç saati", 14f, alpha = .85f)); add(start, topDp = 6)
        }, weight = 1f)
        row.add(UiKit.vbox(this).apply {
            add(UiKit.label(this@MainActivity, "Süre (dakika)", 14f, alpha = .85f)); add(dur, topDp = 6)
        }, weight = 1f, startDp = 12)
        panel.add(row, topDp = 14)
        panel.add(UiKit.label(this, "Not: Kayıt için uygulama açık veya küçük pencerede kalmalıdır.", 13f, alpha = .65f), topDp = 12)
        val buttons = UiKit.hbox(this)
        buttons.add(UiKit.primaryButton(this, "Kaydı Planla") {
            val parts = start.text.toString().split(":")
            val hh = parts.getOrNull(0)?.trim()?.toIntOrNull()
            val mm = parts.getOrNull(1)?.trim()?.toIntOrNull()
            val minutes = dur.text.toString().toIntOrNull()?.coerceIn(1, 600) ?: 60
            if (hh == null || mm == null || hh !in 0..23 || mm !in 0..59) return@primaryButton toast("Saat SS:dd biçiminde olmalı")
            val at = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, hh); set(Calendar.MINUTE, mm); set(Calendar.SECOND, 0)
                if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_MONTH, 1)
            }.timeInMillis
            lateinit var s: Scheduled
            val r = Runnable { scheduled.remove(s); startRecording(ch, minutes) }
            s = Scheduled(ch, at, minutes, r)
            scheduled += s
            ui.postDelayed(r, at - System.currentTimeMillis())
            toast("Zamanlı kayıt planlandı: ${ch.name} ${start.text}")
            showRecordingsPanel()
        }, weight = 2f, heightDp = 50)
        buttons.add(UiKit.pill(this, "Vazgeç") { closeOverlay() }.apply { textSize = 17f }, weight = 1f, startDp = 12, heightDp = 50)
        panel.add(buttons, topDp = 18)
        showOverlay(FrameLayout(this).apply { addView(panel) }, R.id.tabRecordings, start)
    }

    // ---- Ayarlar ----
    private fun showSettingsPanel(section: Int = 0) {
        val panel = UiKit.panel(this, 900, 470).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, 0, 0) }
        val menu = UiKit.vbox(this, dp(22)).apply { setBackgroundColor(Color.parseColor("#33000000")) }
        val sections = listOf("Oynatıcı & Atlama", "Görüntü Kalitesi", "Kayıt & Zamanlayıcı", "Yedekleme & Favoriler", "Kaynaklar")
        var focus: View? = null
        sections.forEachIndexed { i, n ->
            val p = UiKit.pill(this, n) { showSettingsPanel(i) }.apply { isSelected = i == section; gravity = Gravity.CENTER_VERTICAL or Gravity.START }
            if (i == section) focus = p
            menu.add(p, topDp = if (i == 0) 40 else 10, widthDp = 226, heightDp = 46)
        }
        panel.add(menu, widthDp = 270)
        menu.layoutParams = menu.layoutParams.apply { height = ViewGroup.LayoutParams.MATCH_PARENT }

        val content = UiKit.vbox(this, dp(30))
        val head = UiKit.hbox(this)
        head.add(UiKit.label(this, "Ayarlar", 22f, bold = true).apply {
            setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_settings, 0, 0, 0); compoundDrawablePadding = dp(10)
        }, weight = 1f)
        head.add(UiKit.pill(this, "Kapat", R.drawable.ic_close) { closeOverlay() })
        content.add(head)

        when (section) {
            0 -> {
                val opts = listOf(15, 30, 60)
                val idx = opts.indexOf(repo.skipSeconds).coerceAtLeast(0)
                val row = UiKit.hbox(this)
                row.add(UiKit.label(this, "İleri / Geri Atlama Süresi", 17f), weight = 1f)
                row.add(UiKit.pill(this, "", R.drawable.ic_chevron_left) { repo.skipSeconds = opts[(idx + 2) % 3]; updateSkipLabels(); showSettingsPanel(0) })
                row.add(UiKit.label(this, "${repo.skipSeconds} Saniye", 17f).apply { gravity = Gravity.CENTER }, widthDp = 110)
                row.add(UiKit.pill(this, "", R.drawable.ic_chevron_right) { repo.skipSeconds = opts[(idx + 1) % 3]; updateSkipLabels(); showSettingsPanel(0) })
                content.add(row, topDp = 30)
                content.add(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                    progressDrawable = getDrawable(R.drawable.bg_progress); max = 2; progress = idx
                }, topDp = 14, heightDp = 4)
                content.add(UiKit.label(this, "Kumanda: yön tuşu yukarı/aşağı kanal değiştirir, OK paneli açar, Geri paneli gizler.", 14f, alpha = .65f), topDp = 30)
            }
            1 -> {
                content.add(UiKit.label(this, "Varsayılan Görüntü Kalitesi", 17f), topDp = 30)
                val row = UiKit.hbox(this)
                listOf(0, 2160, 1080, 720, 480).forEachIndexed { i, h ->
                    row.add(UiKit.pill(this, qualityLabel(h)) { repo.maxQuality = h; applyQuality(h); showSettingsPanel(1) }
                        .apply { isSelected = repo.maxQuality == h }, startDp = if (i == 0) 0 else 8)
                }
                content.add(row, topDp = 12)
                content.add(UiKit.label(this, "Seçilen değer en yüksek çözünürlüktür; yayında yoksa en yakın alt kalite oynatılır.", 14f, alpha = .65f), topDp = 18)
            }
            2 -> {
                content.add(UiKit.label(this, "Kayıt Klasörü", 17f), topDp = 30)
                content.add(UiKit.label(this, recorder.dir().absolutePath, 14f, alpha = .75f), topDp = 6)
                content.add(UiKit.label(this, "Kayıtlı yayın: ${recorder.list().size}   •   Planlı kayıt: ${scheduled.size}", 15f), topDp = 18)
                content.add(UiKit.label(this, "HLS (m3u8) ve TS yayınlar kaydedilebilir. Şifreli (DRM/AES) yayınlar kaydedilemez.", 14f, alpha = .65f), topDp = 18)
                content.add(UiKit.pill(this, "Kayıtlarımı Aç", R.drawable.ic_library) { showRecordingsPanel() }, topDp = 18)
            }
            3 -> {
                content.add(UiKit.label(this, "Yerel Yedekleme (M3U Kaynakları, Favoriler, Ayarlar)", 17f), topDp = 30)
                val row = UiKit.hbox(this)
                row.add(UiKit.pill(this, "Şimdi Yedekle") { createBackup.launch("omega_yedek.json") }, weight = 1f, heightDp = 48)
                row.add(UiKit.pill(this, "Geri Yükle") { restoreBackup.launch(arrayOf("application/json", "text/*", "*/*")) }, weight = 1f, startDp = 12, heightDp = 48)
                content.add(row, topDp = 14)
                content.add(UiKit.label(this, "Favori kanal sayısı: ${repo.favorites.size}", 15f), topDp = 24)
                content.add(UiKit.pill(this, "Favorileri Temizle", R.drawable.ic_delete) {
                    repo.favorites = emptySet(); allChannels.forEach { it.isFavorite = false }
                    updateFavButton(); applyGroup(if (currentGroup == GROUP_FAV) GROUP_ALL else currentGroup); showSettingsPanel(3)
                }, topDp = 10)
            }
            4 -> {
                val list = repo.sources
                if (list.isEmpty()) content.add(UiKit.label(this, "Kayıtlı kaynak yok.", 15f, alpha = .7f), topDp = 30)
                val box = UiKit.vbox(this)
                list.forEachIndexed { i, s ->
                    val row = UiKit.hbox(this)
                    val type = when (s.type) { "xtream" -> "Xtream"; "url" -> "M3U URL"; else -> "Dosya" }
                    row.add(UiKit.label(this, "${s.name}   ·   $type", 16f).apply { isSingleLine = true; ellipsize = android.text.TextUtils.TruncateAt.END }, weight = 1f)
                    row.add(UiKit.pill(this, "Sil", R.drawable.ic_delete) {
                        if (s.type == "file") File(s.url).delete()
                        repo.removeSource(i); toast("Kaynak silindi"); showSettingsPanel(4); reloadAll()
                    })
                    box.add(row, topDp = 10)
                }
                content.add(ScrollView(this).apply { addView(box) }, topDp = 16, heightDp = 190)
                val row = UiKit.hbox(this)
                row.add(UiKit.pill(this, "Kaynak Ekle", R.drawable.ic_add) { showSourcePanel() })
                row.add(UiKit.pill(this, "Listeleri Yenile", R.drawable.ic_refresh) { closeOverlay(); reloadAll() }, startDp = 10)
                content.add(row, topDp = 14)
            }
        }
        panel.add(content, weight = 1f)
        showOverlay(FrameLayout(this).apply { addView(panel) }, R.id.tabSettings, focus)
    }

    // ---- TV <-> Mobil Eşleştirme ----
    private fun showMobilePanel() {
        val root = UiKit.vbox(this).apply {
            setPadding(dp(48), dp(40), dp(48), dp(24))
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        val head = UiKit.hbox(this)
        head.add(UiKit.label(this, "TV  ↔  Mobil Eşleştirme & Senkronizasyon", 24f, bold = true).apply { gravity = Gravity.CENTER }, weight = 1f)
        val close = UiKit.pill(this, "Kapat", R.drawable.ic_close) { closeOverlay() }
        head.add(close)
        root.add(head)

        val body = UiKit.hbox(this).apply { gravity = Gravity.TOP }

        // Sol: QR kod
        val src = repo.sources.firstOrNull { it.type == "url" || it.type == "xtream" }
        val qrText = when {
            src?.type == "url" -> src.url
            src?.type == "xtream" -> "${src.url}/get.php?username=${Uri.encode(src.user)}&password=${Uri.encode(src.pass)}&type=m3u_plus&output=ts"
            active != null -> active!!.url
            else -> null
        }
        val left = UiKit.vbox(this, dp(24)).apply { setBackgroundResource(R.drawable.bg_overlay_panel); gravity = Gravity.CENTER_HORIZONTAL }
        left.add(UiKit.label(this, "Mobil Cihaz Eşleştirme", 18f, bold = true).apply { gravity = Gravity.CENTER })
        if (qrText != null) {
            val qr = ImageView(this).apply {
                setImageBitmap(generateQrBitmap(qrText, 360)); setBackgroundResource(R.drawable.bg_qr); setPadding(dp(12), dp(12), dp(12), dp(12))
            }
            left.add(qr, topDp = 14, widthDp = 170, heightDp = 170)
            val code = "OMG-" + (Math.abs(qrText.hashCode()) % 9000 + 1000)
            left.add(UiKit.label(this, code, 30f, bold = true).apply { gravity = Gravity.CENTER }, topDp = 12)
            left.add(UiKit.label(this, "Telefonunuzla QR kodu taratın.\nListe adresi telefona aktarılır; oradaki uygulamada Kaynak Ekle > M3U URL ile açın.", 13f, alpha = .8f)
                .apply { gravity = Gravity.CENTER }, topDp = 6)
        } else {
            left.add(UiKit.label(this, "Paylaşılacak kaynak yok. Önce bir M3U veya Xtream kaynağı ekleyin.", 15f, alpha = .8f).apply { gravity = Gravity.CENTER }, topDp = 30)
        }
        body.add(left, weight = 1f)

        // Sağ: kaldığın yerden devam + eşzamanlı veriler
        val right = UiKit.vbox(this, dp(24)).apply { setBackgroundResource(R.drawable.bg_overlay_panel) }
        right.add(UiKit.label(this, "Senkronizasyon & Kaldığın Yerden Devam Et", 18f, bold = true))
        right.add(UiKit.label(this, "Kaldığın Yerden Devam Et", 14f, alpha = .75f), topDp = 6)
        val recent = repo.history.mapNotNull { u -> allChannels.firstOrNull { it.url == u } }.take(3)
        if (recent.isEmpty()) right.add(UiKit.label(this, "Henüz izleme geçmişi yok.", 14f, alpha = .6f), topDp = 8)
        recent.forEach { ch ->
            val row = UiKit.hbox(this).apply {
                setBackgroundResource(R.drawable.bg_card_panel); setPadding(dp(10), dp(8), dp(14), dp(8))
                isFocusable = true; isClickable = true
                setOnClickListener { closeOverlay(); playChannel(ch); hideHud() }
            }
            val logoBox = FrameLayout(this).apply { setBackgroundColor(Color.parseColor("#33000000")) }
            val iv = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
            val fb = UiKit.label(this, ch.name.take(10), 12f, bold = true).apply { gravity = Gravity.CENTER }
            logoBox.addView(iv, FrameLayout.LayoutParams(-1, -1)); logoBox.addView(fb, FrameLayout.LayoutParams(-1, -1))
            LogoLoader.load(ch.logo, iv, fb)
            row.add(logoBox, widthDp = 96, heightDp = 54)
            val info = UiKit.vbox(this)
            info.add(UiKit.label(this, ch.group.ifEmpty { "Canlı" }, 12f, alpha = .7f))
            info.add(UiKit.label(this, ch.name, 16f, bold = true).apply { isSingleLine = true })
            row.add(info, weight = 1f, startDp = 12)
            right.add(row, topDp = 8)
        }
        right.add(UiKit.label(this, "Eşzamanlı Veriler", 15f, bold = true), topDp = 16)
        val chips = UiKit.hbox(this)
        listOf("Favoriler (${repo.favorites.size})", "Kayıtlarım (${recorder.list().size})", "M3U Listeleri (${repo.sources.size})").forEachIndexed { i, t ->
            chips.add(UiKit.label(this, t, 13f).apply {
                setBackgroundResource(R.drawable.bg_tabbar); setPadding(dp(10), dp(8), dp(12), dp(8))
                setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_check, 0, 0, 0); compoundDrawablePadding = dp(6)
            }, startDp = if (i == 0) 0 else 8)
        }
        right.add(chips, topDp = 8)
        body.add(right, weight = 1.3f, startDp = 20)

        root.add(body, topDp = 20)
        showOverlay(root, R.id.tabMobile, close)
    }

    private fun generateQrBitmap(text: String, size: Int): Bitmap {
        val bits = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
        val pixels = IntArray(size * size) { i -> if (bits[i % size, i / size]) Color.BLACK else Color.WHITE }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.RGB_565)
    }

    // =====================================================================
    // HUD ve kumanda
    // =====================================================================

    private fun showHud(autoHide: Boolean = true) {
        if (isInPip()) return
        hudVisible = true
        topHud.visibility = View.VISIBLE
        bottomHud.visibility = View.VISIBLE
        if (autoHide) scheduleHideHud() else ui.removeCallbacks(hideHudRunnable)
    }

    private fun scheduleHideHud() {
        ui.removeCallbacks(hideHudRunnable)
        if (allChannels.isNotEmpty() && overlay.visibility != View.VISIBLE) ui.postDelayed(hideHudRunnable, 8000)
    }

    private fun hideHud() {
        if (allChannels.isEmpty() || overlay.visibility == View.VISIBLE) return
        hudVisible = false
        topHud.visibility = View.GONE
        bottomHud.visibility = View.GONE
    }

    private fun focusActiveCard() {
        showHud()
        val idx = adapter.indexOf(active?.url).coerceAtLeast(0)
        rvChannels.scrollToPosition(idx)
        rvChannels.post { rvChannels.findViewHolderForAdapterPosition(idx)?.itemView?.requestFocus() }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && overlay.visibility != View.VISIBLE) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_CHANNEL_UP -> { zap(1); return true }
                KeyEvent.KEYCODE_CHANNEL_DOWN -> { zap(-1); return true }
            }
            if (!hudVisible) {
                when (event.keyCode) {
                    KeyEvent.KEYCODE_DPAD_UP -> { zap(-1); return true }
                    KeyEvent.KEYCODE_DPAD_DOWN -> { zap(1); return true }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_LEFT,
                    KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MENU -> { focusActiveCard(); return true }
                }
            } else scheduleHideHud()
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.action == MotionEvent.ACTION_DOWN && overlay.visibility != View.VISIBLE) {
            if (!hudVisible) { showHud(); return true }
            val r = Rect()
            val x = ev.rawX.toInt(); val y = ev.rawY.toInt()
            val inHud = (topHud.getGlobalVisibleRect(r) && r.contains(x, y)) || (bottomHud.getGlobalVisibleRect(r) && r.contains(x, y))
            if (!inHud && allChannels.isNotEmpty()) { hideHud(); return true }
            scheduleHideHud()
        }
        return super.dispatchTouchEvent(ev)
    }

    // =====================================================================
    // Küçük pencere (PiP)
    // =====================================================================

    private fun isInPip() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode

    private fun pipSupported() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
        packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    private fun enterPipNow() {
        if (!pipSupported()) return toast("Bu cihaz küçük pencereyi desteklemiyor")
        enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build())
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Ana ekrana dönünce oynatma sürüyorsa otomatik küçük pencere
        if (player.isPlaying && pipSupported()) enterPipNow()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        if (isInPictureInPictureMode) {
            overlay.visibility = View.GONE
            topHud.visibility = View.GONE; bottomHud.visibility = View.GONE; hudVisible = false
        } else showHud()
    }

    // Küçük penceredeki sistem kapatma (X) düğmesi etkinliği durdurur -> yayını da durdur
    override fun onStop() {
        super.onStop()
        if (!recorder.isRecording) player.pause()
    }

    override fun onRestart() {
        super.onRestart()
        if (active != null) player.play()
    }

    override fun onDestroy() {
        super.onDestroy()
        ui.removeCallbacksAndMessages(null)
        recorder.stop()
        io.shutdownNow()
        player.release()
    }

    // =====================================================================
    // Yardımcılar
    // =====================================================================

    private fun fmtTime(ms: Long): String {
        val s = ms / 1000
        return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%02d:%02d".format(s / 60, s % 60)
    }

    /** Saat ve ilerleme çubuğu güncelleyici. */
    private fun startTicker() {
        val clock = findViewById<TextView>(R.id.tvClock)
        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        val r = object : Runnable {
            override fun run() {
                clock.text = fmt.format(Date())
                val dur = player.duration
                if (active == null) {
                    pbPosition.progress = 0; tvPosition.text = ""
                } else if (player.isCurrentMediaItemLive || dur == C.TIME_UNSET || dur <= 0) {
                    pbPosition.progress = pbPosition.max; tvPosition.text = "CANLI  ${fmt.format(Date())}"
                } else {
                    pbPosition.progress = (player.currentPosition * pbPosition.max / dur).toInt()
                    tvPosition.text = "${fmtTime(player.currentPosition)} / ${fmtTime(dur)}"
                }
                ui.postDelayed(this, 1000)
            }
        }
        ui.post(r)
    }

    private fun <T> runBg(status: String, work: () -> T, done: (T) -> Unit) {
        val prev = tvSub.text
        tvSub.text = status
        io.execute {
            val result = runCatching(work)
            ui.post {
                if (isFinishing || isDestroyed) return@post
                if (tvSub.text == status) tvSub.text = prev
                result.onSuccess(done).onFailure { e ->
                    toast("Hata: ${e.message ?: e.javaClass.simpleName}", long = true)
                }
            }
        }
    }

    private fun displayName(uri: Uri): String? =
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }

    private fun hideKeyboard(v: View) {
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(v.windowToken, 0)
    }

    private fun toast(msg: String, long: Boolean = false) {
        Toast.makeText(this, msg, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
    }

    companion object {
        const val GROUP_ALL = "Tüm Kanallar"
        const val GROUP_FAV = "Favoriler"
        private const val DESIGN_HEIGHT_DP = 540
    }
}
