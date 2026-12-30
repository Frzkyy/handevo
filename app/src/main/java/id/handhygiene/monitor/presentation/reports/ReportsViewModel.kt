package id.handhygiene.monitor.presentation.reports

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.handhygiene.monitor.data.exporter.ReportExporter
import id.handhygiene.monitor.data.logging.ErrorLogStore
import id.handhygiene.monitor.domain.calculator.ComplianceCalculator
import id.handhygiene.monitor.domain.calculator.ComplianceReport
import id.handhygiene.monitor.domain.model.AppSettings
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

sealed interface ExportStatus {
    data object Idle : ExportStatus
    data object Exporting : ExportStatus
    data class Saved(val fileName: String) : ExportStatus
    data class Shared(val fileName: String) : ExportStatus
    data class ReadyToShare(val fileName: String, val shareUri: Uri) : ExportStatus
    data object Cancelled : ExportStatus
    data class Error(val message: String) : ExportStatus
}

data class ReportsUiState(
    val selectedPeriod: ReportPeriodType = ReportPeriodType.THIS_MONTH,
    val customStart: LocalDate = LocalDate.now(),
    val customEnd: LocalDate = LocalDate.now(),
    val periodLabel: String = "",
    val report: ComplianceReport? = null,
    val settings: AppSettings = AppSettings(),
    val isLoading: Boolean = true,
    val showCustomDialog: Boolean = false,
    val exportStatus: ExportStatus = ExportStatus.Idle
)

@OptIn(ExperimentalCoroutinesApi::class)
class ReportsViewModel(
    private val observationRepository: ObservationRepository,
    private val settingsRepository: SettingsRepository,
    private val reportExporter: ReportExporter,
    private val errorLogStore: ErrorLogStore,
    private val timeProvider: TimeProvider
) : ViewModel() {

    private val initialZone = ZoneId.of("Asia/Jakarta")
    private val todayInit = timeProvider.today(initialZone)

    private val periodTypeFlow = MutableStateFlow(ReportPeriodType.THIS_MONTH)
    private val customRangeFlow = MutableStateFlow(todayInit to todayInit)
    private val settingsFlow = MutableStateFlow(AppSettings())
    private val refreshFlow = MutableStateFlow(0L)
    @Volatile
    private var currentRange: TimeRange =
        PeriodBoundaryCalculator.calculate(ReportPeriodType.THIS_MONTH, todayInit, initialZone)

    private val _uiState = MutableStateFlow(
        ReportsUiState(customStart = todayInit, customEnd = todayInit)
    )
    val uiState: StateFlow<ReportsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            settingsRepository.settingsFlow.collect { s ->
                settingsFlow.value = s
                _uiState.update { it.copy(settings = s) }
            }
        }

        viewModelScope.launch {
            combine(periodTypeFlow, customRangeFlow, settingsFlow, refreshFlow) { type, custom, settings, _ ->
                Triple(type, custom, settings)
            }
                .flatMapLatest { (type, custom, settings) ->
                    val zone = PeriodBoundaryCalculator.safeZoneId(settings.timeZoneId)
                    val refDate = timeProvider.today(zone)
                    val range = PeriodBoundaryCalculator.calculate(
                        periodType = type,
                        referenceDate = refDate,
                        zoneId = zone,
                        customStart = custom.first,
                        customEnd = custom.second
                    )
                    currentRange = range
                    observationRepository.observeInRange(range)
                        .combine(MutableStateFlow(range to zone)) { rows, pair ->
                            Result.success(Triple(rows, pair.first, pair.second))
                        }
                        .catch { err ->
                            emit(Result.failure(err))
                        }
                }
                .collect { result ->
                    result.onFailure { err ->
                        errorLogStore.record("ReportsViewModel.observe", err)
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                exportStatus = ExportStatus.Error("Gagal memuat pratinjau laporan. Lihat detail di Debug Mode.")
                            )
                        }
                        return@collect
                    }
                    val (rows, range, zone) = result.getOrThrow()
                    val report = ComplianceCalculator.calculate(rows, range, zone)
                    _uiState.update {
                        it.copy(
                            selectedPeriod = range.periodType,
                            periodLabel = PeriodBoundaryCalculator.formatPeriodLabel(range),
                            report = report,
                            isLoading = false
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
            _uiState.update { it.copy(exportStatus = ExportStatus.Idle) }
        }
    }

    fun onDismissCustomDialog() {
        _uiState.update { it.copy(showCustomDialog = false) }
    }

    fun onApplyCustomRange(start: LocalDate, end: LocalDate) {
        customRangeFlow.value = start to end
        periodTypeFlow.value = ReportPeriodType.CUSTOM
        _uiState.update {
            it.copy(customStart = start, customEnd = end, showCustomDialog = false, exportStatus = ExportStatus.Idle)
        }
    }

    fun suggestedFileName(): String = reportExporter.suggestedFileName(settingsFlow.value)

    fun onSaveDestinationSelected(uri: Uri?) {
        if (uri == null) {
            _uiState.update { it.copy(exportStatus = ExportStatus.Cancelled) }
            return
        }
        val rangeSnapshot = currentRange
        val settingsSnapshot = settingsFlow.value
        _uiState.update { it.copy(exportStatus = ExportStatus.Exporting) }

        viewModelScope.launch {
            runCatching {
                reportExporter.writeReportToUri(uri, rangeSnapshot, settingsSnapshot)
            }.onSuccess { result ->
                _uiState.update { it.copy(exportStatus = ExportStatus.Saved(result.fileName)) }
            }.onFailure { err ->
                errorLogStore.record("ReportsViewModel.onSaveDestinationSelected", err)
                _uiState.update {
                    it.copy(
                        exportStatus = ExportStatus.Error(
                            "File tidak dapat disimpan. Periksa lokasi penyimpanan atau lihat detail di Debug Mode."
                        )
                    )
                }
            }
        }
    }

    fun onGenerateForShare() {
        val rangeSnapshot = currentRange
        val settingsSnapshot = settingsFlow.value
        _uiState.update { it.copy(exportStatus = ExportStatus.Exporting) }

        viewModelScope.launch {
            runCatching {
                reportExporter.generateTempReport(rangeSnapshot, settingsSnapshot)
            }.onSuccess { result ->
                _uiState.update {
                    it.copy(exportStatus = ExportStatus.ReadyToShare(result.fileName, result.shareUri))
                }
            }.onFailure { err ->
                errorLogStore.record("ReportsViewModel.onGenerateForShare", err)
                _uiState.update {
                    it.copy(
                        exportStatus = ExportStatus.Error(
                            "Gagal menyiapkan file Excel untuk dibagikan. Lihat detail di Debug Mode."
                        )
                    )
                }
            }
        }
    }

    fun onShareLaunched(fileName: String) {
        _uiState.update { it.copy(exportStatus = ExportStatus.Shared(fileName)) }
    }

    fun onExportError(message: String) {
        _uiState.update { it.copy(exportStatus = ExportStatus.Error(message)) }
    }

    fun onClearStatus() {
        _uiState.update { it.copy(exportStatus = ExportStatus.Idle) }
    }

    class Factory(
        private val observationRepository: ObservationRepository,
        private val settingsRepository: SettingsRepository,
        private val reportExporter: ReportExporter,
        private val errorLogStore: ErrorLogStore,
        private val timeProvider: TimeProvider
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            ReportsViewModel(observationRepository, settingsRepository, reportExporter, errorLogStore, timeProvider) as T
    }
}
