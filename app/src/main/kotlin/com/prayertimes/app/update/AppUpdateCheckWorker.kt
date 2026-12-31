package com.prayertimes.app.update

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.prayertimes.app.BuildConfig
import com.prayertimes.app.PrayerApp
import com.prayertimes.core.update.UpdateVersionPolicy
import java.util.concurrent.TimeUnit

class AppUpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = (applicationContext as PrayerApp).container.preferencesRepository
        return when (val res = AppUpdateChecker.checkForUpdate()) {
            is UpdateCheckResult.UpdateAvailable -> {
                val lastNotified = prefs.getLastNotifiedUpdateVersion()
                if (UpdateVersionPolicy.shouldNotifyUpdate(
                        remoteVersion = res.release.versionName,
                        currentVersion = BuildConfig.VERSION_NAME,
                        lastNotifiedVersion = lastNotified,
                    )
                ) {
                    UpdateNotifier.showUpdateAvailable(applicationContext, res.release)
                    prefs.setLastNotifiedUpdateVersion(res.release.versionName)
                }
                Result.success()
            }
            is UpdateCheckResult.UpToDate -> {
                UpdateNotifier.cancelNotification(applicationContext)
                AppUpdateChecker.clearDownloadedUpdates(applicationContext)
                Result.success()
            }
            is UpdateCheckResult.Error -> {
                if (runAttemptCount < 2) Result.retry() else Result.success()
            }
        }
    }

    companion object {
        private const val UNIQUE_UPDATE_WORK = "periodic_app_update_check"

        fun schedulePeriodicCheck(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()

            val request = PeriodicWorkRequestBuilder<AppUpdateCheckWorker>(
                repeatInterval = 4,
                repeatIntervalTimeUnit = TimeUnit.HOURS,
                flexTimeInterval = 30,
                flexTimeIntervalUnit = TimeUnit.MINUTES,
            )
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_UPDATE_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
