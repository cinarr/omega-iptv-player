package com.omegaiptv.streamplayer

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SplashActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        val tvClock = findViewById<TextView>(R.id.tvSplashClock)
        val pbSplash = findViewById<ProgressBar>(R.id.pbSplash)
        tvClock.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

        val handler = Handler(Looper.getMainLooper())
        var progress = 0
        val runnable = object : Runnable {
            override fun run() {
                progress += 5
                pbSplash.progress = progress.coerceAtMost(100)
                if (progress < 100) {
                    handler.postDelayed(this, 100)
                } else {
                    startActivity(Intent(this@SplashActivity, MainActivity::class.java))
                    finish()
                }
            }
        }
        handler.post(runnable)
    }
}
