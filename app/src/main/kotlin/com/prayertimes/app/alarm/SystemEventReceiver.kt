package com.prayertimes.app.alarm

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.prayertimes.app.PrayerApp
import com.prayertimes.app.sync.PrayerSyncManager
import com.prayertimes.app.update.AppUpdateCheckWorker
import com.prayertimes.app.update.AppUpdateChecker
import com.prayertimes.app.update.UpdateNotifier
import com.prayertimes.app.wearsync.PhoneWearSyncClient
import com.prayertimes.app.widget.WidgetUpdateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SystemEventReceiver : BroadcastReceiver() {

    private val handledActions = setOf(
        Intent.ACTION_BOOT_COMPLETED,
        Intent.ACTION_LOCKED_BOOT_COMPLETED,
        Intent.ACTION_TIMEZONE_CHANGED,
        Intent.ACTION_TIME_CHANGED,
        Intent.ACTION_MY_PACKAGE_REPLACED,
        AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
    )

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in handledActions) return
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = appContext as PrayerApp
                if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
                    UpdateNotifier.cancelNotification(appContext)
                    AppUpdateChecker.clearDownloadedUpdates(appContext)
                    app.container.preferencesRepository.setUpdateReleasesEtag(null)
                }
                PrayerSyncManager.scheduleDailyVerification(appContext)
                AppUpdateCheckWorker.schedulePeriodicCheck(appContext)
                PrayerAlarmScheduler.rescheduleAll(appContext)
                WidgetUpdateManager.updateAll(appContext)
                PhoneWearSyncClient.pushCurrentState(appContext, app.container)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
