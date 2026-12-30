package com.prayertimes.app.data.local

import android.content.Context
import com.prayertimes.app.data.db.PrayerDao
import com.prayertimes.app.data.db.PrayerTimeEntity
import com.prayertimes.core.engine.PrayerAstronomicalCalculator
import com.prayertimes.core.model.CityConfig
import com.prayertimes.core.model.DailyPrayerTimes
import com.prayertimes.core.model.ScheduleSourceType
import com.prayertimes.core.model.SupportedCities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.ZoneId

class AssetScheduleSeeder(
    private val context: Context,
    private val dao: PrayerDao,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()

    suspend fun ensureSeeded() = mutex.withLock {
        withContext(Dispatchers.IO) {
            val prefs = context.getSharedPreferences(SEED_PREFS, Context.MODE_PRIVATE)
            val storedVersion = prefs.getInt(KEY_SEED_VERSION, 0)
            val forceRefresh = storedVersion < CURRENT_SEED_VERSION

            for (city in SupportedCities.officialSynced) {
                if (forceRefresh || dao.countForCity(city.id) == 0) {
                    val assetPath = "schedules/${city.id}.json"
                    val raw = context.assets.open(assetPath).bufferedReader().use { it.readText() }
                    val schedules = json.decodeFromString<List<DailyPrayerTimes>>(raw)
                    dao.upsertAll(schedules.map(PrayerTimeEntity::fromDomain))
                }
            }

            if (forceRefresh) {
                prefs.edit().putInt(KEY_SEED_VERSION, CURRENT_SEED_VERSION).apply()
            }
        }
    }

    suspend fun ensureCitySeeded(city: CityConfig) = mutex.withLock {
        withContext(Dispatchers.IO) {
            if (dao.countForCity(city.id) == 0) {
                val today = LocalDate.now(runCatching { ZoneId.of(city.zoneId) }.getOrElse { ZoneId.of("UTC") })
                val schedules = PrayerAstronomicalCalculator.generateRange(
                    city = city,
                    start = today.minusDays(365),
                    end = today.plusDays(730),
                )
                dao.upsertAll(schedules.map(PrayerTimeEntity::fromDomain))
            }
        }
    }

    suspend fun seedAstronomicalCity(city: CityConfig) = mutex.withLock {
        withContext(Dispatchers.IO) {
            val today = LocalDate.now(runCatching { ZoneId.of(city.zoneId) }.getOrElse { ZoneId.of("UTC") })
            val schedules = PrayerAstronomicalCalculator.generateRange(
                city = city,
                start = today.minusDays(365),
                end = today.plusDays(730),
            )
            dao.upsertAll(schedules.map(PrayerTimeEntity::fromDomain))
        }
    }

    companion object {
        private const val SEED_PREFS = "prayer_seed_meta"
        private const val KEY_SEED_VERSION = "bundled_seed_version"
        // v4: Official ACJU Zone 01 PDFs + official islam.by + worldwide astronomical presets
        private const val CURRENT_SEED_VERSION = 4
    }
}
