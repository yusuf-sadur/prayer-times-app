package com.prayertimes.app.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.prayertimes.app.PrayerApp

class DailyPrayerSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as PrayerApp).container
        val reports = container.syncManager.syncAllCities(fullYear = false)
        val allFailed = reports.all { !it.isSuccess }
        return if (allFailed && runAttemptCount < 2) {
            Result.retry()
        } else {
            Result.success()
        }
    }
}
