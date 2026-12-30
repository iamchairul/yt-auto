package dev.begati.youtubeauto

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.*
import java.util.Locale

/** Phone-side setup: location, calculation method and a user-selected adhan audio file. */
class PrayerSettingsActivity : Activity() {
    private lateinit var method: Spinner
    private lateinit var locationLabel: TextView
    private lateinit var adhanLabel: TextView
    private lateinit var enabled: CheckBox
    private var selectedUri: Uri? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Jadwal Sholat"
        selectedUri = prefs(this).getString("adhanUri", null)?.let(Uri::parse)
        val pad = (18 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad) }
        val gap = (12 * resources.displayMetrics.density).toInt()
        fun add(view: View, top: Int = 0, bottom: Int = gap) {
            root.addView(view, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = top
                bottomMargin = bottom
            })
        }
        fun text(s: String, size: Float = 16f) = TextView(this).apply { text = s; textSize = size; setPadding(0, pad/3, 0, pad/3) }
        add(text("Pengaturan jadwal dan adzan", 20f), bottom = gap + gap / 2)
        locationLabel = text(locationSummary())
        add(locationLabel, bottom = gap / 2)
        add(Button(this).apply {
            text = "Ambil lokasi GPS"
            setOnClickListener { obtainLocation() }
        }, bottom = gap + gap / 2)
        add(text("Metode perhitungan"), bottom = 0)
        method = Spinner(this).apply {
            adapter = ArrayAdapter(this@PrayerSettingsActivity, android.R.layout.simple_spinner_dropdown_item, PRAYER_METHODS.map { it.label })
            setSelection(PRAYER_METHODS.indexOfFirst { it.key == (prefs(this@PrayerSettingsActivity).getString("prayerMethod", "kemenag")) }.coerceAtLeast(0))
        }
        add(method, bottom = gap + gap / 2)
        adhanLabel = text(adhanSummary())
        add(adhanLabel, bottom = gap / 2)
        add(Button(this).apply {
            text = "Pilih file audio adzan"
            setOnClickListener {
                startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("audio/*").addCategory(Intent.CATEGORY_OPENABLE), PICK_AUDIO)
            }
        })
        add(Button(this).apply {
            text = "Uji suara adzan"
            setOnClickListener {
                val uri = selectedUri
                if (uri == null) {
                    Toast.makeText(this@PrayerSettingsActivity, "Pilih file audio terlebih dahulu.", Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                try {
                    contentResolver.openAssetFileDescriptor(uri, "r")?.use { }
                        ?: error("File audio tidak bisa dibuka.")
                    val service = Intent(this@PrayerSettingsActivity, AdhanPlaybackService::class.java)
                        .putExtra("testUri", uri.toString())
                    if (Build.VERSION.SDK_INT >= 26) startForegroundService(service) else startService(service)
                    Toast.makeText(this@PrayerSettingsActivity, "Memulai uji audio adzan…", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(this@PrayerSettingsActivity, "File audio tidak dapat dibaca: ${e.localizedMessage ?: "izin akses ditolak"}", Toast.LENGTH_LONG).show()
                }
            }
        }, top = gap / 2)
        enabled = CheckBox(this).apply { text = "Aktifkan pemutaran adzan otomatis"; isChecked = prefs(this@PrayerSettingsActivity).getBoolean("adhanEnabled", false) }
        add(enabled, top = gap / 2)
        add(Button(this).apply {
            text = "Simpan pengaturan"
            setOnClickListener { save() }
        }, top = gap / 2)
        add(text("Catatan: pilih file audio adzan dari perangkat. Alarm dijadwalkan dari koordinat yang disimpan dan metode pilihan. Izin alarm tepat dapat diminta melalui Pengaturan Android." , 13f), top = gap / 2, bottom = 0)
        setContentView(ScrollView(this).apply { addView(root, ViewGroup.LayoutParams(-1, -2)) })
    }

    private fun locationSummary(): String = prayerCoordinates(this)?.let { "Lokasi tersimpan: %.4f, %.4f".format(Locale.US, it.first, it.second) }
        ?: "Lokasi belum disimpan. Ambil lokasi GPS terlebih dahulu."
    private fun adhanSummary() = if (selectedUri == null) "Audio adzan belum dipilih." else "Audio adzan sudah dipilih."

    private fun obtainLocation() {
        val fine = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), LOCATION_REQUEST)
            return
        }
        val lm = getSystemService(LocationManager::class.java)
        val loc = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .mapNotNull { provider -> runCatching { lm.getLastKnownLocation(provider) }.getOrNull() }
            .maxByOrNull { it.time }
        if (loc == null) {
            Toast.makeText(this, "Lokasi belum tersedia. Aktifkan GPS dan coba lagi.", Toast.LENGTH_LONG).show()
            return
        }
        prefs(this).edit().putFloat("prayerLat", loc.latitude.toFloat()).putFloat("prayerLon", loc.longitude.toFloat()).apply()
        locationLabel.text = locationSummary()
        PrayerAlarm.schedule(this)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == LOCATION_REQUEST && grantResults.any { it == PackageManager.PERMISSION_GRANTED }) obtainLocation()
        else if (requestCode == LOCATION_REQUEST) Toast.makeText(this, "Izin lokasi diperlukan untuk jadwal sholat lokal.", Toast.LENGTH_LONG).show()
        if (requestCode == NOTIFICATION_REQUEST) {
            PrayerAlarm.schedule(this)
            Toast.makeText(this, "Pengaturan jadwal sholat disimpan.", Toast.LENGTH_LONG).show()
            finish()
        }
    }

    @Deprecated("Activity result API kept compatible with this project's minSdk")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == PICK_AUDIO && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            val readGrant = data.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION
            if (readGrant != 0) runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            selectedUri = uri
            adhanLabel.text = adhanSummary()
        }
    }

    private fun save() {
        val p = prefs(this)
        val key = PRAYER_METHODS.getOrNull(method.selectedItemPosition)?.key ?: "kemenag"
        if (enabled.isChecked && selectedUri == null) {
            Toast.makeText(this, "Pilih file audio adzan terlebih dahulu.", Toast.LENGTH_LONG).show()
            return
        }
        if (enabled.isChecked && prayerCoordinates(this) == null) {
            Toast.makeText(this, "Simpan lokasi GPS terlebih dahulu.", Toast.LENGTH_LONG).show()
            return
        }
        p.edit().putString("prayerMethod", key).putBoolean("adhanEnabled", enabled.isChecked)
            .putString("adhanUri", selectedUri?.toString()).apply()
        if (enabled.isChecked && Build.VERSION.SDK_INT >= 31 && !getSystemService(android.app.AlarmManager::class.java).canScheduleExactAlarms()) {
            Toast.makeText(this, "Izinkan alarm tepat, lalu kembali ke layar ini. Jadwal akan dipasang otomatis.", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, android.net.Uri.parse("package:$packageName")))
            return
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), NOTIFICATION_REQUEST)
            return
        }
        PrayerAlarm.schedule(this)
        Toast.makeText(this, "Pengaturan jadwal sholat disimpan.", Toast.LENGTH_LONG).show()
        finish()
    }

    override fun onResume() { super.onResume(); PrayerAlarm.schedule(this) }

    private companion object { const val PICK_AUDIO = 31; const val LOCATION_REQUEST = 32; const val NOTIFICATION_REQUEST = 33 }
}
