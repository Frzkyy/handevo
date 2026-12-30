package id.handhygiene.monitor.presentation.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.handhygiene.monitor.data.logging.ErrorLogStore
import id.handhygiene.monitor.domain.calculator.ComplianceCalculator
import id.handhygiene.monitor.domain.calculator.EvaluationSession
import id.handhygiene.monitor.domain.model.DraftEvaluation
import id.handhygiene.monitor.domain.model.ReportPeriodType
import id.handhygiene.monitor.domain.repository.DraftRepository
import id.handhygiene.monitor.domain.repository.ObservationRepository
import id.handhygiene.monitor.domain.repository.SettingsRepository
import id.handhygiene.monitor.domain.time.PeriodBoundaryCalculator
import id.handhygiene.monitor.domain.time.TimeProvider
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

data class HistoryUiState(
    val selectedDate: LocalDate = LocalDate.now(),
    val todayDate: LocalDate = LocalDate.now(),
    val searchQuery: String = "",
    val drafts: List<DraftEvaluation> = emptyList(),
    val committedSessions: List<EvaluationSession> = emptyList(),
    val totalCount: Int = 0,
    val compliantCount: Int = 0,
    val nonCompliantCount: Int = 0,
    val draftCount: Int = 0,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val deleteDraftTarget: DraftEvaluation? = null,
    val zoneId: ZoneId = ZoneId.of("Asia/Jakarta")
)

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModel(
    private val observationRepository: ObservationRepository,
    private val draftRepository: DraftRepository,
    private val settingsRepository: SettingsRepository,
    private val errorLogStore: ErrorLogStore,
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
                    combine(
                        observationRepository.observeInRange(range),
                        draftRepository.observeInRange(range)
                    ) { rows, drafts ->
                        Result.success(Quad(date, rows, drafts, query))
                    }.catch { err ->
                        emit(Result.failure(err))
                    }
                }
                .collect { result ->
                    result.onFailure { err ->
                        errorLogStore.record("HistoryViewModel", err)
                        _uiState.update { it.copy(isLoading = false, errorMessage = "Gagal memuat riwayat. Lihat detail di Debug Mode.") }
                        return@collect
                    }
                    val (date, allRows, allDrafts, q) = result.getOrThrow()
                    val allSessions = ComplianceCalculator.groupIntoSessions(allRows).sortedByDescending { it.observedAt }
                    val filteredSessions = if (q.isEmpty()) {
                        allSessions
                    } else {
                        allSessions.filter { s ->
                            s.displayName.lowercase().contains(q) ||
                                s.room.lowercase().contains(q) ||
                                s.profession.labelId.lowercase().contains(q) ||
                                s.professionDetail.orEmpty().lowercase().contains(q) ||
                                s.rows.any { it.observation.notes.orEmpty().lowercase().contains(q) }
                        }
                    }
                    val filteredDrafts = if (q.isEmpty()) {
                        allDrafts
                    } else {
                        allDrafts.filter { d ->
                            d.observedNameInput.orEmpty().lowercase().contains(q) ||
                                d.room.orEmpty().lowercase().contains(q) ||
                                d.profession?.labelId.orEmpty().lowercase().contains(q) ||
                                d.professionDetail.orEmpty().lowercase().contains(q) ||
                                d.notes.orEmpty().lowercase().contains(q)
                        }
                    }

                    val compliant = allSessions.count { it.isCompliant }
                    _uiState.update {
                        it.copy(
                            selectedDate = date,
                            todayDate = timeProvider.today(zoneFlow.value),
                            drafts = filteredDrafts,
                            committedSessions = filteredSessions,
                            totalCount = allSessions.size,
                            compliantCount = compliant,
                            nonCompliantCount = allSessions.size - compliant,
                            draftCount = allDrafts.size,
                            isLoading = false,
                            errorMessage = null
                        )
                    }
                }
        }
    }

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
        val today = timeProvider.today(zoneFlow.value)
        if (!selectedDateFlow.value.isBefore(today)) return
        val next = selectedDateFlow.value.plusDays(1)
        followToday = next == today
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

    fun onRequestDeleteDraft(draft: DraftEvaluation) {
        _uiState.update { it.copy(deleteDraftTarget = draft) }
    }

    fun onDismissDeleteDraft() {
        _uiState.update { it.copy(deleteDraftTarget = null) }
    }

    fun onConfirmDeleteDraft() {
        val target = _uiState.value.deleteDraftTarget ?: return
        viewModelScope.launch {
            runCatching { draftRepository.deleteDraft(target.id) }
                .onSuccess { _uiState.update { it.copy(deleteDraftTarget = null) } }
                .onFailure { err ->
                    errorLogStore.record("HistoryViewModel.onConfirmDeleteDraft", err)
                    _uiState.update { it.copy(deleteDraftTarget = null, errorMessage = "Gagal menghapus data sementara.") }
                }
        }
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    class Factory(
        private val observationRepository: ObservationRepository,
        private val draftRepository: DraftRepository,
        private val settingsRepository: SettingsRepository,
        private val errorLogStore: ErrorLogStore,
        private val timeProvider: TimeProvider
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            HistoryViewModel(observationRepository, draftRepository, settingsRepository, errorLogStore, timeProvider) as T
    }
}
