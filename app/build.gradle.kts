plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.omegaiptv.streamplayer"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.omegaiptv.streamplayer"
        minSdk = 21 // Eski Android TV box’lar (Android 5–6) için
        targetSdk = 34
        versionCode = 1
        versionName = "1.0.0-NATIVE"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.leanback:leanback:1.0.0")

    // Gerçek Native HLS / DASH / RTSP / IPTV Yayın Motoru (AndroidX Media3 ExoPlayer)
    implementation("androidx.media3:media3-exoplayer:1.5.0")
    implementation("androidx.media3:media3-exoplayer-hls:1.5.0")
    implementation("androidx.media3:media3-exoplayer-dash:1.5.0")
    implementation("androidx.media3:media3-ui:1.5.0")
    // FFmpeg ses çözücü: AC3/E-AC3/DTS/TrueHD gibi film seslerini cihaz desteklemese de çözer (Media3 sürümüyle aynı olmalı)
    implementation("org.jellyfin.media3:media3-ffmpeg-decoder:1.5.0+1")

    // Gerçek QR Kod Üretici (ZXing)
    implementation("com.google.zxing:core:3.5.3")
}
