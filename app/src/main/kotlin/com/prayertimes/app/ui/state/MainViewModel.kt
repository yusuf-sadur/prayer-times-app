package com.prayertimes.app.ui.state

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.prayertimes.app.AppContainer
import com.prayertimes.app.alarm.NotificationChannels
import com.prayertimes.app.alarm.PrayerAlarmScheduler
import com.prayertimes.app.data.local.ThemeMode
import com.prayertimes.app.data.local.UserPreferences
import com.prayertimes.app.qiblah.LocationAutoDetector
import com.prayertimes.app.update.AppUpdateChecker
import com.prayertimes.app.update.ReleaseInfo
import com.prayertimes.app.update.UpdateCheckResult
import com.prayertimes.app.update.UpdateNotifier
import com.prayertimes.app.wearsync.PhoneWearSyncClient
import com.prayertimes.app.widget.WidgetUpdateManager
import com.prayertimes.core.engine.HijriCalendarConverter
import com.prayertimes.core.engine.PrayerTimeCalculator
import com.prayertimes.core.model.CityConfig
import com.prayertimes.core.model.DailyPrayerTimes
import com.prayertimes.core.model.HijriDateInfo
import com.prayertimes.core.model.PrayerType
import com.prayertimes.core.model.SupportedCities
import com.prayertimes.core.model.SyncReport
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Immutable
data class PrayerRowUi(
    val type: PrayerType,
    val timeText: String,
    val isActive: Boolean,
    val isNext: Boolean,
    val notificationEnabled: Boolean,
)

@Immutable
data class DayScheduleUi(
    val date: LocalDate,
    val gregorianTitle: String,
    val hijriEn: String,
    val hijriAr: String,
    val isToday: Boolean,
    val rows: List<PrayerRowUi>,
    val hasData: Boolean,
)

