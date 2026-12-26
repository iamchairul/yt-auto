package dev.begati.youtubeauto

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.car.app.notification.CarAppExtender
import androidx.core.app.NotificationCompat
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.*

/** Offline prayer-time calculation. Angles and Isha intervals are user-selectable in PrayerSettingsActivity. */
internal data class PrayerMethod(val key: String, val label: String, val fajr: Double, val isha: Double, val ishaMinutes: Int = 0)
internal val PRAYER_METHODS = listOf(
    PrayerMethod("kemenag", "Kemenag RI", 20.0, 18.0),
    PrayerMethod("mwl", "Muslim World League", 18.0, 17.0),
    PrayerMethod("isna", "ISNA (North America)", 15.0, 15.0),
    PrayerMethod("egypt", "Egyptian General Authority", 19.5, 17.5),
    PrayerMethod("karachi", "Karachi", 18.0, 18.0),
    PrayerMethod("umm", "Umm al-Qura (Makkah)", 18.5, 0.0, 90),
    PrayerMethod("singapore", "Singapore / MUIS", 20.0, 18.0),
    PrayerMethod("custom", "Sudut khusus (18° / 17°)", 18.0, 17.0),
)
internal data class PrayerTime(val name: String, val label: String, val millis: Long)

internal object PrayerCalculator {
    fun forDate(latitude: Double, longitude: Double, date: LocalDate, zone: ZoneId, methodKey: String): List<PrayerTime> {
        val method = PRAYER_METHODS.firstOrNull { it.key == methodKey } ?: PRAYER_METHODS.first()
        val jd = julian(date.year, date.monthValue, date.dayOfMonth) - longitude / 360.0
        val noon = solarNoon(jd, longitude, zone)
        val decl = declination(jd)
        val fajr = noon - hourAngle(latitude, decl, -method.fajr)
        val sunrise = noon - hourAngle(latitude, decl, -0.833)
        val dhuhr = noon + 0.0
        val asrAlt = atan(1.0 / (1.0 + tan(abs(Math.toRadians(latitude - decl))))).toDegrees()
        val asr = noon + hourAngle(latitude, decl, asrAlt)
        val maghrib = noon + hourAngle(latitude, decl, -0.833)
        val isha = if (method.ishaMinutes > 0) maghrib + method.ishaMinutes / 60.0
                    else noon + hourAngle(latitude, decl, -method.isha)
        val base = date.atStartOfDay(zone).toInstant().toEpochMilli()
        fun at(hours: Double) = base + (hours * 3_600_000.0).roundToLong()
        return listOf(
            PrayerTime("Subuh", "Subuh", at(fajr)),
            PrayerTime("Terbit", "Terbit", at(sunrise)),
            PrayerTime("Dzuhur", "Dzuhur", at(dhuhr)),
            PrayerTime("Ashar", "Ashar", at(asr)),
            PrayerTime("Maghrib", "Maghrib", at(maghrib)),
            PrayerTime("Isya", "Isya", at(isha)),
        )
    }

    fun next(latitude: Double, longitude: Double, method: String, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): PrayerTime? {
        val today = LocalDate.now(zone)
        return (0..1).asSequence().flatMap { offset -> forDate(latitude, longitude, today.plusDays(offset.toLong()), zone, method).asSequence() }
            .firstOrNull { it.name != "Terbit" && it.millis > now }
    }

