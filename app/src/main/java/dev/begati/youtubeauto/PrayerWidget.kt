package dev.begati.youtubeauto

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.TextView
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Small, non-interactive next-prayer chip on the car surface. It never covers the central player controls. */
internal class PrayerWidget(context: Context, private val onTap: () -> Unit) : TextView(context) {
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable { override fun run() { refresh(); handler.postDelayed(this, 60_000L) } }
    init {
        textSize = 12f
        setTextColor(0xffffffff.toInt())
        setBackgroundColor(0xcc202124.toInt())
        setPadding(12, 7, 12, 7)
        gravity = Gravity.CENTER
        isSingleLine = true
        elevation = 8f
        setOnClickListener { onTap() }
        contentDescription = "Jadwal sholat berikutnya"
        refresh()
        handler.post(tick)
    }
    fun refresh() {
        val c = prayerCoordinates(context)
        visibility = if (c == null || !prefs(context).getBoolean("prayerWidget", true)) View.GONE else View.VISIBLE
        if (c != null) {
            val next = PrayerCalculator.next(c.first, c.second, prefs(context).getString("prayerMethod", "kemenag") ?: "kemenag")
            text = next?.let { "${it.name}  ${DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault()).format(java.time.Instant.ofEpochMilli(it.millis))}" } ?: "Jadwal Sholat"
        }
    }
    fun release() { handler.removeCallbacks(tick) }
}
