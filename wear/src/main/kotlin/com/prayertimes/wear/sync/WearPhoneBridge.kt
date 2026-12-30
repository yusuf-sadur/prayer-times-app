package com.prayertimes.wear.sync

import android.content.ComponentName
import android.content.Context
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import com.google.android.gms.wearable.Wearable
import com.prayertimes.wear.complication.PrayerComplicationService
import com.prayertimes.wear.tile.PrayerTileService
import kotlinx.coroutines.tasks.await

object WearPhoneBridge {
    const val STATE_PATH = "/prayer_times/state"
    const val KEY_PAYLOAD_JSON = "payload_json"
    const val MSG_REQUEST_SYNC = "/prayer_times/request_sync"
    const val MSG_SELECT_CITY = "/prayer_times/select_city"

    suspend fun requestSyncFromPhone(context: Context) {
        sendToAllNodes(context, MSG_REQUEST_SYNC, ByteArray(0))
    }

    suspend fun notifyCitySelected(context: Context, cityId: String) {
        sendToAllNodes(context, MSG_SELECT_CITY, cityId.encodeToByteArray())
    }

    fun refreshWatchSurfaces(context: Context) {
        runCatching {
            TileService.getUpdater(context).requestUpdate(PrayerTileService::class.java)
        }
        runCatching {
            ComplicationDataSourceUpdateRequester.create(
                context = context,
                complicationDataSourceComponent = ComponentName(context, PrayerComplicationService::class.java),
            ).requestUpdateAll()
        }
    }

    private suspend fun sendToAllNodes(context: Context, path: String, data: ByteArray) {
        runCatching {
            val nodes = Wearable.getNodeClient(context).connectedNodes.await()
            val messageClient = Wearable.getMessageClient(context)
            for (node in nodes) {
                messageClient.sendMessage(node.id, path, data).await()
            }
        }
    }
}
