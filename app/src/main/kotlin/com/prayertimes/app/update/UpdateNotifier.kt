package com.prayertimes.app.update

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.prayertimes.app.MainActivity
import com.prayertimes.app.R
import com.prayertimes.app.alarm.NotificationChannels

object UpdateNotifier {

    const val UPDATE_NOTIFICATION_ID = 2900
    const val EXTRA_OPEN_UPDATE_PROMPT = "com.prayertimes.app.extra.OPEN_UPDATE_PROMPT"

    fun showUpdateAvailable(context: Context, release: ReleaseInfo): Boolean {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }

        val channelId = NotificationChannels.ensureUpdatesChannel(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_UPDATE_PROMPT, true)
        }
        val openPi = PendingIntent.getActivity(
            context,
            UPDATE_NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val summary = "Prayer Companion v${release.versionName} is ready to install."
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_prayer)
            .setContentTitle("Update available · v${release.versionName}")
            .setContentText(summary)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setLocalOnly(true)
            .setAutoCancel(true)
            .setContentIntent(openPi)

        if (release.notes.isNotBlank()) {
            builder.setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("$summary\n\n${release.notes}"),
            )
        }

        NotificationManagerCompat.from(context).notify(UPDATE_NOTIFICATION_ID, builder.build())
        return true
    }

    fun cancelNotification(context: Context) {
        NotificationManagerCompat.from(context).cancel(UPDATE_NOTIFICATION_ID)
    }
}
