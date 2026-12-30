package com.prayertimes.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PrayerDao {

    @Query("SELECT COUNT(*) FROM prayer_times WHERE cityId = :cityId")
    suspend fun countForCity(cityId: String): Int

    @Query("SELECT * FROM prayer_times WHERE cityId = :cityId AND dateIso = :dateIso LIMIT 1")
    suspend fun getDay(cityId: String, dateIso: String): PrayerTimeEntity?

    @Query(
        "SELECT * FROM prayer_times " +
            "WHERE cityId = :cityId AND dateIso >= :startIso AND dateIso <= :endIso " +
            "ORDER BY dateIso ASC",
    )
    suspend fun getRange(cityId: String, startIso: String, endIso: String): List<PrayerTimeEntity>

    @Query(
        "SELECT * FROM prayer_times " +
            "WHERE cityId = :cityId AND dateIso >= :startIso AND dateIso <= :endIso " +
            "ORDER BY dateIso ASC",
    )
    fun observeRange(cityId: String, startIso: String, endIso: String): Flow<List<PrayerTimeEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<PrayerTimeEntity>)

    @Query("SELECT * FROM sync_metadata WHERE cityId = :cityId LIMIT 1")
    suspend fun getSyncMetadata(cityId: String): SyncMetadataEntity?

    @Query("SELECT lastVerifiedEpochMs FROM sync_metadata WHERE cityId = :cityId LIMIT 1")
    fun observeLastVerified(cityId: String): Flow<Long?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSyncMetadata(metadata: SyncMetadataEntity)
}
