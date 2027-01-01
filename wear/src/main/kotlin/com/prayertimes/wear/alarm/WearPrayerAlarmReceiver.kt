package com.prayertimes.wear.alarm

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.prayertimes.core.engine.PrayerTimeCalculator
import com.prayertimes.core.model.PrayerNotificationId
import com.prayertimes.core.model.PrayerType
import com.prayertimes.core.model.SupportedCities
import com.prayertimes.wear.R
import com.prayertimes.wear.data.WearLocalStore
import com.prayertimes.wear.sync.WearPhoneBridge
import com.prayertimes.wear.ui.WearMainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class WearPrayerAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val prayerName = intent.getStringExtra(WearPrayerAlarmScheduler.EXTRA_PRAYER_NAME)
        val cityId = intent.getStringExtra(WearPrayerAlarmScheduler.EXTRA_CITY_ID)
        val dateIso = intent.getStringExtra(WearPrayerAlarmScheduler.EXTRA_SCHEDULE_DATE)
        val isReminder = intent.getBooleanExtra(WearPrayerAlarmScheduler.EXTRA_IS_REMINDER, false)
        val extraMinutes = intent.getIntExtra(WearPrayerAlarmScheduler.EXTRA_REMINDER_MINUTES, -1)

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val state = WearLocalStore(appContext).current()
                val prayer = prayerName?.let { runCatching { PrayerType.valueOf(it) }.getOrNull() }
                val city = cityId?.let { SupportedCities.byId(it) } ?: state.city

                val shouldNotify = state.notificationsEnabled &&
                    prayer != null &&
                    (!isReminder || state.reminderEnabled)

                if (shouldNotify) {
                    val schedule = dateIso?.let { state.schedulesByDate[it] }
                    val formattedTime = schedule?.let {
                        PrayerTimeCalculator.formatTime(it.timeStringFor(prayer), state.use24Hour)
                    }
                    val reminderMinutes = if (extraMinutes > 0) extraMinutes else state.reminderMinutesBefore.coerceIn(1, 180)
                    postNotification(
                        context = appContext,
                        prayer = prayer,
                        cityId = city.id,
                        cityName = city.displayName,
                        dateIso = dateIso,
                        formattedTime = formattedTime,
                        isReminder = isReminder,
                        reminderMinutes = reminderMinutes,
                    )
                }

                WearPrayerAlarmScheduler.rescheduleAll(appContext)
                WearPhoneBridge.refreshWatchSurfaces(appContext)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun postNotification(
        context: Context,
        prayer: PrayerType,
        cityId: String,
        cityName: String,
        dateIso: String?,
        formattedTime: String?,
        isReminder: Boolean,
        reminderMinutes: Int,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        ensureChannel(context)

        val openPi = PendingIntent.getActivity(
            context,
            0,
            Intent(context, WearMainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = if (isReminder) {
            "${prayer.displayName} in $reminderMinutes min"
        } else {
            "${prayer.displayName} · ${prayer.arabicName}"
        }
        val body = if (isReminder) {
            if (formattedTime != null) {
                "$formattedTime · $cityName"
            } else {
                "${prayer.arabicName} · $cityName"
            }
        } else {
            if (formattedTime != null) {
                "Now ($formattedTime) · $cityName"
            } else {
                "Now · $cityName"
            }
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_complication_prayer)
            .setContentTitle(title)
            .setContentText(body)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openPi)

        val dismissalId = PrayerNotificationId.dismissalId(cityId, dateIso, prayer, isReminder)
        if (dismissalId != null) {
            builder.extend(NotificationCompat.WearableExtender().setDismissalId(dismissalId))
        }

        val notifId = if (isReminder) 3100 + prayer.ordinal else 3000 + prayer.ordinal
        NotificationManagerCompat.from(context).notify(notifId, builder.build())
    }

    private fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Prayer Times",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Standalone prayer alerts and 15-minute reminders"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 200, 120, 200)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_ID = "wear_prayer_alerts_v1"
    }
}
