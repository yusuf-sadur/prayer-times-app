package com.prayertimes.app

import android.app.Application
import com.prayertimes.app.alarm.NotificationChannels
import com.prayertimes.app.alarm.PrayerAlarmScheduler
import com.prayertimes.app.sync.PrayerSyncManager
import com.prayertimes.app.update.AppUpdateCheckWorker
import com.prayertimes.app.wearsync.PhoneWearSyncClient
import com.prayertimes.app.widget.WidgetUpdateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class PrayerApp : Application() {

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        PrayerSyncManager.scheduleDailyVerification(this)
        AppUpdateCheckWorker.schedulePeriodicCheck(this)

        appScope.launch {
            container.repository.ensureSeeded()
            val prefs = container.preferencesRepository.current()
            NotificationChannels.ensureAllChannels(this@PrayerApp, prefs.notifications)
            PrayerAlarmScheduler.rescheduleAll(this@PrayerApp)
            WidgetUpdateManager.updateAll(this@PrayerApp)
            PhoneWearSyncClient.pushCurrentState(this@PrayerApp, container)
        }
    }
}
