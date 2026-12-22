package id.handhygiene.monitor.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import id.handhygiene.monitor.domain.model.AppSettings
import id.handhygiene.monitor.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "hand_hygiene_settings"
)

class DataStoreSettingsRepository(private val context: Context) : SettingsRepository {

    private object Keys {
        val HOSPITAL_NAME = stringPreferencesKey("hospital_name")
        val UNIT_NAME = stringPreferencesKey("unit_name")
        val OBSERVER_NAME = stringPreferencesKey("observer_name")
        val TIME_ZONE_ID = stringPreferencesKey("time_zone_id")
    }

    override val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            hospitalName = prefs[Keys.HOSPITAL_NAME].orEmpty(),
            unitName = prefs[Keys.UNIT_NAME].orEmpty(),
            observerName = prefs[Keys.OBSERVER_NAME].orEmpty(),
            timeZoneId = prefs[Keys.TIME_ZONE_ID] ?: AppSettings.DEFAULT_TIME_ZONE_ID
        )
    }

    override suspend fun updateSettings(settings: AppSettings) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.HOSPITAL_NAME] = settings.hospitalName.trim()
            prefs[Keys.UNIT_NAME] = settings.unitName.trim()
            prefs[Keys.OBSERVER_NAME] = settings.observerName.trim()
            prefs[Keys.TIME_ZONE_ID] = settings.timeZoneId.ifBlank { AppSettings.DEFAULT_TIME_ZONE_ID }
        }
    }
}