    private fun julian(y0: Int, m0: Int, d: Int): Double {
        var y = y0; var m = m0
        if (m <= 2) { y--; m += 12 }
        val a = floor(y / 100.0); val b = 2 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + d + b - 1524.5
    }
    private fun declination(jd: Double): Double {
        val t = (jd - 2451545.0) / 36525.0
        val l0 = norm(280.46646 + t * (36000.76983 + t * 0.0003032))
        val m = 357.52911 + t * (35999.05029 - 0.0001537 * t)
        val e = 0.016708634 - t * (0.000042037 + 0.0000001267 * t)
        val c = sin(Math.toRadians(m)) * (1.914602 - t * (0.004817 + 0.000014 * t)) + sin(Math.toRadians(2*m)) * (0.019993 - 0.000101*t) + sin(Math.toRadians(3*m)) * 0.000289
        val omega = 125.04 - 1934.136 * t
        val lambda = l0 + c - 0.00569 - 0.00478 * sin(Math.toRadians(omega))
        val epsilon = 23.439291 - 0.0130042 * t + 0.00256 * cos(Math.toRadians(omega))
        return asin(sin(Math.toRadians(epsilon)) * sin(Math.toRadians(lambda))).toDegrees()
    }
    private fun equationOfTime(jd: Double): Double {
        val t = (jd - 2451545.0) / 36525.0
        val epsilon = 23.439291 - 0.0130042*t
        val l0 = Math.toRadians(norm(280.46646 + t*(36000.76983 + t*0.0003032)))
        val m = Math.toRadians(357.52911 + t*(35999.05029 - 0.0001537*t))
        val e = 0.016708634 - t*(0.000042037 + 0.0000001267*t)
        val y = tan(Math.toRadians(epsilon)/2).pow(2)
        val et = y*sin(2*l0) - 2*e*sin(m) + 4*e*y*sin(m)*cos(2*l0) - 0.5*y*y*sin(4*l0) - 1.25*e*e*sin(2*m)
        return 4 * Math.toDegrees(et)
    }
    private fun solarNoon(jd: Double, lon: Double, zone: ZoneId): Double {
        val instant = jdToInstant(jd + lon/360.0)
        val offset = zone.rules.getOffset(instant).totalSeconds / 3600.0
        return 12.0 + offset - lon/15.0 - equationOfTime(jd)/60.0
    }
    private fun hourAngle(lat: Double, dec: Double, altitude: Double): Double {
        val numerator = sin(Math.toRadians(altitude)) - sin(Math.toRadians(lat))*sin(Math.toRadians(dec))
        val denominator = cos(Math.toRadians(lat))*cos(Math.toRadians(dec))
        return acos((numerator/denominator).coerceIn(-1.0, 1.0)).toDegrees()/15.0
    }
    private fun jdToInstant(jd: Double): java.time.Instant = java.time.Instant.ofEpochMilli(((jd - 2440587.5) * 86400000.0).toLong())
    private fun norm(v: Double) = ((v % 360) + 360) % 360
    private fun Double.toDegrees() = Math.toDegrees(this)
}

internal fun prayerCoordinates(ctx: Context): Pair<Double, Double>? {
    val p = prefs(ctx)
    if (!p.contains("prayerLat") || !p.contains("prayerLon")) return null
    return p.getFloat("prayerLat", 0f).toDouble() to p.getFloat("prayerLon", 0f).toDouble()
}

internal object PrayerAlarm {
    const val ACTION = "dev.begati.youtubeauto.PRAYER_ALARM"
    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val alarmIntent = Intent(ctx, PrayerAlarmReceiver::class.java).setAction(ACTION)
        val pi = PendingIntent.getBroadcast(ctx, 4102, alarmIntent, flags)
        val coords = prayerCoordinates(ctx)
        if (coords == null || !prefs(ctx).getBoolean("adhanEnabled", false)) {
            am.cancel(pi)
            pi.cancel()
            return
        }
        val next = PrayerCalculator.next(coords.first, coords.second, prefs(ctx).getString("prayerMethod", "kemenag") ?: "kemenag")
        if (next == null) { am.cancel(pi); return }
        val scheduledIntent = Intent(ctx, PrayerAlarmReceiver::class.java).setAction(ACTION)
            .putExtra("prayerName", next.name).putExtra("prayerTime", next.millis)
        val scheduledPi = PendingIntent.getBroadcast(ctx, 4102, scheduledIntent, flags)
        if (Build.VERSION.SDK_INT >= 31 && am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.millis, scheduledPi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.millis, scheduledPi)
    }
}

class PrayerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED || intent?.action == Intent.ACTION_TIME_CHANGED || intent?.action == Intent.ACTION_TIMEZONE_CHANGED) {
            PrayerAlarm.schedule(context)
            return
        }
        if (intent?.action != PrayerAlarm.ACTION) return
        val service = Intent(context, AdhanPlaybackService::class.java)
            .putExtra("prayerName", intent.getStringExtra("prayerName") ?: "Waktu sholat")
            .putExtra("prayerTime", intent.getLongExtra("prayerTime", System.currentTimeMillis()))
        if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(service) else context.startService(service)
        PrayerAlarm.schedule(context)
    }
}

