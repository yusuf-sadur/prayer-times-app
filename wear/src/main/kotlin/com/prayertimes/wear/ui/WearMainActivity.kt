package com.prayertimes.wear.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.wear.compose.material3.MaterialTheme
import com.prayertimes.wear.alarm.WearPrayerAlarmScheduler
import com.prayertimes.wear.data.WearLocalStore
import com.prayertimes.wear.qiblah.WearLocationAutoDetector
import com.prayertimes.wear.qiblah.WearQiblahLocationHelper
import com.prayertimes.wear.sync.WearPhoneBridge
import kotlinx.coroutines.launch

private enum class WearDestination { HOME, SETTINGS, QIBLAH, LOCATION_PICKER }

class WearMainActivity : ComponentActivity() {

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* Permissions are reflected automatically when alarms fire */ }

    private val openQiblahSignal = mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = WearLocalStore(applicationContext)
        val startInQiblah = intent?.getBooleanExtra(EXTRA_OPEN_QIBLAH, false) == true

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            val state by store.stateFlow.collectAsState(initial = null)
            val scope = rememberCoroutineScope()
            var destination by rememberSaveable {
                mutableStateOf(if (startInQiblah) WearDestination.QIBLAH else WearDestination.HOME)
            }
            val qiblahSignal by openQiblahSignal

            LaunchedEffect(qiblahSignal) {
                if (qiblahSignal > 0) {
                    destination = WearDestination.QIBLAH
                }
            }

            LaunchedEffect(Unit) {
                WearPrayerAlarmScheduler.rescheduleAll(applicationContext)
                WearPhoneBridge.refreshWatchSurfaces(applicationContext)
                WearPhoneBridge.requestSyncFromPhone(applicationContext)
            }

            BackHandler(enabled = destination != WearDestination.HOME) {
                destination = WearDestination.HOME
            }

            val locPermLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions(),
            ) { grants ->
                if (grants.values.any { it }) {
                    scope.launch {
                        val cur = state ?: return@launch
                        val detected = WearLocationAutoDetector.detectCity(applicationContext, cur.city)
                        if (detected != null) {
                            store.setCustomCityLocally(detected)
                            WearPrayerAlarmScheduler.rescheduleAll(applicationContext)
                            WearPhoneBridge.refreshWatchSurfaces(applicationContext)
                        }
                    }
                }
            }

            MaterialTheme {
                val current = state
                when {
                    destination == WearDestination.LOCATION_PICKER && current != null -> WearLocationPickerScreen(
                        selectedCity = current.city,
                        onSelectCity = { cityId ->
                            scope.launch {
                                store.selectCityLocally(cityId)
                                WearPrayerAlarmScheduler.rescheduleAll(applicationContext)
                                WearPhoneBridge.refreshWatchSurfaces(applicationContext)
                            }
                        },
                        onBack = { destination = WearDestination.SETTINGS },
                    )
                    destination == WearDestination.SETTINGS && current != null -> WearSettingsScreen(
                        state = current,
                        onToggleCompanionMode = { enabled ->
                            scope.launch {
                                store.setCompanionMode(enabled)
                                if (enabled) {
                                    WearPhoneBridge.requestSyncFromPhone(applicationContext)
                                }
                            }
                        },
                        onOpenLocationPicker = { destination = WearDestination.LOCATION_PICKER },
                        onAutoDetectLocation = {
                            if (WearQiblahLocationHelper.hasLocationPermission(applicationContext)) {
                                scope.launch {
                                    val detected = WearLocationAutoDetector.detectCity(applicationContext, current.city)
                                    if (detected != null) {
                                        store.setCustomCityLocally(detected)
                                        WearPrayerAlarmScheduler.rescheduleAll(applicationContext)
                                        WearPhoneBridge.refreshWatchSurfaces(applicationContext)
                                    }
                                }
                            } else {
                                locPermLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_COARSE_LOCATION,
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                    ),
                                )
                            }
                        },
                        onSelectCity = { cityId ->
                            scope.launch {
                                store.selectCityLocally(cityId)
                                WearPrayerAlarmScheduler.rescheduleAll(applicationContext)
                                WearPhoneBridge.refreshWatchSurfaces(applicationContext)
                                if (current.companionMode) {
                                    WearPhoneBridge.notifyCitySelected(applicationContext, cityId)
                                }
                            }
                        },
                        onToggle24Hour = { enabled ->
                            scope.launch {
                                store.setUse24Hour(enabled)
                                WearPhoneBridge.refreshWatchSurfaces(applicationContext)
                            }
                        },
                        onToggleNotifications = { enabled ->
                            scope.launch {
                                store.setNotificationsEnabled(enabled)
                                WearPrayerAlarmScheduler.rescheduleAll(applicationContext)
                            }
                        },
                        onToggleReminder = { enabled ->
                            scope.launch {
                                store.setReminderEnabled(enabled)
                                WearPrayerAlarmScheduler.rescheduleAll(applicationContext)
                            }
                        },
                        onReminderMinutesChange = { minutes ->
                            scope.launch {
                                store.setReminderMinutesBefore(minutes)
                                WearPrayerAlarmScheduler.rescheduleAll(applicationContext)
                            }
                        },
                        onSyncNow = {
                            scope.launch {
                                WearPhoneBridge.requestSyncFromPhone(applicationContext)
                                WearPrayerAlarmScheduler.rescheduleAll(applicationContext)
                                WearPhoneBridge.refreshWatchSurfaces(applicationContext)
                            }
                        },
                        onBack = { destination = WearDestination.HOME },
                    )
                    destination == WearDestination.QIBLAH && current != null -> WearQiblahScreen(
                        selectedCity = current.city,
                        onBack = { destination = WearDestination.HOME },
                    )
                    else -> WearHomeScreen(
                        state = current,
                        onOpenQiblah = { destination = WearDestination.QIBLAH },
                        onOpenSettings = { destination = WearDestination.SETTINGS },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_QIBLAH, false)) {
            openQiblahSignal.value += 1
        }
    }

    companion object {
        const val EXTRA_OPEN_QIBLAH = "extra_open_qiblah"
    }
}
