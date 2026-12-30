package com.prayertimes.app.wearsync

import android.content.Context
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.prayertimes.app.AppContainer
import com.prayertimes.core.engine.PrayerTimeCalculator
import com.prayertimes.core.model.SupportedCities
import com.prayertimes.core.model.WearSyncPayload
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant

object PhoneWearSyncClient {
    const val STATE_PATH = "/prayer_times/state"
    const val KEY_PAYLOAD_JSON = "payload_json"
    const val KEY_UPDATED_AT = "updated_at"
    const val MSG_REQUEST_SYNC = "/prayer_times/request_sync"
    const val MSG_SELECT_CITY = "/prayer_times/select_city"

    private val json = Json { encodeDefaults = true }

    suspend fun pushCurrentState(context: Context, container: AppContainer) {
        runCatching {
            container.repository.ensureSeeded()
            val prefs = container.preferencesRepository.current()
            val city = prefs.resolvedCity()
            val today = PrayerTimeCalculator.currentDateInZone(Instant.now(), city)
            val schedules = container.repository.getSchedulesInRange(
                cityId = city.id,
                start = today.minusDays(1),
                end = today.plusDays(30),
            )
            val lastVerified = container.repository.getLastVerified(city.id) ?: 0L
            val nowMs = System.currentTimeMillis()
            val payload = WearSyncPayload(
                selectedCityId = city.id,
                schedules = schedules,
                lastVerifiedEpochMs = lastVerified,
                syncedAtEpochMs = nowMs,
            )
            val putRequest = PutDataMapRequest.create(STATE_PATH).apply {
                dataMap.putString(KEY_PAYLOAD_JSON, json.encodeToString(payload))
                dataMap.putLong(KEY_UPDATED_AT, nowMs)
            }.asPutDataRequest().setUrgent()

            Wearable.getDataClient(context).putDataItem(putRequest).await()
        }
        // Silently ignore if Wear OS Play Services or a paired watch is unavailable
    }
}
