<div align="center">

<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" alt="OMEGA IPTV STREAM PLAYER Icon" width="130" />

# 📺 OMEGA IPTV STREAM PLAYER

**Apple TV (tvOS) Estetiğine Sahip • Gerçek Native Android TV & Android Mobil IPTV Oynatıcı**

[![Android Native](https://img.shields.io/badge/Platform-Android%20TV%20%26%20Mobile-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-1.9-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Media3 ExoPlayer](https://img.shields.io/badge/Engine-Media3%20ExoPlayer%201.4-0284C7?style=for-the-badge)](https://developer.android.com/media/media3)
[![GitHub Actions APK](https://img.shields.io/badge/Build-GitHub%20Actions%20APK-2088FF?style=for-the-badge&logo=github-actions&logoColor=white)](#github-actions-ile-otomatik-apk-oluşturma)

*Hızlı kanal geçişleri, buzlu cam (tvOS) arayüzü, zamanlı DVR kayıt sistemi, Picture-in-Picture (Küçük Pencere) modu ve QR kodlu cihazlar arası senkronizasyon sunan tam donanımlı native IPTV & medya oynatıcı.*

</div>

---

## 🖼️ Uygulama Arayüz Görselleri

### 1. Uygulama Açılış Sayfası, Logo & Uygulama İkonu
<p align="center">
  <img src="docs/screenshots/splash-and-icon.png" alt="OMEGA IPTV Açılış Ekranı ve Uygulama İkonu" width="85%" />
</p>

### 2. Canlı TV İzleme Ekranı & Kapatma (`✕`) Butonlu Küçük Pencere (PiP)
<p align="center">
  <img src="docs/screenshots/live-tv-pip.png" alt="Canlı TV ve Küçük Pencere Modu" width="85%" />
</p>

### 3. Kaynak & Playlist Yükleyici (`M3U / Xtream Codes / JSON / Cihazdan Dosya`)
<p align="center">
  <img src="docs/screenshots/source-importer.png" alt="Kaynak ve Playlist Ekleme Ekranı" width="85%" />
</p>

### 4. TV ↔ Mobil QR Kod Bağlantısı & Kaldığın Yerden Devam Et
<p align="center">
  <img src="docs/screenshots/qr-sync.png" alt="TV Mobil QR Eşleştirme ve Senkronizasyon" width="85%" />
</p>

### 5. Kayıtlarım & Zamanlı DVR Planlayıcı
<p align="center">
  <img src="docs/screenshots/recordings-dvr.png" alt="Kayıtlarım ve Zamanlı Kayıt Ekranı" width="85%" />
</p>

### 6. Apple TV (tvOS) Tarzı Ayarlar Ekranı
<p align="center">
  <img src="docs/screenshots/settings-tvos.png" alt="OMEGA IPTV Ayarlar Ekranı" width="85%" />
</p>

---

## ✨ Öne Çıkan Özellikler

* **Gerçek Native Android TV & Mobil Mimarisi:** Web tabanlı wrapper (PWA) değildir; **AndroidX Media3 (ExoPlayer)**, **Android TV Leanback Launcher** ve **D-Pad uzaktan kumanda** odak halkalarıyla doğrudan cihaz donanımında yüksek hızda çalışır.
* **Apple TV (tvOS) Buzlu Cam Arayüzü:** Tam ekran canlı yayın üzerinde şeffaf kontrol barı, ortada büyüyen kanal kartı şeridi, canlı EPG akışı ve `4K HDR` / `Dolby Vision` / `5.1` yayın rozetleri.
* **Gelişmiş Oynatıcı Kontrolleri:**
  * **İleri / Geri Atlama:** Ayarlanabilir `15sn`, `30sn` ve `60sn` hızlı sarma butonları.
  * **Ses Yönetimi:** Tek tıkla **Sesi Kapat / Aç** ve hassas ses seviyesi kontrolü.
  * **Canlı Kalite Değişimi:** `4K HDR`, `1080p 50fps`, `720p HD` ve `480p SD` arasında anlık geçiş.
  * **Küçük Pencere (PiP) & Kırmızı `✕` Kapatma Butonu:** Arka planda yayın izlerken sağ üst köşedeki kırmızı **`✕`** butonu ile küçük pencereyi ve yayını tek dokunuşla tamamen kapatma.
  * **Tam Ekran & Favori Ekleme:** Kanalları tek tuşla favorilere ekleme ve üst sırada sabitleme.
* **Zamanlı Kayıt (DVR) & Kayıtlarım Arşivi:** İstediğiniz kanalı, programı, başlangıç/bitiş saatini ve kayıt kalitesini (`4K HDR` / `1080p` / `720p`) belirleyerek zamanlı kayıt oluşturma; kaydedilen yayınları listeleme, izleme, yedekleme ve silme.
* **Çoklu Kaynak & Playlist Desteği (`PlaylistParser.kt`):**
  * **M3U / M3U8 / JSON URL** bağlantısı ekleme
  * **Xtream Codes API** (`Sunucu URL`, `Kullanıcı Adı`, `Şifre`) girişi
  * **Cihazdan Dosya Yükleme** (`.m3u`, `.m3u8`, `.json`, `.txt`)
  * **Ham Kod Yapıştırma** (`#EXTM3U` veya JSON)
* **TV ↔ Mobil QR Kod Eşleştirme:** Yerleşik **ZXing QR Kod** motoru ile TV ve telefon arasında anında eşleştirme, **Kaldığın Yerden Devam Et**, favori ve kayıt listesi aktarımı.

---

## 📱 Kullanım Rehberi

1. **Uygulamayı Başlatma:** Uygulama açıldığında **OMEGA IPTV STREAM PLAYER** açılış ekranı yayın motorunu ve kanal listesini yükler.
2. **Kanal Değiştirme:**
   * **Android TV Kumandası:** Sağ/Sol yön tuşlarıyla kanal şeridinde gezinin ve **OK / Enter** tuşuna basın.
   * **Android Telefon/Tablet:** Alt şeritteki kanal kartlarına dokunun.
3. **Kaynak (M3U / Xtream / JSON) Ekleme:** Sağ üstteki **`+ M3U / Xtream / JSON`** butonuna dokunarak URL adresinizi, Xtream bilgilerinizi veya cihazınızdaki playlist dosyasını içe aktarın.
4. **Anlık ve Zamanlı Kayıt:** İzleme ekranındaki **`⏺ Kayıt Başlat`** butonuyla o anki yayını kaydedebilir; **`⏱ Zamanlı Kayıt`** butonuyla ileri bir saat ve kalite seçerek otomatik kayıt planlayabilirsiniz.
5. **Küçük Pencere (PiP) ve Kapatma (`✕`):** **`🗗 Küçük Pencere`** butonuna bastığınızda yayın yüzer pencereye geçer. Küçük pencerenin sağ üst köşesindeki **`⛶`** ikonu tam ekrana döndürür, kırmızı **`✕`** ikonu ise küçük pencereyi ve yayını kapatır.
6. **TV ↔ Mobil QR Bağlantısı:** Üst menüdeki **`📱 TV ↔ Mobil`** butonuna basarak ekranda oluşan QR kodu telefonunuzla taratabilir ve kaldığınız yerden izlemeye devam edebilirsiniz.

---

## ⚙️ GitHub Actions ile Otomatik APK Oluşturma

Bu depo, kodları yüklediğiniz anda bulutta otomatik olarak gerçek **`.apk`** dosyası üreten **GitHub Actions** iş akışı (`.github/workflows/build-apk.yml`) ile birlikte gelir:

1. ZIP dosyasını GitHub deponuza yükleyin (veya çıkarıp dosyaları `main` dalına aktarın).
2. GitHub'da **Settings → Actions → General → Workflow permissions** bölümünden **Read and write permissions** seçeneğini işaretleyip **Save** butonuna basın.
3. Üst menüden **Actions** sekmesine girin; **Build OMEGA IPTV Android APK (TV & Mobile)** iş akışı çalışıp tamamlandığında en alttaki **Artifacts** bölümünden **`OMEGA-IPTV-STREAM-PLAYER-APK`** paketini indirin.
4. İndirdiğiniz ZIP içindeki **`app-debug.apk`** dosyasını doğrudan Android TV veya Android telefonunuza kurabilirsiniz.

---

## 📂 Proje Klasör Yapısı

```text
OMEGA-IPTV-STREAM-PLAYER/
├── .github/
│   └── workflows/
│       └── build-apk.yml               # Otomatik ZIP açma ve Android APK derleme iş akışı
├── docs/
│   └── screenshots/                    # GitHub README arayüz ekran görüntüleri
├── app/
│   ├── build.gradle.kts                # Media3 ExoPlayer, Leanback TV & ZXing QR bağımlılıkları
│   └── src/main/
│       ├── AndroidManifest.xml         # Android TV + Mobil + PiP izinleri
│       ├── java/com/omegaiptv/streamplayer/
│       │   ├── SplashActivity.kt       # Açılış animasyonu ve yükleme ekranı
│       │   ├── MainActivity.kt         # ExoPlayer, PiP ('✕'), DVR, Ayarlar ve QR motoru
│       │   ├── ChannelAdapter.kt       # tvOS yatay kanal şeridi adaptörü
│       │   └── PlaylistParser.kt       # M3U / M3U8 / JSON / Xtream ayrıştırıcı
│       └── res/
│           ├── layout/                 # activity_splash.xml, activity_main.xml, item_channel_card.xml
│           ├── drawable/               # Buzlu cam paneller, D-Pad odak çizimleri ve splash logosu
│           └── mipmap-*/               # OMEGA uygulama ikonları (ic_launcher.png)
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
└── README.md
```
