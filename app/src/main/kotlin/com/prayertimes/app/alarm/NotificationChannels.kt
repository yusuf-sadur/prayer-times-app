package com.prayertimes.app.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import com.prayertimes.core.model.NotificationConfig

object NotificationChannels {

    private const val PRAYER_PREFIX = "prayer_alerts_"
    private const val REMINDER_PREFIX = "prayer_reminders_"
    const val UPDATES_CHANNEL_ID = "app_updates_v2"
    private const val LEGACY_UPDATES_CHANNEL_ID = "app_updates"

    private val audioAttrs: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    fun prayerChannelIdFor(config: NotificationConfig): String {
        val soundKey = config.soundUri?.hashCode()?.toUInt()?.toString(16) ?: "default"
        val vibKey = if (config.vibrate) "v1" else "v0"
        return "${PRAYER_PREFIX}${soundKey}_$vibKey"
    }

    fun reminderChannelIdFor(config: NotificationConfig): String {
        val vibKey = if (config.vibrate) "v1" else "v0"
        return "${REMINDER_PREFIX}$vibKey"
    }

    /**
     * Exact prayer (Azan) notification channel.
     * Defaults to the phone's default notification sound; users can customize it in Settings.
     */
    fun ensurePrayerChannel(context: Context, config: NotificationConfig): String {
        val soundUri: Uri = if (!config.soundUri.isNullOrBlank()) {
            Uri.parse(config.soundUri)
        } else {
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        }
        return ensureManagedChannel(
            context = context,
            prefix = PRAYER_PREFIX,
            desiredId = prayerChannelIdFor(config),
            name = "Prayer Times",
            description = "Exact notifications for Fajr, Sunrise, Dhuhr, Asr, Maghrib, and Isha",
            soundUri = soundUri,
            vibrate = config.vibrate,
        )
    }

    /**
     * Pre-prayer reminder notification channel.
     * Always uses the phone's default notification sound (not customizable); respects vibrate toggle.
     */
    fun ensureReminderChannel(context: Context, config: NotificationConfig): String {
        val defaultSoundUri: Uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        return ensureManagedChannel(
            context = context,
            prefix = REMINDER_PREFIX,
            desiredId = reminderChannelIdFor(config),
            name = "Pre-Prayer Reminders",
            description = "Reminder notifications before each enabled prayer (system default sound)",
            soundUri = defaultSoundUri,
            vibrate = config.vibrate,
        )
    }

    fun ensureUpdatesChannel(context: Context): String {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(LEGACY_UPDATES_CHANNEL_ID) != null) {
            manager.deleteNotificationChannel(LEGACY_UPDATES_CHANNEL_ID)
        }
        if (manager.getNotificationChannel(UPDATES_CHANNEL_ID) != null) {
            return UPDATES_CHANNEL_ID
        }
        val defaultSoundUri: Uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val channel = NotificationChannel(
            UPDATES_CHANNEL_ID,
            "App Updates",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Notifications when a new version of Prayer Companion is available"
            setSound(defaultSoundUri, audioAttrs)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 180, 120, 180)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
        return UPDATES_CHANNEL_ID
    }

    fun ensureAllChannels(context: Context, config: NotificationConfig) {
        ensurePrayerChannel(context, config)
        ensureReminderChannel(context, config)
        ensureUpdatesChannel(context)
    }

    private fun ensureManagedChannel(
        context: Context,
        prefix: String,
        desiredId: String,
        name: String,
        description: String,
        soundUri: Uri,
        vibrate: Boolean,
    ): String {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(desiredId) != null) {
            return desiredId
        }

        // Remove superseded channels for this prefix so System Settings stays clean
        manager.notificationChannels
            .filter { it.id.startsWith(prefix) && it.id != desiredId }
            .forEach { manager.deleteNotificationChannel(it.id) }

        val channel = NotificationChannel(
            desiredId,
            name,
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            this.description = description
            setSound(soundUri, audioAttrs)
            enableVibration(vibrate)
            if (vibrate) {
                vibrationPattern = longArrayOf(0, 220, 140, 220)
            }
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        manager.createNotificationChannel(channel)
        return desiredId
    }
}
