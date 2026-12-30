package com.prayertimes.wear.sync

import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.WearableListenerService
import com.prayertimes.core.model.WearSyncPayload
import com.prayertimes.wear.alarm.WearPrayerAlarmScheduler
import com.prayertimes.wear.data.WearLocalStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

class WearDataLayerListenerService : WearableListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        val payloads = mutableListOf<WearSyncPayload>()
        for (event in dataEvents) {
            if (event.type == DataEvent.TYPE_CHANGED && event.dataItem.uri.path == WearPhoneBridge.STATE_PATH) {
                val dataMap = DataMapItem.fromDataItem(event.dataItem).dataMap
                val raw = dataMap.getString(WearPhoneBridge.KEY_PAYLOAD_JSON) ?: continue
                runCatching { json.decodeFromString<WearSyncPayload>(raw) }
                    .onSuccess { payloads.add(it) }
            }
        }

        if (payloads.isNotEmpty()) {
            val store = WearLocalStore(applicationContext)
            scope.launch {
                for (payload in payloads) {
                    store.saveSyncedPayload(payload)
                }
                WearPrayerAlarmScheduler.rescheduleAll(applicationContext)
                WearPhoneBridge.refreshWatchSurfaces(applicationContext)
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
