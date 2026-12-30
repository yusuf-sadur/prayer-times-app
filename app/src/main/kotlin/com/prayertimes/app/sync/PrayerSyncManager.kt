package com.prayertimes.app.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.prayertimes.app.AppContainer
import com.prayertimes.app.alarm.PrayerAlarmScheduler
import com.prayertimes.app.wearsync.PhoneWearSyncClient
import com.prayertimes.app.widget.WidgetUpdateManager
import com.prayertimes.core.model.SupportedCities
import com.prayertimes.core.model.SyncReport
import java.util.concurrent.TimeUnit

class PrayerSyncManager(
    private val context: Context,
    private val container: AppContainer,
) {
    suspend fun syncAllCities(fullYear: Boolean = false): List<SyncReport> {
        container.repository.ensureSeeded()
        val selected = container.preferencesRepository.current().resolvedCity()
        val citiesToSync = (SupportedCities.officialSynced + selected)
            .filter {
                it.sourceType == com.prayertimes.core.model.ScheduleSourceType.ACJU_PDF ||
                    it.sourceType == com.prayertimes.core.model.ScheduleSourceType.ISLAM_BY_HTML
            }
            .distinctBy { it.id }
        val reports = citiesToSync.map { city ->
            container.repository.syncAndVerify(city, fullYear = fullYear)
        }
        val anyChanged = reports.any { it.daysAdded > 0 || it.daysUpdated > 0 }
        if (anyChanged || fullYear) {
            PrayerAlarmScheduler.rescheduleAll(context)
            WidgetUpdateManager.updateAll(context)
            PhoneWearSyncClient.pushCurrentState(context, container)
        }
        return reports
    }

    companion object {
        private const val UNIQUE_DAILY_WORK = "daily_prayer_times_sync"

        fun scheduleDailyVerification(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()

            val request = PeriodicWorkRequestBuilder<DailyPrayerSyncWorker>(
                repeatInterval = 24,
                repeatIntervalTimeUnit = TimeUnit.HOURS,
                flexTimeInterval = 2,
                flexTimeIntervalUnit = TimeUnit.HOURS,
            )
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_DAILY_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
