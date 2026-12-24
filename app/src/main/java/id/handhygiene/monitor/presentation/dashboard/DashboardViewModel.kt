package id.handhygiene.monitor.presentation.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.handhygiene.monitor.domain.calculator.ComplianceCalculator
import id.handhygiene.monitor.domain.calculator.ComplianceReport
import id.handhygiene.monitor.domain.calculator.RoomCompliance
import id.handhygiene.monitor.domain.model.Profession
import id.handhygiene.monitor.domain.model.ReportPeriodType
import id.handhygiene.monitor.domain.model.TimeRange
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

data class DashboardUiState(
    val selectedPeriod: ReportPeriodType = ReportPeriodType.TODAY,
    val selectedProfession: String = Profession.DOCTOR.labelId,
    val selectedRoom: String? = null,
    val availableRooms: List<String> = emptyList(),
    val roomSummaries: List<RoomCompliance> = emptyList(),
    val customStart: LocalDate = LocalDate.now(),
    val customEnd: LocalDate = LocalDate.now(),
    val periodLabel: String = "",
    val report: ComplianceReport? = null,
    val professionReports: Map<String, ComplianceReport> = emptyMap(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val showCustomDialog: Boolean = false
)

private data class PeriodSelection(
    val type: ReportPeriodType,
    val customStart: LocalDate,
    val customEnd: LocalDate,
    val zoneId: ZoneId,
    val refreshToken: Long,
    val selectedRoom: String?
)

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModel(
    private val observationRepository: ObservationRepository,
    private val settingsRepository: SettingsRepository,
    private val timeProvider: TimeProvider
) : ViewModel() {

    private val initialZone = ZoneId.of("Asia/Jakarta")
    private val todayInit = timeProvider.today(initialZone)

    private val periodTypeFlow = MutableStateFlow(ReportPeriodType.TODAY)
    private val customRangeFlow = MutableStateFlow(todayInit to todayInit)
    private val zoneFlow = MutableStateFlow(initialZone)
    private val refreshFlow = MutableStateFlow(0L)
    private val selectedRoomFlow = MutableStateFlow<String?>(null)

    private val _uiState = MutableStateFlow(
        DashboardUiState(customStart = todayInit, customEnd = todayInit)
    )
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            settingsRepository.settingsFlow.collect { settings ->
                zoneFlow.value = PeriodBoundaryCalculator.safeZoneId(settings.timeZoneId)
            }
        }

        viewModelScope.launch {
            combine(periodTypeFlow, customRangeFlow, zoneFlow, refreshFlow, selectedRoomFlow) { type, custom, zone, token, room ->
                PeriodSelection(type, custom.first, custom.second, zone, token, room)
            }
                .flatMapLatest { sel ->
                    val referenceDate = timeProvider.today(sel.zoneId)
                    val range: TimeRange = PeriodBoundaryCalculator.calculate(
                        periodType = sel.type,
                        referenceDate = referenceDate,
                        zoneId = sel.zoneId,
                        customStart = sel.customStart,
                        customEnd = sel.customEnd
                    )
                    observationRepository.observeInRange(range).combine(MutableStateFlow(range to sel)) { rows, pair ->
                        Triple(rows, pair.first, pair.second)
                    }
                }
                .catch { err ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = err.message) }
                }
                .collect { (rows, range, sel) ->
                    val allRoomsReport = ComplianceCalculator.calculate(rows, range, sel.zoneId)
                    val distinctRooms = ComplianceCalculator.extractDistinctRooms(rows)
                    val scopedReport = ComplianceCalculator.calculateForRoom(rows, sel.selectedRoom, range, sel.zoneId)
                    val perProfession = scopedReport.byProfession.associate { pc ->
                        pc.label to ComplianceCalculator.calculateForRoom(
                            records = rows.filter {
                                it.observation.profession == pc.profession &&
                                    pc.profession.displayLabel(it.observation.professionDetail)
                                        .equals(pc.label, ignoreCase = true)
                            },
                            roomLabel = sel.selectedRoom,
                            timeRange = range,
                            zoneId = sel.zoneId
                        )
                    }
                    _uiState.update {
                        it.copy(
                            selectedPeriod = sel.type,
                            selectedRoom = sel.selectedRoom,
                            availableRooms = distinctRooms,
                            roomSummaries = allRoomsReport.byRoom,
                            customStart = sel.customStart,
                            customEnd = sel.customEnd,
                            periodLabel = PeriodBoundaryCalculator.formatPeriodLabel(range),
                            report = scopedReport,
                            professionReports = perProfession,
                            selectedProfession = it.selectedProfession.takeIf { key -> key in perProfession }
                                ?: Profession.DOCTOR.labelId,
                            isLoading = false,
                            errorMessage = null
                        )
                    }
                }
        }
    }

    fun onRefreshDateBoundary() {
        refreshFlow.value = System.nanoTime()
    }

    fun onPeriodSelected(period: ReportPeriodType) {
        if (period == ReportPeriodType.CUSTOM) {
            _uiState.update { it.copy(showCustomDialog = true) }
        } else {
            periodTypeFlow.value = period
        }
    }

    fun onRoomSelected(room: String?) {
        selectedRoomFlow.value = room
    }

    fun onProfessionTabSelected(profession: String) {
        _uiState.update { it.copy(selectedProfession = profession) }
    }

    fun onDismissCustomDialog() {
        _uiState.update { it.copy(showCustomDialog = false) }
    }

    fun onApplyCustomRange(start: LocalDate, end: LocalDate) {
        customRangeFlow.value = start to end
        periodTypeFlow.value = ReportPeriodType.CUSTOM
        _uiState.update { it.copy(showCustomDialog = false) }
    }

    class Factory(
        private val observationRepository: ObservationRepository,
        private val settingsRepository: SettingsRepository,
        private val timeProvider: TimeProvider
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            DashboardViewModel(observationRepository, settingsRepository, timeProvider) as T
    }
}
