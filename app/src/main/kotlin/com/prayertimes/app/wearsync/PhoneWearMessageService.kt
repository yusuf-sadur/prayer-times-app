package com.prayertimes.app.wearsync

import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import com.prayertimes.app.PrayerApp
import com.prayertimes.app.alarm.PrayerAlarmScheduler
import com.prayertimes.app.widget.WidgetUpdateManager
import com.prayertimes.core.model.SupportedCities
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class PhoneWearMessageService : WearableListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onMessageReceived(messageEvent: MessageEvent) {
        val app = applicationContext as PrayerApp
        when (messageEvent.path) {
            PhoneWearSyncClient.MSG_REQUEST_SYNC -> {
                scope.launch {
                    PhoneWearSyncClient.pushCurrentState(applicationContext, app.container)
                }
            }

            PhoneWearSyncClient.MSG_SELECT_CITY -> {
                val cityId = messageEvent.data?.decodeToString()?.trim().orEmpty()
                if (cityId.isNotEmpty()) {
                    val city = SupportedCities.byId(cityId)
                    scope.launch {
                        app.container.preferencesRepository.setSelectedCity(city.id)
                        PrayerAlarmScheduler.rescheduleAll(applicationContext)
                        WidgetUpdateManager.updateAll(applicationContext)
                        PhoneWearSyncClient.pushCurrentState(applicationContext, app.container)
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
