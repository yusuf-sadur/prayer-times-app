package com.prayertimes.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.prayertimes.app.PrayerApp
import com.prayertimes.core.engine.PrayerTimeCalculator
import com.prayertimes.core.model.SupportedCities
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

object PrayerAlarmScheduler {

    const val EXTRA_PRAYER_NAME = "extra_prayer_name"
    const val EXTRA_CITY_ID = "extra_city_id"
    const val EXTRA_SCHEDULE_DATE = "extra_schedule_date"
    const val EXTRA_IS_REMINDER = "extra_is_reminder"
    const val EXTRA_REMINDER_MINUTES = "extra_reminder_minutes"

    private const val REQUEST_PRAYER_ALARM = 1001
    private const val REQUEST_SURFACE_TRANSITION = 1002
    private const val REQUEST_REMINDER_ALARM = 1003

    suspend fun rescheduleAll(context: Context) {
        val app = context.applicationContext as PrayerApp
        val container = app.container
        container.repository.ensureSeeded()

        val prefs = container.preferencesRepository.current()
        val city = prefs.resolvedCity()
        val now = Instant.now()
        val localToday = PrayerTimeCalculator.currentDateInZone(now, city)
        val schedules = container.repository.getSchedulesInRange(
            cityId = city.id,
            start = localToday.minusDays(1),
            end = localToday.plusDays(2),
        )
        if (schedules.isEmpty()) return

        val alarmManager = context.getSystemService(AlarmManager::class.java)

        // 1. Schedule exact next enabled prayer notification
        val nextEnabled = PrayerTimeCalculator.findNextEnabledEvent(
            now = now,
            city = city,
            schedules = schedules,
            isEnabled = { prefs.notifications.isEnabled(it) },
        )

        val prayerIntent = Intent(context, PrayerAlarmReceiver::class.java).apply {
            if (nextEnabled != null) {
                putExtra(EXTRA_PRAYER_NAME, nextEnabled.prayer.name)
                putExtra(EXTRA_CITY_ID, city.id)
                putExtra(EXTRA_SCHEDULE_DATE, nextEnabled.scheduleDate.toString())
            }
        }
        val prayerPi = PendingIntent.getBroadcast(
            context,
            REQUEST_PRAYER_ALARM,
            prayerIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        alarmManager.cancel(prayerPi)
        if (nextEnabled != null) {
            scheduleExactSafely(alarmManager, nextEnabled.instant.toEpochMilli(), prayerPi)
        }

        // 1b. Schedule exact configurable pre-prayer reminder
        val reminderPi = PendingIntent.getBroadcast(
            context,
            REQUEST_REMINDER_ALARM,
            Intent(context, PrayerAlarmReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        alarmManager.cancel(reminderPi)
        if (prefs.notifications.reminderEnabled) {
            val leadMinutes = prefs.notifications.clampedReminderMinutes()
            val reminderLead = Duration.ofMinutes(leadMinutes.toLong())
            val zone = ZoneId.of(city.zoneId)
            val nextReminder = PrayerTimeCalculator.buildTimeline(schedules, zone)
                .firstOrNull { event ->
                    prefs.notifications.isEnabled(event.prayer) &&
                        event.instant.minus(reminderLead).isAfter(now)
                }
            if (nextReminder != null) {
                val rIntent = Intent(context, PrayerAlarmReceiver::class.java).apply {
                    putExtra(EXTRA_PRAYER_NAME, nextReminder.prayer.name)
                    putExtra(EXTRA_CITY_ID, city.id)
                    putExtra(EXTRA_SCHEDULE_DATE, nextReminder.scheduleDate.toString())
                    putExtra(EXTRA_IS_REMINDER, true)
                    putExtra(EXTRA_REMINDER_MINUTES, leadMinutes)
                }
                val activeReminderPi = PendingIntent.getBroadcast(
                    context,
                    REQUEST_REMINDER_ALARM,
                    rIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                scheduleExactSafely(
                    alarmManager,
                    nextReminder.instant.minus(reminderLead).toEpochMilli(),
                    activeReminderPi,
                )
            }
        }

        // 2. Schedule exact next surface refresh (next prayer transition OR local midnight)
        val byDate = schedules.associateBy { it.dateIso }
        val todaySchedule = byDate[localToday.toString()] ?: return
        val yesterdaySchedule = byDate[localToday.minusDays(1).toString()]
        val tomorrowSchedule = byDate[localToday.plusDays(1).toString()]

        val nextRefresh = PrayerTimeCalculator.computeNextRefreshInstant(
            now = now,
            city = city,
            yesterday = yesterdaySchedule,
            today = todaySchedule,
            tomorrow = tomorrowSchedule,
        )

        val transitionIntent = Intent(context, SurfaceTransitionReceiver::class.java)
        val transitionPi = PendingIntent.getBroadcast(
            context,
            REQUEST_SURFACE_TRANSITION,
            transitionIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        alarmManager.cancel(transitionPi)
        // Add +200ms cushion so AlarmManager wakes cleanly on or just after the exact second
        scheduleExactSafely(alarmManager, nextRefresh.toEpochMilli() + 200L, transitionPi)
    }

    private fun scheduleExactSafely(
        alarmManager: AlarmManager,
        triggerAtEpochMs: Long,
        pendingIntent: PendingIntent,
    ) {
        if (alarmManager.canScheduleExactAlarms()) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtEpochMs,
                pendingIntent,
            )
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtEpochMs,
                pendingIntent,
            )
        }
    }
}
