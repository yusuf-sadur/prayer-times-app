package com.prayertimes.core.repository

import com.prayertimes.core.model.CityConfig
import com.prayertimes.core.model.DailyPrayerTimes
import com.prayertimes.core.model.SyncReport
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

interface PrayerRepository {
    suspend fun ensureSeeded()
    suspend fun getSchedule(cityId: String, date: LocalDate): DailyPrayerTimes?
    suspend fun getSchedulesInRange(cityId: String, start: LocalDate, end: LocalDate): List<DailyPrayerTimes>
    fun observeSchedulesInRange(cityId: String, start: LocalDate, end: LocalDate): Flow<List<DailyPrayerTimes>>
    fun observeLastVerified(cityId: String): Flow<Long?>
    suspend fun getLastVerified(cityId: String): Long?
    suspend fun syncAndVerify(city: CityConfig, fullYear: Boolean): SyncReport
}
