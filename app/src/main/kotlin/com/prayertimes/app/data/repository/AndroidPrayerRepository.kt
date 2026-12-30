package com.prayertimes.app.data.repository

import com.prayertimes.app.data.db.PrayerDao
import com.prayertimes.app.data.db.PrayerTimeEntity
import com.prayertimes.app.data.db.SyncMetadataEntity
import com.prayertimes.app.data.local.AssetScheduleSeeder
import com.prayertimes.app.data.remote.RemoteScheduleFetcher
import com.prayertimes.core.engine.ScheduleDiffer
import com.prayertimes.core.model.CityConfig
import com.prayertimes.core.model.DailyPrayerTimes
import com.prayertimes.core.model.SyncReport
import com.prayertimes.core.repository.PrayerRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class AndroidPrayerRepository(
    private val dao: PrayerDao,
    private val seeder: AssetScheduleSeeder,
    private val fetcher: RemoteScheduleFetcher,
) : PrayerRepository {

    override suspend fun ensureSeeded() {
        seeder.ensureSeeded()
    }

    override suspend fun getSchedule(cityId: String, date: LocalDate): DailyPrayerTimes? {
        return dao.getDay(cityId, date.format(DateTimeFormatter.ISO_LOCAL_DATE))?.toDomain()
    }

    override suspend fun getSchedulesInRange(
        cityId: String,
        start: LocalDate,
        end: LocalDate,
    ): List<DailyPrayerTimes> {
        return dao.getRange(
            cityId = cityId,
            startIso = start.format(DateTimeFormatter.ISO_LOCAL_DATE),
            endIso = end.format(DateTimeFormatter.ISO_LOCAL_DATE),
        ).map(PrayerTimeEntity::toDomain)
    }

    override fun observeSchedulesInRange(
        cityId: String,
        start: LocalDate,
        end: LocalDate,
    ): Flow<List<DailyPrayerTimes>> {
        return dao.observeRange(
            cityId = cityId,
            startIso = start.format(DateTimeFormatter.ISO_LOCAL_DATE),
            endIso = end.format(DateTimeFormatter.ISO_LOCAL_DATE),
        ).map { list -> list.map(PrayerTimeEntity::toDomain) }
    }

    override fun observeLastVerified(cityId: String): Flow<Long?> =
        dao.observeLastVerified(cityId)

    override suspend fun getLastVerified(cityId: String): Long? =
        dao.getSyncMetadata(cityId)?.lastVerifiedEpochMs

    override suspend fun syncAndVerify(city: CityConfig, fullYear: Boolean): SyncReport {
        val nowMs = System.currentTimeMillis()
        return try {
            val fetched = fetcher.fetchCitySchedules(city, fullYear)
            if (fetched.isEmpty()) {
                return SyncReport(
                    cityId = city.id,
                    verifiedAtEpochMs = nowMs,
                    daysChecked = 0,
                    daysAdded = 0,
                    daysUpdated = 0,
                    errorMessage = "Empty schedule returned; kept cached data.",
                )
            }
            val startIso = fetched.first().dateIso
            val endIso = fetched.last().dateIso
            val existing = dao.getRange(city.id, startIso, endIso).map(PrayerTimeEntity::toDomain)
            val diff = ScheduleDiffer.diff(existing, fetched)

            if (diff.hasChanges) {
                dao.upsertAll(diff.allToUpsert.map(PrayerTimeEntity::fromDomain))
            }

            dao.upsertSyncMetadata(
                SyncMetadataEntity(
                    cityId = city.id,
                    lastVerifiedEpochMs = nowMs,
                    lastStatus = if (diff.hasChanges) {
                        "Updated ${diff.updated.size}, added ${diff.added.size}"
                    } else {
                        "Verified (no changes)"
                    },
                    lastUpdatedCount = diff.updated.size + diff.added.size,
                ),
            )

            SyncReport(
                cityId = city.id,
                verifiedAtEpochMs = nowMs,
                daysChecked = fetched.size,
                daysAdded = diff.added.size,
                daysUpdated = diff.updated.size,
                errorMessage = null,
            )
        } catch (e: Exception) {
            // Never overwrite valid cached data on network or parse error
            SyncReport(
                cityId = city.id,
                verifiedAtEpochMs = dao.getSyncMetadata(city.id)?.lastVerifiedEpochMs ?: 0L,
                daysChecked = 0,
                daysAdded = 0,
                daysUpdated = 0,
                errorMessage = e.message ?: "Verification failed",
            )
        }
    }
}
