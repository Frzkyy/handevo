package id.handhygiene.monitor.presentation.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.handhygiene.monitor.domain.model.AppSettings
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
    val isSaving: Boolean = false,
    val savedMessage: Boolean = false,
    val errorMessage: String? = null
)

class SettingsViewModel(
    private val settingsRepository: SettingsRepository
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

    class Factory(
        private val settingsRepository: SettingsRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SettingsViewModel(settingsRepository) as T
    }
}
