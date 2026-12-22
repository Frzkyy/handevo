package id.handhygiene.monitor.presentation.monitoring

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.handhygiene.monitor.domain.identity.IdentityResolutionResult
import id.handhygiene.monitor.domain.identity.MatchCandidate
import id.handhygiene.monitor.domain.identity.NameMatcher
import id.handhygiene.monitor.domain.model.GloveUsage
import id.handhygiene.monitor.domain.model.HandHygieneMethod
import id.handhygiene.monitor.domain.model.PersonnelIdentity
import id.handhygiene.monitor.domain.model.Profession
import id.handhygiene.monitor.domain.model.ReportPeriodType
import id.handhygiene.monitor.domain.model.WhoMoment
import id.handhygiene.monitor.domain.repository.ObservationRepository
import id.handhygiene.monitor.domain.repository.PersonnelRepository
import id.handhygiene.monitor.domain.repository.SaveObservationCommand
import id.handhygiene.monitor.domain.repository.SettingsRepository
import id.handhygiene.monitor.domain.time.PeriodBoundaryCalculator
import id.handhygiene.monitor.domain.time.TimeProvider
import id.handhygiene.monitor.domain.validation.ObservationDraft
import id.handhygiene.monitor.domain.validation.ObservationValidator
import id.handhygiene.monitor.domain.validation.ValidationError
import id.handhygiene.monitor.domain.validation.ValidationResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

sealed interface NameSelectionState {
    data object Idle : NameSelectionState
    data object Skipped : NameSelectionState
    data class SelectedExisting(
        val identity: PersonnelIdentity,
        val rawAliasToConfirm: String?
    ) : NameSelectionState
    data class CreateNew(val displayName: String) : NameSelectionState
}

data class MonitoringUiState(
    val editingObservationId: UUID? = null,
    val originalObservedAt: Instant? = null,
    val originalDateLabel: String? = null,
    val todayObservationCount: Int = 0,
    val profession: Profession? = null,
    val professionDetail: String = "",
    val nameInput: String = "",
    val nameSelection: NameSelectionState = NameSelectionState.Idle,
    val matchResult: IdentityResolutionResult = IdentityResolutionResult.BlankInput,
    val rejectedCandidateIds: Set<UUID> = emptySet(),
    val moment: WhoMoment? = null,
    val performed: Boolean? = null,
    val method: HandHygieneMethod? = null,
    val glovesUsed: GloveUsage? = null,
    val notes: String = "",
    val isLoadingEdit: Boolean = false,
    val isSaving: Boolean = false,
    val saveSuccessMessage: Boolean = false,
    val validationErrors: List<ValidationError> = emptyList(),
    val errorMessage: String? = null,
    val activeZoneId: ZoneId = ZoneId.of("Asia/Jakarta")
)

