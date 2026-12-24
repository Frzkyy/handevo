package id.handhygiene.monitor.presentation.monitoring

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.handhygiene.monitor.domain.calculator.ComplianceCalculator
import id.handhygiene.monitor.domain.identity.IdentityResolutionResult
import id.handhygiene.monitor.domain.identity.MatchCandidate
import id.handhygiene.monitor.domain.identity.MatchType
import id.handhygiene.monitor.domain.identity.NameMatcher
import id.handhygiene.monitor.domain.model.GloveUsage
import id.handhygiene.monitor.domain.model.HandHygieneMethod
import id.handhygiene.monitor.domain.model.PersonnelIdentity
import id.handhygiene.monitor.domain.model.Profession
import id.handhygiene.monitor.domain.model.ReportPeriodType
import id.handhygiene.monitor.domain.model.WhoMoment
import id.handhygiene.monitor.domain.repository.ObservationRepository
import id.handhygiene.monitor.domain.repository.PersonnelRepository
import id.handhygiene.monitor.domain.repository.SaveObservationBatchCommand
import id.handhygiene.monitor.domain.repository.SaveObservationBatchItem
import id.handhygiene.monitor.domain.repository.SaveObservationCommand
import id.handhygiene.monitor.domain.repository.SettingsRepository
import id.handhygiene.monitor.domain.time.PeriodBoundaryCalculator
import id.handhygiene.monitor.domain.time.TimeProvider
import id.handhygiene.monitor.domain.validation.MomentEvaluationInput
import id.handhygiene.monitor.domain.validation.ObservationDraft
import id.handhygiene.monitor.domain.validation.ObservationEvaluationDraft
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

data class RecapMomentEntry(
    val moment: WhoMoment,
    val methodLabel: String,
    val glovesLabel: String?,
    val isCompliant: Boolean,
    val reasonIfNonCompliant: String?
)

