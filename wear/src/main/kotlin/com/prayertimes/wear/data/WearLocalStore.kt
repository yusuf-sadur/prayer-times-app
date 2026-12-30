package com.prayertimes.wear.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.prayertimes.core.engine.PrayerAstronomicalCalculator
import com.prayertimes.core.engine.PrayerTimeCalculator
import com.prayertimes.core.model.CityConfig
import com.prayertimes.core.model.DailyPrayerTimes
import com.prayertimes.core.model.NotificationConfig
import com.prayertimes.core.model.PrayerWindowState
import com.prayertimes.core.model.SupportedCities
import com.prayertimes.core.model.WearSyncPayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private val Context.wearPrefs: DataStore<Preferences> by preferencesDataStore(name = "wear_prayer_prefs")

data class WearCachedState(
    val city: CityConfig,
    val schedulesByDate: Map<String, DailyPrayerTimes>,
    val use24Hour: Boolean,
    val lastSyncedEpochMs: Long,
    val notificationsEnabled: Boolean = true,
    val reminderEnabled: Boolean = true,
    val reminderMinutesBefore: Int = NotificationConfig.DEFAULT_REMINDER_MINUTES,
    val companionMode: Boolean = true,
) {
    fun computeWindow(now: Instant = Instant.now()): PrayerWindowState? {
        val today = PrayerTimeCalculator.currentDateInZone(now, city)
        val todaySchedule = schedulesByDate[today.toString()] ?: return null
        return PrayerTimeCalculator.computeWindow(
            now = now,
            city = city,
            yesterday = schedulesByDate[today.minusDays(1).toString()],
            today = todaySchedule,
            tomorrow = schedulesByDate[today.plusDays(1).toString()],
        )
    }
}

class WearLocalStore(private val context: Context) {

    private object Keys {
        val SELECTED_CITY_ID = stringPreferencesKey("selected_city_id")
        val CUSTOM_CITY_JSON = stringPreferencesKey("custom_city_json")
        val USE_24_HOUR = booleanPreferencesKey("use_24_hour")
        val LAST_SYNCED_MS = longPreferencesKey("last_synced_ms")
        val BUNDLED_SEED_VERSION = intPreferencesKey("bundled_seed_version")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val REMINDER_ENABLED = booleanPreferencesKey("reminder_15min_enabled")
        val REMINDER_MINUTES_BEFORE = intPreferencesKey("reminder_minutes_before")
        val COMPANION_MODE = booleanPreferencesKey("phone_companion_mode")
    }

    private val json = Json { ignoreUnknownKeys = true }

    val stateFlow: Flow<WearCachedState> = context.wearPrefs.data.map { prefs ->
        val seedVersion = prefs[Keys.BUNDLED_SEED_VERSION] ?: 0
        if (seedVersion < CURRENT_SEED_VERSION) {
            withContext(Dispatchers.IO) {
                cacheFileFor(SupportedCities.COLOMBO.id).delete()
                cacheFileFor(SupportedCities.VITEBSK.id).delete()
            }
            context.wearPrefs.edit { it[Keys.BUNDLED_SEED_VERSION] = CURRENT_SEED_VERSION }
        }
        val customCity = prefs[Keys.CUSTOM_CITY_JSON]?.let { raw ->
            runCatching { json.decodeFromString<CityConfig>(raw) }.getOrNull()
        }
        val city = SupportedCities.byId(prefs[Keys.SELECTED_CITY_ID] ?: SupportedCities.COLOMBO.id, customCity)
        val use24 = prefs[Keys.USE_24_HOUR] ?: false
        val syncedMs = prefs[Keys.LAST_SYNCED_MS] ?: 0L
        val notifsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true
        val reminderEnabled = prefs[Keys.REMINDER_ENABLED] ?: true
        val reminderMinutes = (prefs[Keys.REMINDER_MINUTES_BEFORE] ?: NotificationConfig.DEFAULT_REMINDER_MINUTES)
            .coerceIn(NotificationConfig.MIN_REMINDER_MINUTES, NotificationConfig.MAX_REMINDER_MINUTES)
        val companionMode = prefs[Keys.COMPANION_MODE] ?: true
        WearCachedState(
            city = city,
            schedulesByDate = loadSchedulesForCity(city),
            use24Hour = use24,
            lastSyncedEpochMs = syncedMs,
            notificationsEnabled = notifsEnabled,
            reminderEnabled = reminderEnabled,
            reminderMinutesBefore = reminderMinutes,
            companionMode = companionMode,
        )
    }

