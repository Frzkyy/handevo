package id.handhygiene.monitor.presentation.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.handhygiene.monitor.data.backup.BackupManager
import id.handhygiene.monitor.domain.model.AppSettings
import id.handhygiene.monitor.domain.repository.DatabaseHealth
import id.handhygiene.monitor.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val hospitalName: String = "",
    val unitName: String = "",
    val observerName: String = "",
    val timeZoneId: String = AppSettings.DEFAULT_TIME_ZONE_ID,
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
    val showDebugConfirmResetDialog: Boolean = false
)

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val backupManager: BackupManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    val availableTimeZones = listOf(
        "Asia/Jakarta" to "WIB (Asia/Jakarta)",
        "Asia/Makassar" to "WITA (Asia/Makassar)",
        "Asia/Jayapura" to "WIT (Asia/Jayapura)",
        "UTC" to "UTC"
    )

    init {
        viewModelScope.launch {
            val current = settingsRepository.settingsFlow.first()
            _uiState.update {
                it.copy(
                    hospitalName = current.hospitalName,
                    unitName = current.unitName,
                    observerName = current.observerName,
                    timeZoneId = current.timeZoneId
                )
            }
            refreshDbHealth()
        }
    }

    private fun refreshDbHealth() {
        viewModelScope.launch {
            runCatching { backupManager.getDatabaseHealth() }
                .onSuccess { health -> _uiState.update { it.copy(dbHealth = health) } }
        }
    }

    fun onHospitalNameChanged(value: String) {
        _uiState.update { it.copy(hospitalName = value, savedMessage = false) }
    }

    fun onUnitNameChanged(value: String) {
        _uiState.update { it.copy(unitName = value, savedMessage = false) }
    }

    fun onObserverNameChanged(value: String) {
        _uiState.update { it.copy(observerName = value, savedMessage = false) }
    }

    fun onTimeZoneChanged(zoneId: String) {
        _uiState.update { it.copy(timeZoneId = zoneId, savedMessage = false) }
    }

    fun suggestedBackupFileName(): String =
        backupManager.suggestedFileName(_uiState.value.timeZoneId)

    fun onSave() {
        val state = _uiState.value
        if (state.isSaving) return
        _uiState.update { it.copy(isSaving = true, errorMessage = null, savedMessage = false) }
        viewModelScope.launch {
            runCatching {
                settingsRepository.updateSettings(
                    AppSettings(
                        hospitalName = state.hospitalName,
                        unitName = state.unitName,
                        observerName = state.observerName,
                        timeZoneId = state.timeZoneId
                    )
                )
            }.onSuccess {
                _uiState.update { it.copy(isSaving = false, savedMessage = true) }
            }.onFailure { err ->
                _uiState.update { it.copy(isSaving = false, errorMessage = err.message) }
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
                            backupMessage = "Cadangan tersimpan: ${summary.personnelCount} tenkes, ${summary.observationCount} record final, ${summary.draftCount} draft."
                        )
                    }
                    refreshDbHealth()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isBackingUp = false, errorMessage = err.message ?: "Gagal menyimpan cadangan database.")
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
                    _uiState.update {
                        it.copy(
                            isBackingUp = false,
                            backupMessage = "Pemulihan berhasil (aman): ${summary.personnelCount} tenkes, ${summary.observationCount} record final, ${summary.draftCount} draft."
                        )
                    }
                    refreshDbHealth()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isBackingUp = false, errorMessage = err.message ?: "File cadangan tidak valid atau rusak.")
                    }
                }
        }
    }

    // Debug mode (password-protected full local data reset)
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
        val entered = _uiState.value.debugPasswordInput
        if (entered == DEBUG_RESET_PASSWORD) {
            _uiState.update {
                it.copy(
                    showDebugPasswordDialog = false,
                    debugPasswordInput = "",
                    debugPasswordError = null,
                    showDebugConfirmResetDialog = true
                )
            }
        } else {
            _uiState.update { it.copy(debugPasswordError = "Password salah.") }
        }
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
                    _uiState.update {
                        it.copy(isResetting = false, errorMessage = err.message ?: "Gagal mereset data.")
                    }
                }
        }
    }

    companion object {
        private const val DEBUG_RESET_PASSWORD = "handevo2026"
    }

    class Factory(
        private val settingsRepository: SettingsRepository,
        private val backupManager: BackupManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SettingsViewModel(settingsRepository, backupManager) as T
    }
}
