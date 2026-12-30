package id.handhygiene.monitor.presentation.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.handhygiene.monitor.data.backup.AutoBackupScheduler
import id.handhygiene.monitor.data.backup.BackupManager
import id.handhygiene.monitor.data.logging.ErrorLogEntry
import id.handhygiene.monitor.data.logging.ErrorLogStore
import id.handhygiene.monitor.domain.model.AppSettings
import id.handhygiene.monitor.domain.repository.DatabaseHealth
import id.handhygiene.monitor.domain.repository.SettingsRepository
import id.handhygiene.monitor.domain.time.PeriodBoundaryCalculator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.security.MessageDigest
import java.time.Instant

data class SettingsUiState(
    val hospitalName: String = "",
    val unitName: String = "",
    val observerName: String = "",
    val timeZoneId: String = AppSettings.DEFAULT_TIME_ZONE_ID,
    val autoBackupEnabled: Boolean = true,
    val autoBackupIntervalDays: Int = AppSettings.DEFAULT_AUTO_BACKUP_INTERVAL_DAYS,
    val customIntervalInput: String = AppSettings.DEFAULT_AUTO_BACKUP_INTERVAL_DAYS.toString(),
    val lastAutoBackupLabel: String = "",
    val lastAutoBackupLocation: String = "",
    val dbHealth: DatabaseHealth? = null,
    val isSaving: Boolean = false,
    val isBackingUp: Boolean = false,
    val isResetting: Boolean = false,
    val savedMessage: Boolean = false,
    val backupMessage: String? = null,
    val errorMessage: String? = null,
    val showDebugPasswordDialog: Boolean = false,
    val debugPasswordInput: String = "",
    val debugPasswordError: String? = null,
    val showDebugPanelDialog: Boolean = false,
    val debugErrorLogs: List<ErrorLogEntry> = emptyList(),
    val debugLogFeedback: String? = null,
    val showDebugConfirmResetDialog: Boolean = false
)

