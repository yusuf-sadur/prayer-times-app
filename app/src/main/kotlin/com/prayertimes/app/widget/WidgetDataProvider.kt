package com.prayertimes.app.widget

import android.content.Context
import com.prayertimes.app.PrayerApp
import com.prayertimes.app.data.local.ThemeMode
import com.prayertimes.core.engine.HijriCalendarConverter
import com.prayertimes.core.engine.PrayerTimeCalculator
import com.prayertimes.core.model.HijriDateInfo
import com.prayertimes.core.model.PrayerWindowState
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

data class WidgetSnapshot(
    val window: PrayerWindowState,
    val gregorianLabel: String,
    val hijri: HijriDateInfo,
    val use24Hour: Boolean,
    val themeMode: ThemeMode,
)

object WidgetDataProvider {

    private val gregFormatter = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)

    suspend fun load(context: Context): WidgetSnapshot? {
        val app = context.applicationContext as PrayerApp
        val container = app.container
        container.repository.ensureSeeded()

        val prefs = container.preferencesRepository.current()
        val city = prefs.resolvedCity()
        val now = Instant.now()
        val today = PrayerTimeCalculator.currentDateInZone(now, city)
        val range = container.repository.getSchedulesInRange(
            cityId = city.id,
            start = today.minusDays(1),
            end = today.plusDays(1),
        )
        val byDate = range.associateBy { it.dateIso }
        val todaySchedule = byDate[today.toString()] ?: return null

        val window = PrayerTimeCalculator.computeWindow(
            now = now,
            city = city,
            yesterday = byDate[today.minusDays(1).toString()],
            today = todaySchedule,
            tomorrow = byDate[today.plusDays(1).toString()],
        )

        return WidgetSnapshot(
            window = window,
            gregorianLabel = today.format(gregFormatter),
            hijri = HijriCalendarConverter.fromGregorian(today),
            use24Hour = prefs.use24Hour,
            themeMode = prefs.themeMode,
        )
    }

    /**
     * Reads the live preferences flow for reactive theme & 24-hour updates
     * inside an already-active Glance session (prevents stale captured snapshots).
     */
    fun preferencesFlow(context: Context) =
        (context.applicationContext as PrayerApp).container.preferencesRepository.preferences
}