    suspend fun current(): WearCachedState = stateFlow.first()

    suspend fun selectCityLocally(cityId: String) {
        val city = SupportedCities.byId(cityId)
        context.wearPrefs.edit { it[Keys.SELECTED_CITY_ID] = city.id }
    }

    suspend fun setCustomCityLocally(city: CityConfig) {
        context.wearPrefs.edit {
            it[Keys.SELECTED_CITY_ID] = city.id
            if (city.id == SupportedCities.AUTO_CITY_ID) {
                it[Keys.CUSTOM_CITY_JSON] = json.encodeToString(city)
            }
        }
    }

    suspend fun setCompanionMode(enabled: Boolean) {
        context.wearPrefs.edit { it[Keys.COMPANION_MODE] = enabled }
    }

    suspend fun setUse24Hour(use24Hour: Boolean) {
        context.wearPrefs.edit { it[Keys.USE_24_HOUR] = use24Hour }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.wearPrefs.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setReminderEnabled(enabled: Boolean) {
        context.wearPrefs.edit { it[Keys.REMINDER_ENABLED] = enabled }
    }

    suspend fun setReminderMinutesBefore(minutes: Int) {
        val clamped = minutes.coerceIn(
            NotificationConfig.MIN_REMINDER_MINUTES,
            NotificationConfig.MAX_REMINDER_MINUTES,
        )
        context.wearPrefs.edit { it[Keys.REMINDER_MINUTES_BEFORE] = clamped }
    }

    suspend fun saveSyncedPayload(payload: WearSyncPayload) = withContext(Dispatchers.IO) {
        val currentPrefs = context.wearPrefs.data.first()
        val companion = currentPrefs[Keys.COMPANION_MODE] ?: true
        if (!companion) return@withContext // Standalone mode ignores phone pushes

        val city = SupportedCities.byId(payload.selectedCityId)
        if (payload.schedules.isNotEmpty()) {
            val file = cacheFileFor(city.id)
            file.parentFile?.mkdirs()
            file.writeText(json.encodeToString(payload.schedules))
        }
        context.wearPrefs.edit {
            it[Keys.SELECTED_CITY_ID] = city.id
            it[Keys.LAST_SYNCED_MS] = payload.syncedAtEpochMs
        }
    }

    private suspend fun loadSchedulesForCity(city: CityConfig): Map<String, DailyPrayerTimes> =
        withContext(Dispatchers.IO) {
            val merged = LinkedHashMap<String, DailyPrayerTimes>()

            // 1. Load bundled offline asset first (Colombo & Vitebsk)
            runCatching {
                val raw = context.assets.open("schedules/${city.id}.json").bufferedReader().use { it.readText() }
                json.decodeFromString<List<DailyPrayerTimes>>(raw).forEach { merged[it.dateIso] = it }
            }

            // 2. Overlay any newer phone-synced schedules on top
            val syncedFile = cacheFileFor(city.id)
            if (syncedFile.exists()) {
                runCatching {
                    val synced = json.decodeFromString<List<DailyPrayerTimes>>(syncedFile.readText())
                    synced.forEach { merged[it.dateIso] = it }
                }
            }

            // 3. Fallback: generate accurate astronomical schedule locally for all 130+ worldwide cities
            if (merged.isEmpty()) {
                val zone = runCatching { ZoneId.of(city.zoneId) }.getOrElse { ZoneId.of("UTC") }
                val today = LocalDate.now(zone)
                PrayerAstronomicalCalculator.generateRange(
                    city = city,
                    start = today.minusDays(7),
                    end = today.plusDays(60),
                ).forEach { merged[it.dateIso] = it }
            }

            merged
        }

    private fun cacheFileFor(cityId: String): File =
        File(context.filesDir, "synced_schedules/$cityId.json")

    companion object {
        private const val CURRENT_SEED_VERSION = 3
    }
}
