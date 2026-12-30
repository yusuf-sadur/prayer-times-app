package com.prayertimes.app

import android.content.Context
import com.prayertimes.app.data.db.PrayerDatabase
import com.prayertimes.app.data.local.AssetScheduleSeeder
import com.prayertimes.app.data.local.UserPreferencesRepository
import com.prayertimes.app.data.remote.RemoteScheduleFetcher
import com.prayertimes.app.data.repository.AndroidPrayerRepository
import com.prayertimes.app.sync.PrayerSyncManager
import com.prayertimes.core.repository.PrayerRepository

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val database = PrayerDatabase.getInstance(appContext)
    val seeder = AssetScheduleSeeder(appContext, database.prayerDao())
    private val fetcher = RemoteScheduleFetcher()

    val preferencesRepository = UserPreferencesRepository(appContext)
    val repository: PrayerRepository = AndroidPrayerRepository(
        dao = database.prayerDao(),
        seeder = seeder,
        fetcher = fetcher,
    )
    val syncManager: PrayerSyncManager by lazy { PrayerSyncManager(appContext, this) }
}