@Immutable
data class MainUiState(
    val city: CityConfig = SupportedCities.COLOMBO,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val use24Hour: Boolean = false,
    val preferences: UserPreferences = UserPreferences(),
    val todayDate: LocalDate = LocalDate.now(),
    val schedulesByDate: Map<String, DailyPrayerTimes> = emptyMap(),
    val lastVerifiedByCity: Map<String, Long?> = emptyMap(),
    val isSyncing: Boolean = false,
    val isDetectingLocation: Boolean = false,
    val detectStatusMessage: String? = null,
    val syncStatusMessage: String? = null,
    val availableUpdate: ReleaseInfo? = null,
    val showUpdateDialog: Boolean = false,
    val isReady: Boolean = false,
) {
    fun buildDayUi(date: LocalDate, now: Instant): DayScheduleUi {
        val schedule = schedulesByDate[date.toString()]
        val hijri: HijriDateInfo = HijriCalendarConverter.fromGregorian(date)
        val isToday = date == todayDate
        val window = if (isToday && schedule != null) {
            PrayerTimeCalculator.computeWindow(
                now = now,
                city = city,
                yesterday = schedulesByDate[date.minusDays(1).toString()],
                today = schedule,
                tomorrow = schedulesByDate[date.plusDays(1).toString()],
            )
        } else {
            null
        }

        val rows = PrayerType.entries.map { type ->
            PrayerRowUi(
                type = type,
                timeText = schedule?.let {
                    PrayerTimeCalculator.formatTime(it.timeStringFor(type), use24Hour)
                } ?: "--:--",
                isActive = window?.currentPrayer == type,
                isNext = window?.nextPrayer == type,
                notificationEnabled = preferences.notifications.isEnabled(type),
            )
        }

        return DayScheduleUi(
            date = date,
            gregorianTitle = date.format(gregorianFormatter),
            hijriEn = hijri.formattedEn(),
            hijriAr = hijri.formattedAr(),
            isToday = isToday,
            rows = rows,
            hasData = schedule != null,
        )
    }

    companion object {
        private val gregorianFormatter: DateTimeFormatter =
            DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.ENGLISH)
    }
}

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val appContext: Context,
    private val container: AppContainer,
) : ViewModel() {

    private val _isSyncing = MutableStateFlow(false)
    private val _isDetecting = MutableStateFlow(false)
    private val _detectStatus = MutableStateFlow<String?>(null)
    private val _syncStatus = MutableStateFlow<String?>(null)
    private val _clockAnchor = MutableStateFlow(Instant.now())
    private val _availableUpdate = MutableStateFlow<ReleaseInfo?>(null)
    private val _showUpdateDialog = MutableStateFlow(false)
    private var dismissedUpdateVersion: String? = null
    private var isCheckingAppUpdate = false

    private val lastVerifiedFlow = combine(
        container.repository.observeLastVerified(SupportedCities.COLOMBO.id),
        container.repository.observeLastVerified(SupportedCities.VITEBSK.id),
    ) { colomboMs, vitebskMs ->
        mapOf(
            SupportedCities.COLOMBO.id to colomboMs,
            SupportedCities.VITEBSK.id to vitebskMs,
        )
    }

    private val schedulesFlow = container.preferencesRepository.preferences.flatMapLatest { prefs ->
        val city = prefs.resolvedCity()
        val today = PrayerTimeCalculator.currentDateInZone(Instant.now(), city)
        container.repository.observeSchedulesInRange(
            cityId = city.id,
            start = today.minusDays(365),
            end = today.plusDays(365),
        )
    }

    val uiState: StateFlow<MainUiState> = combine(
        container.preferencesRepository.preferences,
        schedulesFlow,
        lastVerifiedFlow,
        _isSyncing,
        _syncStatus,
        _clockAnchor,
        _isDetecting,
        _detectStatus,
        _availableUpdate,
        _showUpdateDialog,
    ) { values ->
        val prefs = values[0] as UserPreferences
        @Suppress("UNCHECKED_CAST")
        val schedules = values[1] as List<DailyPrayerTimes>
        @Suppress("UNCHECKED_CAST")
        val verifiedMap = values[2] as Map<String, Long?>
        val syncing = values[3] as Boolean
        val statusMsg = values[4] as String?
        val anchorNow = values[5] as Instant
        val detecting = values[6] as Boolean
        val detectMsg = values[7] as String?
        val availableUpdate = values[8] as ReleaseInfo?
        val showUpdateDialog = values[9] as Boolean

        val city = prefs.resolvedCity()
        val todayInZone = PrayerTimeCalculator.currentDateInZone(anchorNow, city)

        MainUiState(
            city = city,
            themeMode = prefs.themeMode,
            use24Hour = prefs.use24Hour,
            preferences = prefs,
            todayDate = todayInZone,
            schedulesByDate = schedules.associateBy { it.dateIso },
            lastVerifiedByCity = verifiedMap,
            isSyncing = syncing,
            isDetectingLocation = detecting,
            detectStatusMessage = detectMsg,
            syncStatusMessage = statusMsg,
            availableUpdate = availableUpdate,
            showUpdateDialog = showUpdateDialog,
            isReady = schedules.isNotEmpty(),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MainUiState(),
    )

    init {
        viewModelScope.launch {
            container.repository.ensureSeeded()
        }
    }

    fun checkForAppUpdate(forceShowPopup: Boolean = false) {
        val cached = _availableUpdate.value
        if (forceShowPopup && cached != null) {
            dismissedUpdateVersion = null
            _showUpdateDialog.value = true
            UpdateNotifier.cancelNotification(appContext)
            return
        }
        if (isCheckingAppUpdate && !forceShowPopup) return
        viewModelScope.launch {
            isCheckingAppUpdate = true
            try {
                when (val res = AppUpdateChecker.checkForUpdate()) {
                    is UpdateCheckResult.UpdateAvailable -> {
                        val release = res.release
                        _availableUpdate.value = release
                        UpdateNotifier.cancelNotification(appContext)
                        container.preferencesRepository.setLastNotifiedUpdateVersion(release.versionName)
                        if (forceShowPopup || dismissedUpdateVersion != release.versionName) {
                            if (forceShowPopup) dismissedUpdateVersion = null
                            _showUpdateDialog.value = true
                        }
                    }
                    is UpdateCheckResult.UpToDate -> {
                        _availableUpdate.value = null
                        _showUpdateDialog.value = false
                        UpdateNotifier.cancelNotification(appContext)
                        AppUpdateChecker.clearDownloadedUpdates(appContext)
                    }
                    is UpdateCheckResult.Error -> Unit
                }
            } finally {
                isCheckingAppUpdate = false
            }
        }
    }

    fun onUpdateDiscoveredInSettings(release: ReleaseInfo) {
        _availableUpdate.value = release
        UpdateNotifier.cancelNotification(appContext)
        viewModelScope.launch {
            container.preferencesRepository.setLastNotifiedUpdateVersion(release.versionName)
        }
    }

    fun onUpdateUpToDateInSettings() {
        _availableUpdate.value = null
        _showUpdateDialog.value = false
        UpdateNotifier.cancelNotification(appContext)
        AppUpdateChecker.clearDownloadedUpdates(appContext)
    }

    fun dismissUpdateDialog() {
        dismissedUpdateVersion = _availableUpdate.value?.versionName
        _showUpdateDialog.value = false
    }

    fun refreshDateAnchor() {
        _clockAnchor.value = Instant.now()
    }

    fun detectAndSelectLocation() {
        if (_isDetecting.value) return
        viewModelScope.launch {
            _isDetecting.value = true
            _detectStatus.value = "Detecting your location…"
            val currentCity = container.preferencesRepository.current().resolvedCity()
            val detected = LocationAutoDetector.detectCity(appContext, currentCity)
            if (detected == null) {
                _detectStatus.value = "Could not get GPS fix. Allow location or pick a city below."
            } else {
                if (detected.id == SupportedCities.AUTO_CITY_ID) {
                    container.seeder.seedAstronomicalCity(detected)
                    container.preferencesRepository.setCustomCity(detected)
                } else {
                    container.preferencesRepository.setSelectedCity(detected.id)
                }
                _clockAnchor.value = Instant.now()
                PrayerAlarmScheduler.rescheduleAll(appContext)
                WidgetUpdateManager.updateAll(appContext)
                PhoneWearSyncClient.pushCurrentState(appContext, container)
                _detectStatus.value = "Switched to ${detected.displayName}, ${detected.country} (${detected.calculationMethod})"
            }
            _isDetecting.value = false
        }
    }

    fun selectCity(cityId: String) {
        viewModelScope.launch {
            val city = SupportedCities.byId(cityId)
            container.seeder.ensureCitySeeded(city)
            container.preferencesRepository.setSelectedCity(cityId)
            _detectStatus.value = null
            _clockAnchor.value = Instant.now()
            PrayerAlarmScheduler.rescheduleAll(appContext)
            WidgetUpdateManager.updateAll(appContext)
            PhoneWearSyncClient.pushCurrentState(appContext, container)
            // Immediately sync official Islam.by schedule when switching to any Belarusian city
            if (city.sourceType == com.prayertimes.core.model.ScheduleSourceType.ISLAM_BY_HTML && city.id != SupportedCities.VITEBSK.id) {
                val report = container.repository.syncAndVerify(city, fullYear = false)
                if (report.isSuccess) {
                    PrayerAlarmScheduler.rescheduleAll(appContext)
                    WidgetUpdateManager.updateAll(appContext)
                    PhoneWearSyncClient.pushCurrentState(appContext, container)
                }
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            container.preferencesRepository.setThemeMode(mode)
            WidgetUpdateManager.updateAll(appContext)
        }
    }

    fun setUse24Hour(use24Hour: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setUse24Hour(use24Hour)
            WidgetUpdateManager.updateAll(appContext)
        }
    }

    fun togglePrayerNotification(prayer: PrayerType, enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setPrayerNotificationEnabled(prayer, enabled)
            PrayerAlarmScheduler.rescheduleAll(appContext)
        }
    }

    fun setNotificationSoundUri(uri: String?) {
        viewModelScope.launch {
            container.preferencesRepository.setNotificationSoundUri(uri)
            val updated = container.preferencesRepository.current()
            NotificationChannels.ensurePrayerChannel(appContext, updated.notifications)
        }
    }

    fun setNotificationVibrate(vibrate: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setNotificationVibrate(vibrate)
            val updated = container.preferencesRepository.current()
            NotificationChannels.ensureAllChannels(appContext, updated.notifications)
        }
    }

    fun setNotificationMirrorToWatch(mirror: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setNotificationMirrorToWatch(mirror)
        }
    }

    fun setReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setReminderEnabled(enabled)
            PrayerAlarmScheduler.rescheduleAll(appContext)
        }
    }

    fun setReminderMinutes(minutes: Int) {
        viewModelScope.launch {
            container.preferencesRepository.setReminderMinutesBefore(minutes)
            PrayerAlarmScheduler.rescheduleAll(appContext)
        }
    }

    fun syncAndVerifyNow() {
        if (_isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            _syncStatus.value = "Verifying Colombo & Vitebsk…"
            val reports: List<SyncReport> = container.syncManager.syncAllCities(fullYear = true)
            _syncStatus.value = reports.joinToString("\n") { report ->
                val city = SupportedCities.byId(report.cityId).displayName
                if (report.isSuccess) {
                    "$city: checked ${report.daysChecked}d · ${report.daysUpdated} updated · ${report.daysAdded} added"
                } else {
                    "$city: kept cached data (${report.errorMessage})"
                }
            }
            _isSyncing.value = false
        }
    }

    class Factory(
        private val context: Context,
        private val container: AppContainer,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            MainViewModel(context.applicationContext, container) as T
    }
}
