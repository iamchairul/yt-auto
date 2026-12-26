package dev.begati.youtubeauto

import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Compact, glanceable native Android Auto list; detailed setup remains on the parked phone. */
internal class PrayerScreen(ctx: CarContext) : Screen(ctx) {
    override fun onGetTemplate(): ListTemplate {
        val list = ItemList.Builder()
        val coords = prayerCoordinates(carContext)
        if (coords == null) {
            list.addItem(Row.Builder().setTitle("Lokasi belum diatur").addText("Atur GPS di Pengaturan YT Auto pada ponsel.").build())
        } else {
            val zone = ZoneId.systemDefault()
            val now = System.currentTimeMillis()
            val today = LocalDate.now(zone)
            val method = prefs(carContext).getString("prayerMethod", "kemenag") ?: "kemenag"
            val times = PrayerCalculator.forDate(coords.first, coords.second, today, zone, method)
            val next = PrayerCalculator.next(coords.first, coords.second, method, now, zone)
            list.addItem(Row.Builder().setTitle("Berikutnya: ${next?.name ?: "—"}")
                .addText(next?.let { DateTimeFormatter.ofPattern("HH:mm").withZone(zone).format(Instant.ofEpochMilli(it.millis)) } ?: "Tidak tersedia").build())
            times.filter { it.name != "Terbit" }.forEach { prayer ->
                list.addItem(Row.Builder().setTitle(prayer.label)
                    .addText(DateTimeFormatter.ofPattern("HH:mm").withZone(zone).format(Instant.ofEpochMilli(prayer.millis)))
                    .build())
            }
        }
        list.addItem(Row.Builder().setTitle("Pengaturan jadwal dan adzan")
            .addText("Buka YT Auto di ponsel untuk memilih metode, lokasi dan audio adzan.")
            .setOnClickListener { CarToast.makeText(carContext, "Pengaturan tersedia di ponsel: YT Auto > Pengaturan > Jadwal Sholat.", CarToast.LENGTH_LONG).show() }
            .build())
        return ListTemplate.Builder().setTitle("Jadwal Sholat").setHeaderAction(Action.BACK).setSingleList(list.build()).build()
    }
}
