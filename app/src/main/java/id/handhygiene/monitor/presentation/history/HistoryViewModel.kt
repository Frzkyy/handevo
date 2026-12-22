package id.handhygiene.monitor.presentation.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.handhygiene.monitor.domain.model.ObservationWithPersonnel
import id.handhygiene.monitor.domain.repository.ObservationRepository
import id.handhygiene.monitor.domain.repository.SettingsRepository
import id.handhygiene.monitor.domain.time.PeriodBoundaryCalculator
import id.handhygiene.monitor.domain.time.TimeProvider
import id.handhygiene.monitor.domain.model.ReportPeriodType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

data class HistoryUiState(
    val selectedDate: LocalDate = LocalDate.now(),
    val todayDate: LocalDate = LocalDate.now(),
    val searchQuery: String = "",
    val observations: List<ObservationWithPersonnel> = emptyList(),
    val totalCount: Int = 0,
    val compliantCount: Int = 0,
    val nonCompliantCount: Int = 0,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val deleteConfirmTarget: ObservationWithPersonnel? = null,
    val lastDeletedId: UUID? = null,
    val zoneId: ZoneId = ZoneId.of("Asia/Jakarta")
)

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModel(
    private val observationRepository: ObservationRepository,
    private val settingsRepository: SettingsRepository,
    private val timeProvider: TimeProvider
) : ViewModel() {

    private val initialZone = ZoneId.of("Asia/Jakarta")
    private val selectedDateFlow = MutableStateFlow(timeProvider.today(initialZone))
    private val zoneFlow = MutableStateFlow(initialZone)
    private val queryFlow = MutableStateFlow("")
    private var followToday = true

    private val _uiState = MutableStateFlow(
        HistoryUiState(
            selectedDate = timeProvider.today(initialZone),
            todayDate = timeProvider.today(initialZone),
            zoneId = initialZone
        )
    )
    val uiState: StateFlow<HistoryUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            settingsRepository.settingsFlow.collect { settings ->
                val zone = PeriodBoundaryCalculator.safeZoneId(settings.timeZoneId)
                zoneFlow.value = zone
                val today = timeProvider.today(zone)
                if (followToday) {
                    selectedDateFlow.value = today
                }
                _uiState.update { it.copy(zoneId = zone, todayDate = today, selectedDate = selectedDateFlow.value) }
            }
        }

        viewModelScope.launch {
            combine(selectedDateFlow, zoneFlow, queryFlow) { date, zone, query ->
                Triple(date, zone, query.trim().lowercase())
            }
                .flatMapLatest { (date, zone, query) ->
                    val range = PeriodBoundaryCalculator.calculate(ReportPeriodType.TODAY, date, zone)
                    observationRepository.observeInRange(range).combine(MutableStateFlow(query)) { rows, q ->
                        Triple(date, rows, q)
                    }
                }
                .catch { err ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = err.message) }
                }
                .collect { (date, allRows, q) ->
                    val filtered = if (q.isEmpty()) {
                        allRows
                    } else {
                        allRows.filter { row ->
                            val obs = row.observation
                            val name = row.resolvedDisplayName.orEmpty().lowercase()
                            val prof = obs.profession.labelId.lowercase()
                            val moment = obs.moment.labelId.lowercase()
                            val notes = obs.notes.orEmpty().lowercase()
                            name.contains(q) || prof.contains(q) || moment.contains(q) || notes.contains(q)
                        }
                    }
                    val sessions = id.handhygiene.monitor.domain.calculator.ComplianceCalculator
                        .groupIntoSessions(allRows)
                    val compliant = sessions.count { it.isCompliant }
                    _uiState.update {
                        it.copy(
                            selectedDate = date,
                            todayDate = timeProvider.today(zoneFlow.value),
                            observations = filtered,
                            totalCount = sessions.size,
                            compliantCount = compliant,
                            nonCompliantCount = sessions.size - compliant,
                            isLoading = false,
                            errorMessage = null
                        )
                    }
                }
        }
    }

    /**
     * Called on app resume so if midnight has passed while the app stayed open,
     * users viewing "today" automatically transition to the new calendar day.
     */
    fun onCheckDateBoundary() {
        val zone = zoneFlow.value
        val today = timeProvider.today(zone)
        if (followToday && selectedDateFlow.value != today) {
            selectedDateFlow.value = today
        }
        _uiState.update { it.copy(todayDate = today) }
    }

    fun onPreviousDay() {
        followToday = false
        selectedDateFlow.value = selectedDateFlow.value.minusDays(1)
    }

    fun onNextDay() {
        val next = selectedDateFlow.value.plusDays(1)
        followToday = next == timeProvider.today(zoneFlow.value)
        selectedDateFlow.value = next
    }

    fun onGoToday() {
        followToday = true
        selectedDateFlow.value = timeProvider.today(zoneFlow.value)
    }

    fun onDatePicked(date: LocalDate) {
        followToday = date == timeProvider.today(zoneFlow.value)
        selectedDateFlow.value = date
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        queryFlow.value = query
    }

    fun onRequestDelete(item: ObservationWithPersonnel) {
        _uiState.update { it.copy(deleteConfirmTarget = item) }
    }

    fun onDismissDelete() {
        _uiState.update { it.copy(deleteConfirmTarget = null) }
    }

    fun onConfirmDelete() {
        val target = _uiState.value.deleteConfirmTarget ?: return
        viewModelScope.launch {
            runCatching { observationRepository.softDelete(target.observation.id) }
                .onSuccess {
                    _uiState.update {
                        it.copy(deleteConfirmTarget = null, lastDeletedId = target.observation.id)
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(deleteConfirmTarget = null, errorMessage = err.message) }
                }
        }
    }

    fun onUndoDelete(id: UUID) {
        viewModelScope.launch {
            runCatching { observationRepository.restore(id) }
                .onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun onClearLastDeleted() {
        _uiState.update { it.copy(lastDeletedId = null) }
    }

    class Factory(
        private val observationRepository: ObservationRepository,
        private val settingsRepository: SettingsRepository,
        private val timeProvider: TimeProvider
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            HistoryViewModel(observationRepository, settingsRepository, timeProvider) as T
    }
}