class SettingsViewModel(
    private val appContext: Context,
    private val settingsRepository: SettingsRepository,
    private val backupManager: BackupManager,
    private val errorLogStore: ErrorLogStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private var failedPasswordAttempts = 0
    private var passwordLockedUntilMs = 0L
    private var initializedFromPrefs = false

    val availableTimeZones = listOf(
        "Asia/Jakarta" to "WIB (Asia/Jakarta)",
        "Asia/Makassar" to "WITA (Asia/Makassar)",
        "Asia/Jayapura" to "WIT (Asia/Jayapura)",
        "UTC" to "UTC"
    )

    val presetBackupIntervals = listOf(
        1 to "1 hari",
        3 to "3 hari",
        7 to "1 minggu",
        14 to "2 minggu",
        30 to "1 bulan"
    )

    init {
        viewModelScope.launch {
            settingsRepository.settingsFlow.collect { current ->
                val zone = PeriodBoundaryCalculator.safeZoneId(current.timeZoneId)
                val lastLabel = current.lastAutoBackupEpochMs?.let {
                    PeriodBoundaryCalculator.formatLocalDateTime(Instant.ofEpochMilli(it), zone)
                }.orEmpty()

                _uiState.update { state ->
                    if (!initializedFromPrefs) {
                        initializedFromPrefs = true
                        state.copy(
                            hospitalName = current.hospitalName,
                            unitName = current.unitName,
                            observerName = current.observerName,
                            timeZoneId = current.timeZoneId,
                            autoBackupEnabled = current.autoBackupEnabled,
                            autoBackupIntervalDays = current.autoBackupIntervalDays,
                            customIntervalInput = current.autoBackupIntervalDays.toString(),
                            lastAutoBackupLabel = lastLabel,
                            lastAutoBackupLocation = current.lastAutoBackupLocation
                        )
                    } else {
                        state.copy(
                            lastAutoBackupLabel = lastLabel,
                            lastAutoBackupLocation = current.lastAutoBackupLocation
                        )
                    }
                }
            }
        }
        refreshDbHealth()
    }

    private fun refreshDbHealth() {
        viewModelScope.launch {
            runCatching { backupManager.getDatabaseHealth() }
                .onSuccess { health -> _uiState.update { it.copy(dbHealth = health) } }
                .onFailure { err -> errorLogStore.record("SettingsViewModel.refreshDbHealth", err) }
        }
    }

    fun onHospitalNameChanged(value: String) {
        _uiState.update { it.copy(hospitalName = value, savedMessage = false) }
    }

    fun onUnitNameChanged(value: String) {
        _uiState.update { it.copy(unitName = value, savedMessage = false) }
    }

    fun onTimeZoneChanged(zoneId: String) {
        _uiState.update { it.copy(timeZoneId = zoneId, savedMessage = false) }
    }

    fun onAutoBackupEnabledChanged(enabled: Boolean) {
        _uiState.update { it.copy(autoBackupEnabled = enabled, savedMessage = false) }
        persistAutoBackupSchedule(enabled, _uiState.value.autoBackupIntervalDays)
    }

    fun onAutoBackupIntervalSelected(days: Int) {
        val safe = days.coerceIn(
            AppSettings.MIN_AUTO_BACKUP_INTERVAL_DAYS,
            AppSettings.MAX_AUTO_BACKUP_INTERVAL_DAYS
        )
        _uiState.update {
            it.copy(
                autoBackupIntervalDays = safe,
                customIntervalInput = safe.toString(),
                savedMessage = false
            )
        }
        persistAutoBackupSchedule(_uiState.value.autoBackupEnabled, safe)
    }

    fun onCustomIntervalInputChanged(raw: String) {
        val digitsOnly = raw.filter { it.isDigit() }.take(3)
        val parsed = digitsOnly.toIntOrNull()
        _uiState.update { state ->
            state.copy(
                customIntervalInput = digitsOnly,
                autoBackupIntervalDays = parsed?.coerceIn(
                    AppSettings.MIN_AUTO_BACKUP_INTERVAL_DAYS,
                    AppSettings.MAX_AUTO_BACKUP_INTERVAL_DAYS
                ) ?: state.autoBackupIntervalDays,
                savedMessage = false
            )
        }
        if (parsed != null && parsed in AppSettings.MIN_AUTO_BACKUP_INTERVAL_DAYS..AppSettings.MAX_AUTO_BACKUP_INTERVAL_DAYS) {
            persistAutoBackupSchedule(_uiState.value.autoBackupEnabled, parsed)
        }
    }

    private fun persistAutoBackupSchedule(enabled: Boolean, days: Int) {
        viewModelScope.launch {
            val state = _uiState.value
            runCatching {
                settingsRepository.updateSettings(
                    AppSettings(
                        hospitalName = state.hospitalName,
                        unitName = state.unitName,
                        observerName = state.observerName,
                        timeZoneId = state.timeZoneId,
                        autoBackupEnabled = enabled,
                        autoBackupIntervalDays = days
                    )
                )
                AutoBackupScheduler.syncSchedule(appContext, enabled, days)
            }.onFailure { err ->
                errorLogStore.record("SettingsViewModel.persistAutoBackupSchedule", err)
                _uiState.update { it.copy(errorMessage = "Gagal menyimpan jadwal cadangan otomatis.") }
            }
        }
    }

    fun onRunAutoBackupNow() {
        if (_uiState.value.isBackingUp || _uiState.value.isResetting) return
        _uiState.update { it.copy(isBackingUp = true, backupMessage = null, errorMessage = null) }
        viewModelScope.launch {
            runCatching { backupManager.runAutoBackup() }
                .onSuccess { outcome ->
                    _uiState.update {
                        it.copy(
                            isBackingUp = false,
                            backupMessage = "Cadangan otomatis berhasil disimpan ke ${outcome.folderDisplayPath}/${outcome.fileName}"
                        )
                    }
                    refreshDbHealth()
                }
                .onFailure { err ->
                    errorLogStore.record("SettingsViewModel.onRunAutoBackupNow", err)
                    _uiState.update {
                        it.copy(
                            isBackingUp = false,
                            errorMessage = "Cadangan otomatis gagal disimpan. Cek detail di Debug Mode."
                        )
                    }
                }
        }
    }

    fun suggestedBackupFileName(): String =
        backupManager.suggestedFileName(_uiState.value.timeZoneId)

    fun onSave() {
        val state = _uiState.value
        if (state.isSaving) return
        val safeDays = state.customIntervalInput.toIntOrNull()?.coerceIn(
            AppSettings.MIN_AUTO_BACKUP_INTERVAL_DAYS,
            AppSettings.MAX_AUTO_BACKUP_INTERVAL_DAYS
        ) ?: state.autoBackupIntervalDays
        _uiState.update {
            it.copy(
                isSaving = true,
                autoBackupIntervalDays = safeDays,
                customIntervalInput = safeDays.toString(),
                errorMessage = null,
                savedMessage = false
            )
        }
        viewModelScope.launch {
            runCatching {
                settingsRepository.updateSettings(
                    AppSettings(
                        hospitalName = state.hospitalName,
                        unitName = state.unitName,
                        observerName = state.observerName,
                        timeZoneId = state.timeZoneId,
                        autoBackupEnabled = state.autoBackupEnabled,
                        autoBackupIntervalDays = safeDays
                    )
                )
                AutoBackupScheduler.syncSchedule(appContext, state.autoBackupEnabled, safeDays)
            }.onSuccess {
                _uiState.update { it.copy(isSaving = false, savedMessage = true) }
            }.onFailure { err ->
                errorLogStore.record("SettingsViewModel.onSave", err)
                _uiState.update { it.copy(isSaving = false, errorMessage = "Gagal menyimpan pengaturan.") }
            }
        }
    }

    fun onExportBackup(uri: Uri?) {
        if (uri == null) return
        _uiState.update { it.copy(isBackingUp = true, backupMessage = null, errorMessage = null) }
        viewModelScope.launch {
            runCatching { backupManager.exportToUri(uri) }
                .onSuccess { summary ->
                    _uiState.update {
                        it.copy(
                            isBackingUp = false,
                            backupMessage = "Cadangan tersimpan: ${summary.personnelCount} tenkes, ${summary.observationCount} baris final, ${summary.draftCount} draft."
                        )
                    }
                    refreshDbHealth()
                }
                .onFailure { err ->
                    errorLogStore.record("SettingsViewModel.onExportBackup", err)
                    _uiState.update {
                        it.copy(isBackingUp = false, errorMessage = "Gagal menyimpan cadangan database. Periksa ruang penyimpanan atau lihat Debug Mode.")
                    }
                }
        }
    }

    fun onRestoreBackup(uri: Uri?) {
        if (uri == null) return
        _uiState.update { it.copy(isBackingUp = true, backupMessage = null, errorMessage = null) }
        viewModelScope.launch {
            runCatching { backupManager.restoreFromUri(uri) }
                .onSuccess { summary ->
                    initializedFromPrefs = false
                    _uiState.update {
                        it.copy(
                            isBackingUp = false,
                            backupMessage = "Pemulihan berhasil (aman): ${summary.personnelCount} tenkes, ${summary.observationCount} baris final, ${summary.draftCount} draft."
                        )
                    }
                    refreshDbHealth()
                }
                .onFailure { err ->
                    errorLogStore.record("SettingsViewModel.onRestoreBackup", err)
                    val friendly = if (err is IllegalArgumentException && !err.message.isNullOrBlank()) {
                        err.message!!
                    } else {
                        "File cadangan tidak valid atau rusak. Lihat detail di Debug Mode."
                    }
                    _uiState.update {
                        it.copy(isBackingUp = false, errorMessage = friendly)
                    }
                }
        }
    }

    // Debug mode (password-protected diagnostics, error logs, and full local data reset)
    fun onOpenDebugMode() {
        _uiState.update {
            it.copy(
                showDebugPasswordDialog = true,
                debugPasswordInput = "",
                debugPasswordError = null
            )
        }
    }

    fun onDismissDebugPassword() {
        _uiState.update {
            it.copy(showDebugPasswordDialog = false, debugPasswordInput = "", debugPasswordError = null)
        }
    }

    fun onDebugPasswordChanged(value: String) {
        _uiState.update { it.copy(debugPasswordInput = value, debugPasswordError = null) }
    }

    fun onVerifyDebugPassword() {
        val now = System.currentTimeMillis()
        if (now < passwordLockedUntilMs) {
            val remainSec = ((passwordLockedUntilMs - now) / 1000L).coerceAtLeast(1L)
            _uiState.update { it.copy(debugPasswordError = "Terlalu banyak percobaan salah. Coba lagi dalam $remainSec detik.") }
            return
        }
        val enteredHash = sha256Hex(_uiState.value.debugPasswordInput)
        if (enteredHash.equals(DEBUG_RESET_PASSWORD_SHA256, ignoreCase = true)) {
            failedPasswordAttempts = 0
            passwordLockedUntilMs = 0L
            val logs = errorLogStore.readEntries()
            _uiState.update {
                it.copy(
                    showDebugPasswordDialog = false,
                    debugPasswordInput = "",
                    debugPasswordError = null,
                    showDebugPanelDialog = true,
                    debugErrorLogs = logs,
                    debugLogFeedback = null
                )
            }
        } else {
            failedPasswordAttempts++
            val msg = if (failedPasswordAttempts >= MAX_PASSWORD_ATTEMPTS) {
                passwordLockedUntilMs = now + PASSWORD_COOLDOWN_MS
                failedPasswordAttempts = 0
                "Terlalu banyak percobaan salah. Tunggu 30 detik."
            } else {
                "Password salah."
            }
            _uiState.update { it.copy(debugPasswordError = msg) }
        }
    }

    fun onDismissDebugPanel() {
        _uiState.update { it.copy(showDebugPanelDialog = false, debugLogFeedback = null) }
    }

    fun getFullDebugLogText(): String = errorLogStore.readFullText()

    fun onDebugLogsCopied() {
        _uiState.update { it.copy(debugLogFeedback = "Seluruh log error berhasil disalin ke clipboard.") }
    }

    fun onClearDebugLogs() {
        errorLogStore.clear()
        _uiState.update {
            it.copy(
                debugErrorLogs = emptyList(),
                debugLogFeedback = "Log error telah dibersihkan."
            )
        }
    }

    fun onRequestResetFromDebugPanel() {
        _uiState.update {
            it.copy(
                showDebugPanelDialog = false,
                showDebugConfirmResetDialog = true
            )
        }
    }

    private fun sha256Hex(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun onDismissDebugConfirmReset() {
        _uiState.update { it.copy(showDebugConfirmResetDialog = false) }
    }

    fun onConfirmDebugResetAllData() {
        if (_uiState.value.isResetting) return
        _uiState.update {
            it.copy(showDebugConfirmResetDialog = false, isResetting = true, backupMessage = null, errorMessage = null)
        }
        viewModelScope.launch {
            runCatching { backupManager.resetAllData() }
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isResetting = false,
                            backupMessage = "Semua data lokal (observasi, draft, tenkes, dan alias) telah dihapus."
                        )
                    }
                    refreshDbHealth()
                }
                .onFailure { err ->
                    errorLogStore.record("SettingsViewModel.onConfirmDebugResetAllData", err)
                    _uiState.update {
                        it.copy(isResetting = false, errorMessage = "Gagal mereset data. Lihat detail di Debug Mode.")
                    }
                }
        }
    }

    companion object {
        private const val DEBUG_RESET_PASSWORD_SHA256 =
            "6e6c6006e6c1d6139dcccb176e2bdb3f53700bdcd346ce1831240a15f96fd4ef"
        private const val MAX_PASSWORD_ATTEMPTS = 5
        private const val PASSWORD_COOLDOWN_MS = 30_000L
    }

    class Factory(
        private val appContext: Context,
        private val settingsRepository: SettingsRepository,
        private val backupManager: BackupManager,
        private val errorLogStore: ErrorLogStore
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SettingsViewModel(appContext, settingsRepository, backupManager, errorLogStore) as T
    }
}
