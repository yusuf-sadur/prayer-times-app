package com.prayertimes.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.prayertimes.core.model.CityConfig
import com.prayertimes.core.model.NotificationConfig
import com.prayertimes.core.model.PrayerType
import com.prayertimes.core.model.SupportedCities
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Dark"),
    LIGHT("Light"),
}

data class UserPreferences(
    val selectedCityId: String = SupportedCities.COLOMBO.id,
    val customCity: CityConfig? = null,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val use24Hour: Boolean = false,
    val notifications: NotificationConfig = NotificationConfig(),
) {
    fun resolvedCity(): CityConfig = SupportedCities.byId(selectedCityId, customCity)
}

private val Context.prayerPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "prayer_times_prefs",
)

class UserPreferencesRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }

    private object Keys {
        val SELECTED_CITY_ID = stringPreferencesKey("selected_city_id")
        val CUSTOM_CITY_JSON = stringPreferencesKey("custom_city_json")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val USE_24_HOUR = booleanPreferencesKey("use_24_hour")
        val NOTIF_SOUND_URI = stringPreferencesKey("notif_sound_uri")
        val NOTIF_VIBRATE = booleanPreferencesKey("notif_vibrate")
        val NOTIF_REMINDER_ENABLED = booleanPreferencesKey("notif_reminder_15min")
        val NOTIF_REMINDER_MINUTES = intPreferencesKey("notif_reminder_minutes")
        val NOTIF_MIRROR_TO_WATCH = booleanPreferencesKey("notif_mirror_to_watch")
        val LAST_NOTIFIED_UPDATE_VERSION = stringPreferencesKey("last_notified_update_version")
        val UPDATE_RELEASES_ETAG = stringPreferencesKey("update_releases_etag")

        fun prayerToggle(type: PrayerType) =
            booleanPreferencesKey("notif_${type.name.lowercase()}")
    }

    val preferences: Flow<UserPreferences> = context.prayerPrefsDataStore.data.map { prefs ->
        val cityId = prefs[Keys.SELECTED_CITY_ID] ?: SupportedCities.COLOMBO.id
        val customCity = prefs[Keys.CUSTOM_CITY_JSON]?.let { raw ->
            runCatching { json.decodeFromString<CityConfig>(raw) }.getOrNull()
        }
        val theme = when (val raw = prefs[Keys.THEME_MODE]) {
            "AMOLED_DARK", "DARK" -> ThemeMode.DARK
            "LIGHT" -> ThemeMode.LIGHT
            "SYSTEM", null -> ThemeMode.SYSTEM
            else -> runCatching { ThemeMode.valueOf(raw) }.getOrNull() ?: ThemeMode.SYSTEM
        }
        val use24h = prefs[Keys.USE_24_HOUR] ?: false
        val enabledMap = PrayerType.entries.associateWith { type ->
            prefs[Keys.prayerToggle(type)] ?: true
        }
        val soundUri = prefs[Keys.NOTIF_SOUND_URI]
        val vibrate = prefs[Keys.NOTIF_VIBRATE] ?: true
        val reminderEnabled = prefs[Keys.NOTIF_REMINDER_ENABLED] ?: true
        val reminderMinutes = (prefs[Keys.NOTIF_REMINDER_MINUTES] ?: NotificationConfig.DEFAULT_REMINDER_MINUTES)
            .coerceIn(NotificationConfig.MIN_REMINDER_MINUTES, NotificationConfig.MAX_REMINDER_MINUTES)
        val mirrorToWatch = prefs[Keys.NOTIF_MIRROR_TO_WATCH] ?: false

        UserPreferences(
            selectedCityId = cityId,
            customCity = customCity,
            themeMode = theme,
            use24Hour = use24h,
            notifications = NotificationConfig(
                enabledPrayers = enabledMap,
                soundUri = soundUri,
                vibrate = vibrate,
                reminderEnabled = reminderEnabled,
                reminderMinutesBefore = reminderMinutes,
                mirrorToWatch = mirrorToWatch,
            ),
        )
    }

    suspend fun current(): UserPreferences = preferences.first()

    suspend fun getLastNotifiedUpdateVersion(): String? =
        context.prayerPrefsDataStore.data.first()[Keys.LAST_NOTIFIED_UPDATE_VERSION]

    suspend fun setLastNotifiedUpdateVersion(version: String) {
        context.prayerPrefsDataStore.edit { it[Keys.LAST_NOTIFIED_UPDATE_VERSION] = version }
    }

    suspend fun getUpdateReleasesEtag(): String? =
        context.prayerPrefsDataStore.data.first()[Keys.UPDATE_RELEASES_ETAG]

    suspend fun setUpdateReleasesEtag(etag: String?) {
        context.prayerPrefsDataStore.edit {
            if (etag.isNullOrBlank()) {
                it.remove(Keys.UPDATE_RELEASES_ETAG)
            } else {
                it[Keys.UPDATE_RELEASES_ETAG] = etag
            }
        }
    }

    suspend fun setSelectedCity(cityId: String) {
        context.prayerPrefsDataStore.edit { it[Keys.SELECTED_CITY_ID] = cityId }
    }

    suspend fun setCustomCity(city: CityConfig) {
        context.prayerPrefsDataStore.edit {
            it[Keys.SELECTED_CITY_ID] = city.id
            if (city.id == SupportedCities.AUTO_CITY_ID) {
                it[Keys.CUSTOM_CITY_JSON] = json.encodeToString(city)
            }
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.prayerPrefsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setUse24Hour(use24Hour: Boolean) {
        context.prayerPrefsDataStore.edit { it[Keys.USE_24_HOUR] = use24Hour }
    }

    suspend fun setPrayerNotificationEnabled(prayer: PrayerType, enabled: Boolean) {
        context.prayerPrefsDataStore.edit { it[Keys.prayerToggle(prayer)] = enabled }
    }

    suspend fun setNotificationSoundUri(uri: String?) {
        context.prayerPrefsDataStore.edit {
            if (uri.isNullOrBlank()) {
                it.remove(Keys.NOTIF_SOUND_URI)
            } else {
                it[Keys.NOTIF_SOUND_URI] = uri
            }
        }
    }

    suspend fun setNotificationVibrate(vibrate: Boolean) {
        context.prayerPrefsDataStore.edit { it[Keys.NOTIF_VIBRATE] = vibrate }
    }

    suspend fun setNotificationMirrorToWatch(mirror: Boolean) {
        context.prayerPrefsDataStore.edit { it[Keys.NOTIF_MIRROR_TO_WATCH] = mirror }
    }

    suspend fun setReminderEnabled(enabled: Boolean) {
        context.prayerPrefsDataStore.edit { it[Keys.NOTIF_REMINDER_ENABLED] = enabled }
    }

    suspend fun setReminderMinutesBefore(minutes: Int) {
        val clamped = minutes.coerceIn(
            NotificationConfig.MIN_REMINDER_MINUTES,
            NotificationConfig.MAX_REMINDER_MINUTES,
        )
        context.prayerPrefsDataStore.edit { it[Keys.NOTIF_REMINDER_MINUTES] = clamped }
    }
}