@OptIn(ExperimentalCoroutinesApi::class)
class MonitoringViewModel(
    private val observationRepository: ObservationRepository,
    private val personnelRepository: PersonnelRepository,
    private val settingsRepository: SettingsRepository,
    private val nameMatcher: NameMatcher,
    private val timeProvider: TimeProvider,
    private val editObservationId: UUID? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(MonitoringUiState(editingObservationId = editObservationId))
    val uiState: StateFlow<MonitoringUiState> = _uiState.asStateFlow()

    private val currentDayTrigger = MutableStateFlow(0L)
    private var matchJob: Job? = null
    private var currentZone: ZoneId = ZoneId.of("Asia/Jakarta")

    init {
        viewModelScope.launch {
            settingsRepository.settingsFlow.collect { settings ->
                currentZone = PeriodBoundaryCalculator.safeZoneId(settings.timeZoneId)
                _uiState.update { it.copy(activeZoneId = currentZone) }
                refreshTodayBoundary()
            }
        }

        viewModelScope.launch {
            currentDayTrigger
                .flatMapLatest {
                    val today = timeProvider.today(currentZone)
                    val range = PeriodBoundaryCalculator.calculate(ReportPeriodType.TODAY, today, currentZone)
                    observationRepository.observeInRange(range).map { it.size }
                }
                .collect { count ->
                    _uiState.update { it.copy(todayObservationCount = count) }
                }
        }

        if (editObservationId != null) {
            loadForEdit(editObservationId)
        }
    }

    fun refreshTodayBoundary() {
        currentDayTrigger.value = System.nanoTime()
    }

    private fun loadForEdit(id: UUID) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingEdit = true, errorMessage = null) }
            runCatching { observationRepository.getById(id) }
                .onSuccess { row ->
                    if (row == null) {
                        _uiState.update {
                            it.copy(
                                isLoadingEdit = false,
                                errorMessage = "Observasi tidak ditemukan."
                            )
                        }
                        return@onSuccess
                    }
                    val obs = row.observation
                    val existingPerson = obs.personnelId?.let { personnelRepository.getById(it) }
                    val selection = when {
                        existingPerson != null -> NameSelectionState.SelectedExisting(
                            identity = existingPerson,
                            rawAliasToConfirm = null
                        )
                        obs.observedNameInput.isNullOrBlank() -> NameSelectionState.Skipped
                        else -> NameSelectionState.Idle
                    }
                    val dateLabel = PeriodBoundaryCalculator.formatLocalDateTime(obs.observedAt, currentZone)
                    _uiState.update {
                        it.copy(
                            isLoadingEdit = false,
                            editingObservationId = obs.id,
                            originalObservedAt = obs.observedAt,
                            originalDateLabel = dateLabel,
                            profession = obs.profession,
                            professionDetail = obs.professionDetail.orEmpty(),
                            nameInput = existingPerson?.displayName ?: obs.observedNameInput.orEmpty(),
                            nameSelection = selection,
                            moment = obs.moment,
                            performed = obs.handHygienePerformed,
                            method = obs.method,
                            glovesUsed = obs.glovesUsed,
                            notes = obs.notes.orEmpty()
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isLoadingEdit = false, errorMessage = err.message)
                    }
                }
        }
    }

    fun onProfessionSelected(profession: Profession) {
        val current = _uiState.value
        val changed = current.profession != profession
        _uiState.update { state ->
            state.copy(
                profession = profession,
                professionDetail = if (profession == Profession.OTHER) state.professionDetail else "",
                // Changing profession resets identity selection so cross-profession links cannot happen.
                nameSelection = if (changed && state.nameSelection is NameSelectionState.SelectedExisting) {
                    NameSelectionState.Idle
                } else state.nameSelection,
                rejectedCandidateIds = if (changed) emptySet() else state.rejectedCandidateIds,
                matchResult = if (changed) IdentityResolutionResult.BlankInput else state.matchResult,
                validationErrors = state.validationErrors.filterNot { it is ValidationError.ProfessionRequired },
                saveSuccessMessage = false,
                errorMessage = null
            )
        }
        if (changed && _uiState.value.nameInput.isNotBlank() &&
            _uiState.value.nameSelection !is NameSelectionState.Skipped
        ) {
            triggerMatch(_uiState.value.nameInput, profession)
        }
    }

    fun onProfessionDetailChanged(value: String) {
        val trimmed = value.take(ObservationValidator.MAX_PROFESSION_DETAIL_LENGTH)
        _uiState.update { it.copy(professionDetail = trimmed) }
    }

    fun onNameInputChanged(value: String) {
        val limited = value.take(ObservationValidator.MAX_NAME_LENGTH)
        val profession = _uiState.value.profession
        _uiState.update { state ->
            state.copy(
                nameInput = limited,
                nameSelection = if (limited.isBlank()) NameSelectionState.Idle else NameSelectionState.Idle,
                rejectedCandidateIds = emptySet(),
                matchResult = if (limited.isBlank()) IdentityResolutionResult.BlankInput else state.matchResult,
                validationErrors = state.validationErrors.filterNot { it is ValidationError.NameConfirmationRequired },
                saveSuccessMessage = false
            )
        }
        if (limited.isNotBlank() && profession != null) {
            triggerMatch(limited, profession)
        } else {
            matchJob?.cancel()
        }
    }

    private fun triggerMatch(input: String, profession: Profession) {
        matchJob?.cancel()
        matchJob = viewModelScope.launch {
            delay(180)
            val result = runCatching { nameMatcher.findCandidates(input, profession) }
                .getOrDefault(IdentityResolutionResult.NoMatch)
            _uiState.update { it.copy(matchResult = result) }
        }
    }

    fun onSkipName() {
        matchJob?.cancel()
        _uiState.update { state ->
            state.copy(
                nameInput = "",
                nameSelection = NameSelectionState.Skipped,
                matchResult = IdentityResolutionResult.BlankInput,
                rejectedCandidateIds = emptySet(),
                validationErrors = state.validationErrors.filterNot { it is ValidationError.NameConfirmationRequired }
            )
        }
    }

    fun onEnableNameEntry() {
        _uiState.update { it.copy(nameSelection = NameSelectionState.Idle) }
    }

    fun onConfirmExistingCandidate(candidate: MatchCandidate) {
        val raw = _uiState.value.nameInput.trim()
        matchJob?.cancel()
        _uiState.update { state ->
            state.copy(
                nameSelection = NameSelectionState.SelectedExisting(
                    identity = candidate.identity,
                    rawAliasToConfirm = raw.takeIf { it.isNotEmpty() }
                ),
                matchResult = IdentityResolutionResult.BlankInput,
                validationErrors = state.validationErrors.filterNot { it is ValidationError.NameConfirmationRequired }
            )
        }
    }

    fun onRejectCandidate(candidate: MatchCandidate) {
        _uiState.update { state ->
            state.copy(rejectedCandidateIds = state.rejectedCandidateIds + candidate.identity.id)
        }
    }

    fun onRegisterAsNewPerson() {
        val cleanName = _uiState.value.nameInput.trim()
        if (cleanName.isEmpty()) return
        matchJob?.cancel()
        _uiState.update { state ->
            state.copy(
                nameSelection = NameSelectionState.CreateNew(cleanName),
                matchResult = IdentityResolutionResult.BlankInput,
                validationErrors = state.validationErrors.filterNot { it is ValidationError.NameConfirmationRequired }
            )
        }
    }

    fun onClearNameSelection() {
        val state = _uiState.value
        _uiState.update {
            it.copy(
                nameSelection = NameSelectionState.Idle,
                rejectedCandidateIds = emptySet()
            )
        }
        if (state.nameInput.isNotBlank() && state.profession != null) {
            triggerMatch(state.nameInput, state.profession)
        }
    }

    fun onMomentSelected(moment: WhoMoment) {
        _uiState.update { state ->
            state.copy(
                moment = moment,
                validationErrors = state.validationErrors.filterNot { it is ValidationError.MomentRequired },
                saveSuccessMessage = false
            )
        }
    }

    fun onPerformedSelected(performed: Boolean) {
        _uiState.update { state ->
            val updatedMethod = when {
                !performed -> HandHygieneMethod.NOT_APPLICABLE
                state.method == HandHygieneMethod.NOT_APPLICABLE -> null
                else -> state.method
            }
            state.copy(
                performed = performed,
                method = updatedMethod,
                validationErrors = state.validationErrors.filterNot {
                    it is ValidationError.PerformedRequired ||
                        it is ValidationError.MethodRequired ||
                        it is ValidationError.MethodMustBeNotApplicable
                },
                saveSuccessMessage = false
            )
        }
    }

    fun onMethodSelected(method: HandHygieneMethod) {
        _uiState.update { state ->
            state.copy(
                method = method,
                validationErrors = state.validationErrors.filterNot {
                    it is ValidationError.MethodRequired || it is ValidationError.MethodMustBeNotApplicable
                },
                saveSuccessMessage = false
            )
        }
    }

    fun onGlovesSelected(glovesUsage: GloveUsage) {
        _uiState.update { state ->
            state.copy(
                glovesUsed = glovesUsage,
                validationErrors = state.validationErrors.filterNot { it is ValidationError.GlovesRequired },
                saveSuccessMessage = false
            )
        }
    }

    fun onNotesChanged(value: String) {
        _uiState.update { state ->
            state.copy(
                notes = value,
                validationErrors = state.validationErrors.filterNot { it is ValidationError.NotesTooLong },
                saveSuccessMessage = false
            )
        }
    }

    fun onSave(onEditFinished: () -> Unit = {}) {
        val state = _uiState.value
        if (state.isSaving) return // Double-submit protection

        val nameConfirmedOrSkipped = when (state.nameSelection) {
            is NameSelectionState.SelectedExisting,
            is NameSelectionState.CreateNew,
            is NameSelectionState.Skipped -> true
            is NameSelectionState.Idle -> state.nameInput.isBlank()
        }

        val draft = ObservationDraft(
            profession = state.profession,
            professionDetail = state.professionDetail,
            nameInput = state.nameInput,
            nameConfirmedOrSkipped = nameConfirmedOrSkipped,
            moment = state.moment,
            performed = state.performed,
            method = state.method,
            glovesUsed = state.glovesUsed,
            notes = state.notes
        )

        val validation = ObservationValidator.validate(draft)
        if (validation is ValidationResult.Invalid) {
            _uiState.update {
                it.copy(validationErrors = validation.errors, errorMessage = null, saveSuccessMessage = false)
            }
            return
        }

        val profession = state.profession ?: return
        val moment = state.moment ?: return
        val performed = state.performed ?: return
        val method = if (performed) state.method ?: return else HandHygieneMethod.NOT_APPLICABLE
        val gloves = state.glovesUsed ?: return

        val (personnelId, createNewName, aliasToConfirm, observedNameInput) = when (val sel = state.nameSelection) {
            is NameSelectionState.SelectedExisting ->
                Quad(sel.identity.id, null, sel.rawAliasToConfirm, state.nameInput.trim().ifEmpty { sel.identity.displayName })
            is NameSelectionState.CreateNew ->
                Quad(null, sel.displayName, null, sel.displayName)
            is NameSelectionState.Skipped, is NameSelectionState.Idle ->
                Quad(null, null, null, null)
        }

        _uiState.update { it.copy(isSaving = true, errorMessage = null, validationErrors = emptyList()) }

        viewModelScope.launch {
            val command = SaveObservationCommand(
                existingId = state.editingObservationId,
                personnelId = personnelId,
                createNewPersonnelName = createNewName,
                confirmAliasForExistingId = aliasToConfirm,
                profession = profession,
                professionDetail = state.professionDetail.takeIf { profession == Profession.OTHER },
                observedNameInput = observedNameInput,
                observedAt = state.originalObservedAt ?: timeProvider.now(),
                moment = moment,
                handHygienePerformed = performed,
                method = method,
                glovesUsed = gloves,
                notes = state.notes
            )

            runCatching { observationRepository.saveObservation(command) }
                .onSuccess {
                    if (state.editingObservationId != null) {
                        _uiState.update { it.copy(isSaving = false, saveSuccessMessage = true) }
                        onEditFinished()
                    } else {
                        // Safe reset: clear selections so stale personnel/moment cannot be saved by mistake.
                        _uiState.update { prev ->
                            MonitoringUiState(
                                todayObservationCount = prev.todayObservationCount,
                                saveSuccessMessage = true,
                                activeZoneId = prev.activeZoneId
                            )
                        }
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            saveSuccessMessage = false,
                            errorMessage = err.message ?: "Observasi gagal disimpan."
                        )
                    }
                }
        }
    }

    fun onDismissSuccessBanner() {
        _uiState.update { it.copy(saveSuccessMessage = false) }
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    class Factory(
        private val observationRepository: ObservationRepository,
        private val personnelRepository: PersonnelRepository,
        private val settingsRepository: SettingsRepository,
        private val nameMatcher: NameMatcher,
        private val timeProvider: TimeProvider,
        private val editObservationId: UUID? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            MonitoringViewModel(
                observationRepository = observationRepository,
                personnelRepository = personnelRepository,
                settingsRepository = settingsRepository,
                nameMatcher = nameMatcher,
                timeProvider = timeProvider,
                editObservationId = editObservationId
            ) as T
    }
}
