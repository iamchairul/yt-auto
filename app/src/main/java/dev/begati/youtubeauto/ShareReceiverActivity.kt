package dev.begati.youtubeauto

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

class ShareReceiverActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            val prefs = getSharedPreferences("yt_auto_share", MODE_PRIVATE)

            // Ambil URL pertama dari teks yang dibagikan (Google Maps/YouTube sering menyertakan judul di depannya)
            val urlRegex = Regex("https?://\\S+")
            val foundUrl = urlRegex.find(sharedText)?.value

            if (foundUrl != null) {
                when {
                    foundUrl.contains("maps.app.goo.gl") ||
                    foundUrl.contains("goo.gl/maps") ||
                    foundUrl.contains("google.com/maps") ||
                    foundUrl.contains("maps.google.") -> {
                        prefs.edit()
                            .putString("pending_maps_url", foundUrl)
                            .putLong("pending_maps_time", System.currentTimeMillis())
                            .apply()
                        Toast.makeText(this, "Lokasi Maps dikirim ke YT Auto!", Toast.LENGTH_SHORT).show()
                    }
                    foundUrl.contains("youtube.com") ||
                    foundUrl.contains("youtu.be") -> {
                        prefs.edit()
                            .putString("pending_yt_url", foundUrl)
                            .putLong("pending_yt_time", System.currentTimeMillis())
                            .apply()
                        Toast.makeText(this, "Video YouTube dikirim ke YT Auto!", Toast.LENGTH_SHORT).show()
                    }
                    else -> {
                        // Jika teks biasa dari Google Maps (nama tempat tanpa link)
                        val encoded = java.net.URLEncoder.encode(sharedText, "UTF-8")
                        prefs.edit()
                            .putString("pending_maps_url", "https://www.google.com/maps/search/?api=1&query=$encoded")
                            .putLong("pending_maps_time", System.currentTimeMillis())
                            .apply()
                        Toast.makeText(this, "Pencarian lokasi dikirim ke YT Auto!", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        finish()
    }
}