data class ObservationRecap(
    val professionLabel: String,
    val nameLabel: String,
    val isEditMode: Boolean,
    val overallCompliant: Boolean,
    val compliantMomentsCount: Int,
    val entries: List<RecapMomentEntry>,
    val notes: String
)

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
    // Per-moment state for New Observation mode (M1..M5)
    val momentInputs: Map<WhoMoment, MomentEvaluationInput> = WhoMoment.entries.associateWith { MomentEvaluationInput() },
    // Single-record state for Edit mode
    val moment: WhoMoment? = null,
    val performed: Boolean? = null,
    val method: HandHygieneMethod? = null,
    val glovesUsed: GloveUsage? = null,
    val notes: String = "",
    val isLoadingEdit: Boolean = false,
    val isSaving: Boolean = false,
    val showRecapDialog: Boolean = false,
    val recap: ObservationRecap? = null,
    val lastSavedSummary: String? = null,
    val validationErrors: List<ValidationError> = emptyList(),
    val errorMessage: String? = null,
    val activeZoneId: ZoneId = ZoneId.of("Asia/Jakarta"),
    val availablePersonnel: List<PersonnelIdentity> = emptyList(),
    val isPersonnelPickerOpen: Boolean = false,
    val personnelPickerQuery: String = ""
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
                    observationRepository.observeInRange(range).map { rows ->
                        ComplianceCalculator.groupIntoSessions(rows).size
                    }
                }
                .collect { count ->
                    _uiState.update { it.copy(todayObservationCount = count) }
                }
        }

        viewModelScope.launch {
            personnelRepository.observeSummaries(
                query = "",
                professionFilter = null,
                includeInactive = false
            ).collect { summaries ->
                _uiState.update { it.copy(availablePersonnel = summaries.map { s -> s.identity }) }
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
                            it.copy(isLoadingEdit = false, errorMessage = "Observasi tidak ditemukan.")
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
                    _uiState.update { it.copy(isLoadingEdit = false, errorMessage = err.message) }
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
                nameSelection = if (changed && state.nameSelection is NameSelectionState.SelectedExisting) {
                    NameSelectionState.Idle
                } else state.nameSelection,
                rejectedCandidateIds = if (changed) emptySet() else state.rejectedCandidateIds,
                matchResult = if (changed) IdentityResolutionResult.BlankInput else state.matchResult,
                validationErrors = state.validationErrors.filterNot {
                    it is ValidationError.ProfessionRequired || it is ValidationError.ProfessionDetailRequired
                },
                lastSavedSummary = null,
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
        _uiState.update { state ->
            state.copy(
                professionDetail = trimmed,
                validationErrors = state.validationErrors.filterNot { it is ValidationError.ProfessionDetailRequired }
            )
        }
    }

    fun onNameInputChanged(value: String) {
        val limited = value.take(ObservationValidator.MAX_NAME_LENGTH)
        val profession = _uiState.value.profession
        _uiState.update { state ->
            state.copy(
                nameInput = limited,
                nameSelection = NameSelectionState.Idle,
                rejectedCandidateIds = emptySet(),
                matchResult = if (limited.isBlank()) IdentityResolutionResult.BlankInput else state.matchResult,
                validationErrors = state.validationErrors.filterNot { it is ValidationError.NameConfirmationRequired },
                lastSavedSummary = null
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
            delay(80)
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
        val aliasToConfirm = raw.takeIf {
            it.isNotEmpty() && candidate.matchType != MatchType.PREFIX_AUTOCOMPLETE
        }
        matchJob?.cancel()
        _uiState.update { state ->
            state.copy(
                nameInput = candidate.identity.displayName,
                professionDetail = if (candidate.identity.profession == Profession.OTHER &&
                    !candidate.identity.professionDetail.isNullOrBlank()
                ) {
                    candidate.identity.professionDetail
                } else state.professionDetail,
                nameSelection = NameSelectionState.SelectedExisting(
                    identity = candidate.identity,
                    rawAliasToConfirm = aliasToConfirm
                ),
                matchResult = IdentityResolutionResult.BlankInput,
                validationErrors = state.validationErrors.filterNot {
                    it is ValidationError.NameConfirmationRequired || it is ValidationError.ProfessionDetailRequired
                }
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

    fun onOpenPersonnelPicker() {
        _uiState.update { it.copy(isPersonnelPickerOpen = true, personnelPickerQuery = "") }
    }

    fun onDismissPersonnelPicker() {
        _uiState.update { it.copy(isPersonnelPickerOpen = false, personnelPickerQuery = "") }
    }

    fun onPersonnelPickerQueryChanged(query: String) {
        _uiState.update { it.copy(personnelPickerQuery = query) }
    }

    fun onSelectFromPicker(identity: PersonnelIdentity) {
        matchJob?.cancel()
        _uiState.update { state ->
            state.copy(
                profession = identity.profession,
                professionDetail = if (identity.profession == Profession.OTHER) {
                    identity.professionDetail.orEmpty()
                } else "",
                nameInput = identity.displayName,
                nameSelection = NameSelectionState.SelectedExisting(
                    identity = identity,
                    rawAliasToConfirm = null
                ),
                matchResult = IdentityResolutionResult.BlankInput,
                rejectedCandidateIds = emptySet(),
                isPersonnelPickerOpen = false,
                personnelPickerQuery = "",
                validationErrors = state.validationErrors.filterNot {
                    it is ValidationError.ProfessionRequired ||
                        it is ValidationError.ProfessionDetailRequired ||
                        it is ValidationError.NameConfirmationRequired
                }
            )
        }
    }

    // Per-moment handlers for New Observation mode (Step 3)
    fun onMomentMethodSelected(moment: WhoMoment, method: HandHygieneMethod) {
        _uiState.update { state ->
            val current = state.momentInputs[moment] ?: MomentEvaluationInput()
            val updatedMap = state.momentInputs + (moment to current.copy(method = method))
            state.copy(
                momentInputs = updatedMap,
                validationErrors = state.validationErrors.filterNot {
                    it is ValidationError.MomentSelectionIncomplete && it.moment == moment
                },
                lastSavedSummary = null
            )
        }
    }

    fun onMoment3GlovesSelected(glovesUsage: GloveUsage) {
        _uiState.update { state ->
            val moment = WhoMoment.AFTER_BODY_FLUID_EXPOSURE_RISK
            val current = state.momentInputs[moment] ?: MomentEvaluationInput()
            val updatedMap = state.momentInputs + (moment to current.copy(glovesUsed = glovesUsage))
            state.copy(
                momentInputs = updatedMap,
                validationErrors = state.validationErrors.filterNot { it is ValidationError.Moment3GlovesRequired },
                lastSavedSummary = null
            )
        }
    }

    // Single-record handlers for Edit mode
    fun onMomentSelected(moment: WhoMoment) {
        _uiState.update { state ->
            state.copy(
                moment = moment,
                validationErrors = state.validationErrors.filterNot { it is ValidationError.MomentRequired },
                lastSavedSummary = null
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
                lastSavedSummary = null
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
                lastSavedSummary = null
            )
        }
    }

    fun onGlovesSelected(glovesUsage: GloveUsage) {
        _uiState.update { state ->
            state.copy(
                glovesUsed = glovesUsage,
                validationErrors = state.validationErrors.filterNot {
                    it is ValidationError.GlovesRequired || it is ValidationError.Moment3GlovesRequired
                },
                lastSavedSummary = null
            )
        }
    }

    fun onNotesChanged(value: String) {
        _uiState.update { state ->
            state.copy(
                notes = value,
                validationErrors = state.validationErrors.filterNot { it is ValidationError.NotesTooLong },
                lastSavedSummary = null
            )
        }
    }

    fun onRequestSaveRecap() {
        val state = _uiState.value
        if (state.isSaving) return

        val nameConfirmedOrSkipped = when (state.nameSelection) {
            is NameSelectionState.SelectedExisting,
            is NameSelectionState.CreateNew,
            is NameSelectionState.Skipped -> true
            is NameSelectionState.Idle -> state.nameInput.isBlank()
        }

        val isEdit = state.editingObservationId != null
        val validation = if (isEdit) {
            ObservationValidator.validate(
                ObservationDraft(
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
            )
        } else {
            ObservationValidator.validateEvaluation(
                ObservationEvaluationDraft(
                    profession = state.profession,
                    professionDetail = state.professionDetail,
                    nameInput = state.nameInput,
                    nameConfirmedOrSkipped = nameConfirmedOrSkipped,
                    moments = state.momentInputs,
                    notes = state.notes
                )
            )
        }

        if (validation is ValidationResult.Invalid) {
            _uiState.update {
                it.copy(validationErrors = validation.errors, errorMessage = null, lastSavedSummary = null)
            }
            return
        }

        val prof = state.profession ?: return
        val profLabel = if (prof == Profession.OTHER && state.professionDetail.isNotBlank()) {
            "${prof.labelId} (${state.professionDetail.trim()})"
        } else prof.labelId
        val nameLabel = when (val sel = state.nameSelection) {
            is NameSelectionState.SelectedExisting -> "${sel.identity.displayName} (tersimpan)"
            is NameSelectionState.CreateNew -> "${sel.displayName} (orang baru)"
            is NameSelectionState.Skipped, is NameSelectionState.Idle -> "Tanpa nama"
        }

        val recap = if (isEdit) {
            val m = state.moment ?: return
            val performed = state.performed ?: return
            val method = if (performed) state.method ?: return else HandHygieneMethod.NOT_APPLICABLE
            val gloves = if (m.requiresGloves) state.glovesUsed ?: GloveUsage.NO else GloveUsage.NOT_APPLICABLE
            val compliant = performed && (!m.requiresGloves || gloves == GloveUsage.YES)
            val reason = when {
                !performed -> "Metode: Tidak"
                m.requiresGloves && gloves != GloveUsage.YES -> "Tidak memakai sarung tangan"
                else -> null
            }
            ObservationRecap(
                professionLabel = profLabel,
                nameLabel = nameLabel,
                isEditMode = true,
                overallCompliant = compliant,
                compliantMomentsCount = if (compliant) 1 else 0,
                entries = listOf(
                    RecapMomentEntry(
                        moment = m,
                        methodLabel = method.labelId,
                        glovesLabel = if (m.requiresGloves) gloves.labelId else null,
                        isCompliant = compliant,
                        reasonIfNonCompliant = reason
                    )
                ),
                notes = state.notes.trim()
            )
        } else {
            val entries = WhoMoment.entries.map { m ->
                val input = state.momentInputs[m] ?: MomentEvaluationInput()
                val chosenMethod = input.method ?: HandHygieneMethod.NOT_APPLICABLE
                val chosenGloves = if (m.requiresGloves) input.glovesUsed else null
                val methodOk = chosenMethod != HandHygieneMethod.NOT_APPLICABLE
                val glovesOk = !m.requiresGloves || chosenGloves == GloveUsage.YES
                val ok = methodOk && glovesOk
                val reason = when {
                    !methodOk && !glovesOk -> "Tidak cuci tangan & tanpa sarung tangan"
                    !methodOk -> "Memilih Tidak"
                    !glovesOk -> "Tanpa sarung tangan"
                    else -> null
                }
                RecapMomentEntry(
                    moment = m,
                    methodLabel = chosenMethod.labelId,
                    glovesLabel = chosenGloves?.labelId,
                    isCompliant = ok,
                    reasonIfNonCompliant = reason
                )
            }
            val compliantCount = entries.count { it.isCompliant }
            ObservationRecap(
                professionLabel = profLabel,
                nameLabel = nameLabel,
                isEditMode = false,
                overallCompliant = compliantCount == WhoMoment.entries.size,
                compliantMomentsCount = compliantCount,
                entries = entries,
                notes = state.notes.trim()
            )
        }

        _uiState.update {
            it.copy(
                validationErrors = emptyList(),
                errorMessage = null,
                showRecapDialog = true,
                recap = recap
            )
        }
    }

    fun onDismissRecap() {
        _uiState.update { it.copy(showRecapDialog = false) }
    }

    fun onConfirmSave(onEditFinished: () -> Unit = {}) {
        val state = _uiState.value
        if (state.isSaving) return
        val profession = state.profession ?: return

        val (personnelId, createNewName, aliasToConfirm, observedNameInput) = when (val sel = state.nameSelection) {
            is NameSelectionState.SelectedExisting ->
                Quad(sel.identity.id, null, sel.rawAliasToConfirm, state.nameInput.trim().ifEmpty { sel.identity.displayName })
            is NameSelectionState.CreateNew ->
                Quad(null, sel.displayName, null, sel.displayName)
            is NameSelectionState.Skipped, is NameSelectionState.Idle ->
                Quad(null, null, null, null)
        }

        _uiState.update { it.copy(isSaving = true, showRecapDialog = false, errorMessage = null) }

        viewModelScope.launch {
            if (state.editingObservationId != null) {
                val moment = state.moment ?: return@launch
                val performed = state.performed ?: return@launch
                val method = if (performed) state.method ?: return@launch else HandHygieneMethod.NOT_APPLICABLE
                val gloves = if (moment.requiresGloves) state.glovesUsed ?: GloveUsage.NO else GloveUsage.NOT_APPLICABLE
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
                        _uiState.update {
                            it.copy(isSaving = false, lastSavedSummary = "Perubahan observasi berhasil disimpan.")
                        }
                        onEditFinished()
                    }
                    .onFailure { err ->
                        _uiState.update {
                            it.copy(isSaving = false, errorMessage = err.message ?: "Perubahan gagal disimpan.")
                        }
                    }
            } else {
                val items = WhoMoment.entries.map { m ->
                    val input = state.momentInputs[m] ?: MomentEvaluationInput()
                    val method = input.method ?: return@launch
                    val performed = method != HandHygieneMethod.NOT_APPLICABLE
                    val gloves = if (m.requiresGloves) {
                        input.glovesUsed ?: return@launch
                    } else {
                        GloveUsage.NOT_APPLICABLE
                    }
                    SaveObservationBatchItem(
                        moment = m,
                        handHygienePerformed = performed,
                        method = method,
                        glovesUsed = gloves
                    )
                }

                val batchCommand = SaveObservationBatchCommand(
                    personnelId = personnelId,
                    createNewPersonnelName = createNewName,
                    confirmAliasForExistingId = aliasToConfirm,
                    profession = profession,
                    professionDetail = state.professionDetail.takeIf { profession == Profession.OTHER },
                    observedNameInput = observedNameInput,
                    observedAt = timeProvider.now(),
                    items = items,
                    glovesUsed = GloveUsage.NOT_APPLICABLE,
                    notes = state.notes
                )

                runCatching { observationRepository.saveObservationsBatch(batchCommand) }
                    .onSuccess { saved ->
                        val okCount = saved.count { it.isCompliant }
                        val allFive = okCount == WhoMoment.entries.size
                        val statusText = if (allFive) {
                            "PATUH (5/5)"
                        } else {
                            "TIDAK PATUH ($okCount/5 momen patuh)"
                        }
                        _uiState.update { prev ->
                            MonitoringUiState(
                                todayObservationCount = prev.todayObservationCount,
                                lastSavedSummary = "1 evaluasi tersimpan: $statusText.",
                                activeZoneId = prev.activeZoneId,
                                availablePersonnel = prev.availablePersonnel
                            )
                        }
                    }
                    .onFailure { err ->
                        _uiState.update {
                            it.copy(
                                isSaving = false,
                                errorMessage = err.message ?: "Observasi gagal disimpan. Tidak ada data yang berubah."
                            )
                        }
                    }
            }
        }
    }

    fun onDismissSuccessBanner() {
        _uiState.update { it.copy(lastSavedSummary = null) }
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
