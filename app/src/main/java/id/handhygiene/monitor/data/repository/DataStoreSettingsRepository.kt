package id.handhygiene.monitor.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import id.handhygiene.monitor.domain.model.AppSettings
import id.handhygiene.monitor.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "hand_hygiene_settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

class DataStoreSettingsRepository(private val context: Context) : SettingsRepository {

    private object Keys {
        val HOSPITAL_NAME = stringPreferencesKey("hospital_name")
        val UNIT_NAME = stringPreferencesKey("unit_name")
        val OBSERVER_NAME = stringPreferencesKey("observer_name")
        val TIME_ZONE_ID = stringPreferencesKey("time_zone_id")
        val AUTO_BACKUP_ENABLED = booleanPreferencesKey("auto_backup_enabled")
        val AUTO_BACKUP_INTERVAL_DAYS = intPreferencesKey("auto_backup_interval_days")
        val LAST_AUTO_BACKUP_EPOCH_MS = longPreferencesKey("last_auto_backup_epoch_ms")
        val LAST_AUTO_BACKUP_LOCATION = stringPreferencesKey("last_auto_backup_location")
    }

    override val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data
        .catch { err ->
            if (err is IOException) {
                emit(emptyPreferences())
            } else {
                throw err
            }
        }
        .map { prefs ->
            val rawDays = prefs[Keys.AUTO_BACKUP_INTERVAL_DAYS] ?: AppSettings.DEFAULT_AUTO_BACKUP_INTERVAL_DAYS
            AppSettings(
                hospitalName = prefs[Keys.HOSPITAL_NAME].orEmpty(),
                unitName = prefs[Keys.UNIT_NAME].orEmpty(),
                observerName = prefs[Keys.OBSERVER_NAME].orEmpty(),
                timeZoneId = prefs[Keys.TIME_ZONE_ID] ?: AppSettings.DEFAULT_TIME_ZONE_ID,
                autoBackupEnabled = prefs[Keys.AUTO_BACKUP_ENABLED] ?: true,
                autoBackupIntervalDays = rawDays.coerceIn(
                    AppSettings.MIN_AUTO_BACKUP_INTERVAL_DAYS,
                    AppSettings.MAX_AUTO_BACKUP_INTERVAL_DAYS
                ),
                lastAutoBackupEpochMs = prefs[Keys.LAST_AUTO_BACKUP_EPOCH_MS],
                lastAutoBackupLocation = prefs[Keys.LAST_AUTO_BACKUP_LOCATION].orEmpty()
            )
        }

    override suspend fun updateSettings(settings: AppSettings) {
        val safeDays = settings.autoBackupIntervalDays.coerceIn(
            AppSettings.MIN_AUTO_BACKUP_INTERVAL_DAYS,
            AppSettings.MAX_AUTO_BACKUP_INTERVAL_DAYS
        )
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.HOSPITAL_NAME] = settings.hospitalName.trim()
            prefs[Keys.UNIT_NAME] = settings.unitName.trim()
            prefs[Keys.OBSERVER_NAME] = settings.observerName.trim()
            prefs[Keys.TIME_ZONE_ID] = settings.timeZoneId.ifBlank { AppSettings.DEFAULT_TIME_ZONE_ID }
            prefs[Keys.AUTO_BACKUP_ENABLED] = settings.autoBackupEnabled
            prefs[Keys.AUTO_BACKUP_INTERVAL_DAYS] = safeDays
        }
    }

    override suspend fun recordAutoBackupResult(epochMs: Long, location: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.LAST_AUTO_BACKUP_EPOCH_MS] = epochMs
            prefs[Keys.LAST_AUTO_BACKUP_LOCATION] = location
        }
    }
}
