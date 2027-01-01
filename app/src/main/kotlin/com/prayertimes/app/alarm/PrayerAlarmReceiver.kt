package com.prayertimes.app.alarm

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.prayertimes.app.MainActivity
import com.prayertimes.app.PrayerApp
import com.prayertimes.app.R
import com.prayertimes.app.widget.WidgetUpdateManager
import com.prayertimes.core.engine.PrayerTimeCalculator
import com.prayertimes.core.model.PrayerNotificationId
import com.prayertimes.core.model.PrayerType
import com.prayertimes.core.model.SupportedCities
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

class PrayerAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val prayerName = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_PRAYER_NAME)
        val cityId = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_CITY_ID)
        val dateIso = intent.getStringExtra(PrayerAlarmScheduler.EXTRA_SCHEDULE_DATE)
        val isReminder = intent.getBooleanExtra(PrayerAlarmScheduler.EXTRA_IS_REMINDER, false)
        val extraMinutes = intent.getIntExtra(PrayerAlarmScheduler.EXTRA_REMINDER_MINUTES, -1)

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = appContext as PrayerApp
                val prefs = app.container.preferencesRepository.current()
                val prayer = prayerName?.let { runCatching { PrayerType.valueOf(it) }.getOrNull() }
                val city = cityId?.let { SupportedCities.byId(it, prefs.customCity) } ?: prefs.resolvedCity()

                val shouldNotify = prayer != null &&
                    prefs.notifications.isEnabled(prayer) &&
                    (!isReminder || prefs.notifications.reminderEnabled)

                if (shouldNotify) {
                    val date = dateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                    val schedule = date?.let { app.container.repository.getSchedule(city.id, it) }
                    val formattedTime = schedule?.let {
                        PrayerTimeCalculator.formatTime(it.timeStringFor(prayer), prefs.use24Hour)
                    }
                    val reminderMinutes = if (extraMinutes > 0) extraMinutes else prefs.notifications.clampedReminderMinutes()
                    postNotification(
                        context = appContext,
                        config = prefs.notifications,
                        prayer = prayer,
                        cityId = city.id,
                        cityName = city.displayName,
                        dateIso = dateIso,
                        formattedTime = formattedTime,
                        isReminder = isReminder,
                        reminderMinutes = reminderMinutes,
                    )
                }

                PrayerAlarmScheduler.rescheduleAll(appContext)
                WidgetUpdateManager.updateAll(appContext)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun postNotification(
        context: Context,
        config: com.prayertimes.core.model.NotificationConfig,
        prayer: PrayerType,
        cityId: String,
        cityName: String,
        dateIso: String?,
        formattedTime: String?,
        isReminder: Boolean,
        reminderMinutes: Int,
    ) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val channelId = if (isReminder) {
            NotificationChannels.ensureReminderChannel(context, config)
        } else {
            NotificationChannels.ensurePrayerChannel(context, config)
        }
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPi = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = if (isReminder) {
            "${prayer.displayName} in $reminderMinutes min · ${prayer.arabicName}"
        } else {
            "${prayer.displayName} · ${prayer.arabicName}"
        }
        val body = if (isReminder) {
            if (formattedTime != null) {
                "${prayer.displayName} is at $formattedTime in $cityName"
            } else {
                "${prayer.displayName} begins in $reminderMinutes minutes in $cityName"
            }
        } else {
            if (formattedTime != null) {
                "It is time for ${prayer.displayName} ($formattedTime) in $cityName"
            } else {
                "It is time for ${prayer.displayName} in $cityName"
            }
        }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_prayer)
            .setContentTitle(title)
            .setContentText(body)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setLocalOnly(!config.mirrorToWatch)
            .setAutoCancel(true)
            .setContentIntent(openPi)

        val dismissalId = PrayerNotificationId.dismissalId(cityId, dateIso, prayer, isReminder)
        if (dismissalId != null) {
            builder.extend(NotificationCompat.WearableExtender().setDismissalId(dismissalId))
        }

        val notifId = if (isReminder) 2100 + prayer.ordinal else 2000 + prayer.ordinal
        NotificationManagerCompat.from(context).notify(notifId, builder.build())
    }
}
