package com.prayertimes.wear.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.prayertimes.core.engine.PrayerTimeCalculator
import com.prayertimes.wear.data.WearLocalStore
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/**
 * Standalone exact-alarm scheduler for Wear OS.
 * Works 100% independently when the Pixel Watch 4 is disconnected from the phone,
 * using the watch's local schedule cache + bundled assets and AlarmManager
 * setExactAndAllowWhileIdle() (zero polling, zero foreground services).
 */
object WearPrayerAlarmScheduler {

    const val EXTRA_PRAYER_NAME = "wear_extra_prayer_name"
    const val EXTRA_CITY_ID = "wear_extra_city_id"
    const val EXTRA_SCHEDULE_DATE = "wear_extra_schedule_date"
    const val EXTRA_IS_REMINDER = "wear_extra_is_reminder"
    const val EXTRA_REMINDER_MINUTES = "wear_extra_reminder_minutes"

    private const val REQUEST_WEAR_PRAYER_ALARM = 3001
    private const val REQUEST_WEAR_REMINDER_ALARM = 3002

    suspend fun rescheduleAll(context: Context) {
        val appContext = context.applicationContext
        val store = WearLocalStore(appContext)
        val state = store.current()
        val alarmManager = appContext.getSystemService(AlarmManager::class.java)

        val cancelPrayerPi = PendingIntent.getBroadcast(
            appContext,
            REQUEST_WEAR_PRAYER_ALARM,
            Intent(appContext, WearPrayerAlarmReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val cancelReminderPi = PendingIntent.getBroadcast(
            appContext,
            REQUEST_WEAR_REMINDER_ALARM,
            Intent(appContext, WearPrayerAlarmReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        alarmManager.cancel(cancelPrayerPi)
        alarmManager.cancel(cancelReminderPi)

        if (!state.notificationsEnabled) return

        val now = Instant.now()
        val city = state.city
        val today = PrayerTimeCalculator.currentDateInZone(now, city)
        val windowSchedules = (-1L..2L).mapNotNull { offset ->
            state.schedulesByDate[today.plusDays(offset).toString()]
        }
        if (windowSchedules.isEmpty()) return

        val timeline = PrayerTimeCalculator.buildTimeline(windowSchedules, ZoneId.of(city.zoneId))

        // 1. Exact next prayer alert
        val nextPrayer = timeline.firstOrNull { it.instant.isAfter(now) }
        if (nextPrayer != null) {
            val intent = Intent(appContext, WearPrayerAlarmReceiver::class.java).apply {
                putExtra(EXTRA_PRAYER_NAME, nextPrayer.prayer.name)
                putExtra(EXTRA_CITY_ID, city.id)
                putExtra(EXTRA_SCHEDULE_DATE, nextPrayer.scheduleDate.toString())
                putExtra(EXTRA_IS_REMINDER, false)
            }
            val pi = PendingIntent.getBroadcast(
                appContext,
                REQUEST_WEAR_PRAYER_ALARM,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            scheduleExactSafely(alarmManager, nextPrayer.instant.toEpochMilli(), pi)
        }

        // 2. Exact configurable pre-prayer reminder
        if (state.reminderEnabled) {
            val leadMinutes = state.reminderMinutesBefore.coerceIn(1, 180)
            val reminderLead = Duration.ofMinutes(leadMinutes.toLong())
            val nextReminder = timeline.firstOrNull { it.instant.minus(reminderLead).isAfter(now) }
            if (nextReminder != null) {
                val intent = Intent(appContext, WearPrayerAlarmReceiver::class.java).apply {
                    putExtra(EXTRA_PRAYER_NAME, nextReminder.prayer.name)
                    putExtra(EXTRA_CITY_ID, city.id)
                    putExtra(EXTRA_SCHEDULE_DATE, nextReminder.scheduleDate.toString())
                    putExtra(EXTRA_IS_REMINDER, true)
                    putExtra(EXTRA_REMINDER_MINUTES, leadMinutes)
                }
                val pi = PendingIntent.getBroadcast(
                    appContext,
                    REQUEST_WEAR_REMINDER_ALARM,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                scheduleExactSafely(
                    alarmManager,
                    nextReminder.instant.minus(reminderLead).toEpochMilli(),
                    pi,
                )
            }
        }
    }

    private fun scheduleExactSafely(
        alarmManager: AlarmManager,
        triggerAtEpochMs: Long,
        pendingIntent: PendingIntent,
    ) {
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
        if (canExact) {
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