class AdhanPlaybackService : android.app.Service() {
    private companion object {
        const val ACTION_STOP_ADHAN = "dev.begati.youtubeauto.STOP_ADHAN"
        const val TAG = "AdhanPlaybackService"
    }
    private var player: MediaPlayer? = null
    private var audioManager: android.media.AudioManager? = null
    private var focusRequest: android.media.AudioFocusRequest? = null

    override fun onBind(intent: Intent?): IBinder? = null

    private fun foregroundNotification(prayerName: String, prayerTime: Long, stopIntent: PendingIntent): android.app.Notification {
        val channel = "prayer_adhan_popup_v2"
        val nm = getSystemService(android.app.NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(android.app.NotificationChannel(channel, "Waktu sholat", android.app.NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Pemberitahuan saat audio adzan diputar"
                setSound(null, null)
                enableVibration(false)
            })
        }
        val time = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(prayerTime))
        return NotificationCompat.Builder(this, channel)
            .setSmallIcon(R.drawable.ic_schedule).setContentTitle("Waktu sholat: $prayerName")
            .setContentText("Adzan sedang diputar · $time")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(stopIntent)
            .setDeleteIntent(stopIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Tutup adzan", stopIntent)
            .setOnlyAlertOnce(true).setOngoing(true)
            .extend(CarAppExtender.Builder()
                .setImportance(android.app.NotificationManager.IMPORTANCE_HIGH)
                .setContentIntent(stopIntent)
                .setDeleteIntent(stopIntent)
                .build())
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_ADHAN) {
            stopSelf()
            return START_NOT_STICKY
        }
        val stopIntent = PendingIntent.getService(
            this, 4104, Intent(this, AdhanPlaybackService::class.java).setAction(ACTION_STOP_ADHAN),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val testUri = intent?.getStringExtra("testUri")
        val prayerName = intent?.getStringExtra("prayerName") ?: if (testUri != null) "Uji audio adzan" else "Waktu sholat"
        val prayerTime = intent?.getLongExtra("prayerTime", System.currentTimeMillis()) ?: System.currentTimeMillis()
        startForeground(4103, foregroundNotification(prayerName, prayerTime, stopIntent))
        val uri = intent?.getStringExtra("testUri")?.let(Uri::parse)
            ?: prefs(this).getString("adhanUri", null)?.let(Uri::parse)
        if (uri == null) { stopSelf(startId); return START_NOT_STICKY }
        runCatching {
            audioManager = getSystemService(android.media.AudioManager::class.java)
            // The adhan should play over YouTube in Android Auto. Use media routing while asking
            // other media to duck temporarily instead of requesting exclusive focus.
            val adhanAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            focusRequest = android.media.AudioFocusRequest.Builder(android.media.AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(adhanAttributes)
                .setOnAudioFocusChangeListener { change -> if (change == android.media.AudioManager.AUDIOFOCUS_LOSS) player?.pause() }
                .build()
            if (audioManager?.requestAudioFocus(focusRequest!!) != android.media.AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
                throw IllegalStateException("Audio focus unavailable")
            player?.release()
            player = MediaPlayer().apply {
                setAudioAttributes(adhanAttributes)
                setDataSource(this@AdhanPlaybackService, uri)
                setOnCompletionListener { stopSelf() }
                setOnErrorListener { _, what, extra ->
                    android.util.Log.e(TAG, "Audio adzan gagal saat diputar (what=$what, extra=$extra)")
                    android.widget.Toast.makeText(applicationContext, "Audio adzan gagal diputar.", android.widget.Toast.LENGTH_LONG).show()
                    stopSelf()
                    true
                }
                setOnPreparedListener { it.start() }
                prepareAsync()
            }
        }.onFailure { error ->
            android.util.Log.e(TAG, "Audio adzan gagal disiapkan", error)
            android.widget.Toast.makeText(applicationContext, "Audio adzan gagal: ${error.localizedMessage ?: "file tidak dapat dibuka"}", android.widget.Toast.LENGTH_LONG).show()
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        player?.release(); player = null
        focusRequest?.let { audioManager?.abandonAudioFocusRequest(it) }
        focusRequest = null; audioManager = null
        super.onDestroy()
    }
}
