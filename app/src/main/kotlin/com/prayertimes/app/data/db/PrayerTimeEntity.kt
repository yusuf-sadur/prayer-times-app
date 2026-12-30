package com.prayertimes.app.data.db

import androidx.room.Entity
import com.prayertimes.core.model.DailyPrayerTimes

@Entity(
    tableName = "prayer_times",
    primaryKeys = ["cityId", "dateIso"],
)
data class PrayerTimeEntity(
    val cityId: String,
    val dateIso: String,
    val fajr: String,
    val sunrise: String,
    val dhuhr: String,
    val asr: String,
    val maghrib: String,
    val isha: String,
) {
    fun toDomain(): DailyPrayerTimes = DailyPrayerTimes(
        cityId = cityId,
        dateIso = dateIso,
        fajr = fajr,
        sunrise = sunrise,
        dhuhr = dhuhr,
        asr = asr,
        maghrib = maghrib,
        isha = isha,
    )

    companion object {
        fun fromDomain(model: DailyPrayerTimes): PrayerTimeEntity = PrayerTimeEntity(
            cityId = model.cityId,
            dateIso = model.dateIso,
            fajr = model.fajr,
            sunrise = model.sunrise,
            dhuhr = model.dhuhr,
            asr = model.asr,
            maghrib = model.maghrib,
            isha = model.isha,
        )
    }
}
