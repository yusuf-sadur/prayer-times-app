package com.prayertimes.app.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "sync_metadata")
data class SyncMetadataEntity(
    @PrimaryKey val cityId: String,
    val lastVerifiedEpochMs: Long,
    val lastStatus: String,
    val lastUpdatedCount: Int,
)
