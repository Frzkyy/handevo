package id.handhygiene.monitor.presentation.monitoring

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.handhygiene.monitor.data.logging.ErrorLogStore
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
import id.handhygiene.monitor.domain.repository.DraftRepository
import id.handhygiene.monitor.domain.repository.ObservationRepository
import id.handhygiene.monitor.domain.repository.PersonnelRepository
import id.handhygiene.monitor.domain.repository.SaveDraftCommand
import id.handhygiene.monitor.domain.repository.SaveObservationBatchCommand
import id.handhygiene.monitor.domain.repository.SaveObservationBatchItem
import id.handhygiene.monitor.domain.repository.SettingsRepository
import id.handhygiene.monitor.domain.time.PeriodBoundaryCalculator
import id.handhygiene.monitor.domain.time.TimeProvider
import id.handhygiene.monitor.domain.validation.MomentEvaluationInput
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
    val room: String,
    val nameLabel: String,
    val overallCompliant: Boolean,
    val compliantMomentsCount: Int,
    val entries: List<RecapMomentEntry>,
    val notes: String
)

data class MonitoringUiState(
    val editingDraftId: UUID? = null,
    val originalObservedAt: Instant? = null,
    val originalDateLabel: String? = null,
    val todayObservationCount: Int = 0,
    val profession: Profession? = null,
    val professionDetail: String = "",
    val availableProfessionDetails: List<String> = emptyList(),
    val room: String = "",
    val availableRooms: List<String> = emptyList(),
    val nameInput: String = "",
    val nameSelection: NameSelectionState = NameSelectionState.Idle,
    val matchResult: IdentityResolutionResult = IdentityResolutionResult.BlankInput,
    val rejectedCandidateIds: Set<UUID> = emptySet(),
    val momentInputs: Map<WhoMoment, MomentEvaluationInput> = WhoMoment.entries.associateWith { MomentEvaluationInput() },
    val notes: String = "",
    val isLoadingDraft: Boolean = false,
    val isSaving: Boolean = false,
    val isSavingDraft: Boolean = false,
    val showRecapDialog: Boolean = false,
    val finalizationAcknowledged: Boolean = false,
    val recap: ObservationRecap? = null,
    val lastSavedSummary: String? = null,
    val lastDraftMessage: String? = null,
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
    private val draftRepository: DraftRepository,
    private val personnelRepository: PersonnelRepository,
    private val settingsRepository: SettingsRepository,
    private val nameMatcher: NameMatcher,
    private val errorLogStore: ErrorLogStore,
    private val timeProvider: TimeProvider,
    private val editDraftId: UUID? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(MonitoringUiState(editingDraftId = editDraftId))
    val uiState: StateFlow<MonitoringUiState> = _uiState.asStateFlow()

    private val currentDayTrigger = MutableStateFlow(0L)
    private var matchJob: Job? = null
    private var currentZone: ZoneId = ZoneId.of("Asia/Jakarta")

    init {
        viewModelScope.launch {
            settingsRepository.settingsFlow.collect { settings ->
                currentZone = PeriodBoundaryCalculator.safeZoneId(settings.timeZoneId)
                _uiState.update { state ->
                    state.copy(
                        activeZoneId = currentZone,
                        originalDateLabel = state.originalObservedAt?.let {
                            PeriodBoundaryCalculator.formatLocalDateTime(it, currentZone)
                        } ?: state.originalDateLabel
                    )
                }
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

        viewModelScope.launch {
            observationRepository.observeDistinctRooms().collect { rooms ->
                val cleaned = rooms
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinctBy { it.lowercase() }
                    .sortedBy { it.lowercase() }
                _uiState.update { it.copy(availableRooms = cleaned) }
            }
        }

        viewModelScope.launch {
            observationRepository.observeDistinctProfessionDetails().collect { details ->
                val cleaned = details
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinctBy { it.lowercase() }
                    .sortedBy { it.lowercase() }
                _uiState.update { it.copy(availableProfessionDetails = cleaned) }
            }
        }

        if (editDraftId != null) {
            loadDraft(editDraftId)
        }
    }

    fun refreshTodayBoundary() {
        currentDayTrigger.value = System.nanoTime()
    }

    private fun loadDraft(id: UUID) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingDraft = true, errorMessage = null) }
            runCatching { draftRepository.getById(id) }
                .onSuccess { draft ->
                    if (draft == null) {
                        _uiState.update {
                            it.copy(isLoadingDraft = false, errorMessage = "Draft tidak ditemukan atau sudah disubmit.")
                        }
                        return@onSuccess
                    }
                    val existingPerson = draft.personnelId?.let { personnelRepository.getById(it) }
                    val selection = when {
                        existingPerson != null -> NameSelectionState.SelectedExisting(
                            identity = existingPerson,
                            rawAliasToConfirm = null
                        )
                        else -> NameSelectionState.Idle
                    }
                    val inputs = WhoMoment.entries.associateWith { m ->
                        MomentEvaluationInput(
                            method = draft.methodFor(m),
                            glovesUsed = if (m.requiresGloves) draft.m3Gloves else null
                        )
                    }
                    val loadedName = existingPerson?.displayName ?: draft.observedNameInput.orEmpty()
                    val dateLabel = PeriodBoundaryCalculator.formatLocalDateTime(draft.observedAt, currentZone)
                    _uiState.update {
                        it.copy(
                            isLoadingDraft = false,
                            editingDraftId = draft.id,
                            originalObservedAt = draft.observedAt,
                            originalDateLabel = dateLabel,
                            profession = draft.profession,
                            professionDetail = draft.professionDetail.orEmpty(),
                            room = draft.room.orEmpty(),
                            nameInput = loadedName,
                            nameSelection = selection,
                            momentInputs = inputs,
                            notes = draft.notes.orEmpty()
                        )
                    }
                    if (selection is NameSelectionState.Idle && loadedName.isNotBlank() && draft.profession != null) {
                        triggerMatch(loadedName, draft.profession)
                    }
                }
                .onFailure { err ->
                    errorLogStore.record("MonitoringViewModel.loadDraft", err)
                    _uiState.update { it.copy(isLoadingDraft = false, errorMessage = "Gagal membuka data sementara. Lihat detail di Debug Mode.") }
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
                nameSelection = if (changed && (
                    state.nameSelection is NameSelectionState.SelectedExisting ||
                        state.nameSelection is NameSelectionState.CreateNew
                    )
                ) {
                    NameSelectionState.Idle
                } else state.nameSelection,
                rejectedCandidateIds = if (changed) emptySet() else state.rejectedCandidateIds,
                matchResult = if (changed) IdentityResolutionResult.BlankInput else state.matchResult,
                validationErrors = state.validationErrors.filterNot {
                    it is ValidationError.ProfessionRequired || it is ValidationError.ProfessionDetailRequired
                },
                lastSavedSummary = null,
                lastDraftMessage = null,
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
                validationErrors = state.validationErrors.filterNot { it is ValidationError.ProfessionDetailRequired },
                lastDraftMessage = null
            )
        }
    }

    fun onRoomChanged(value: String) {
        val limited = value.take(ObservationValidator.MAX_ROOM_LENGTH)
        _uiState.update { state ->
            state.copy(
                room = limited,
                validationErrors = state.validationErrors.filterNot { it is ValidationError.RoomRequired },
                lastSavedSummary = null,
                lastDraftMessage = null
            )
        }
    }

    fun onRoomSelectedFromChip(roomName: String) {
        onRoomChanged(roomName.trim())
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
                lastSavedSummary = null,
                lastDraftMessage = null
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
                validationErrors = state.validationErrors.filterNot { it is ValidationError.NameConfirmationRequired },
                lastDraftMessage = null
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
                },
                lastDraftMessage = null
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
                validationErrors = state.validationErrors.filterNot { it is ValidationError.NameConfirmationRequired },
                lastDraftMessage = null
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
        val effectiveProfession = if (identity.profession == Profession.STUDENT) Profession.OTHER else identity.profession
        val effectiveDetail = when (identity.profession) {
            Profession.OTHER -> identity.professionDetail.orEmpty()
            Profession.STUDENT -> identity.professionDetail?.takeIf { it.isNotBlank() } ?: "Mahasiswa"
            else -> ""
        }
        _uiState.update { state ->
            state.copy(
                profession = effectiveProfession,
                professionDetail = effectiveDetail,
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
                },
                lastDraftMessage = null
            )
        }
    }

    fun onMomentMethodSelected(moment: WhoMoment, method: HandHygieneMethod) {
        _uiState.update { state ->
            val current = state.momentInputs[moment] ?: MomentEvaluationInput()
            // Allow tapping the active chip again? Keep selection explicit; just update.
            val updatedMap = state.momentInputs + (moment to current.copy(method = method))
            state.copy(
                momentInputs = updatedMap,
                validationErrors = state.validationErrors.filterNot {
                    it is ValidationError.MomentSelectionIncomplete && it.moment == moment
                },
                lastSavedSummary = null,
                lastDraftMessage = null
            )
        }
    }

    fun onMomentCleared(moment: WhoMoment) {
        _uiState.update { state ->
            state.copy(
                momentInputs = state.momentInputs + (moment to MomentEvaluationInput()),
                lastSavedSummary = null,
                lastDraftMessage = null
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
                lastSavedSummary = null,
                lastDraftMessage = null
            )
        }
    }

    fun onNotesChanged(value: String) {
        _uiState.update { state ->
            state.copy(
                notes = value,
                validationErrors = state.validationErrors.filterNot { it is ValidationError.NotesTooLong },
                lastSavedSummary = null,
                lastDraftMessage = null
            )
        }
    }

    /**
     * Explicit manual **Simpan Draft** (NO auto-save).
     * Allows incomplete forms so observers can continue evaluating 2–3 hours later.
     */
    fun onSaveDraft(onDraftSaved: () -> Unit = {}) {
        val state = _uiState.value
        if (state.isSaving || state.isSavingDraft) return

        if (state.notes.length > ObservationValidator.MAX_NOTES_LENGTH) {
            _uiState.update {
                it.copy(
                    validationErrors = listOf(ValidationError.NotesTooLong(ObservationValidator.MAX_NOTES_LENGTH)),
                    errorMessage = null
                )
            }
            return
        }

        val (personnelId, rawName) = when (val sel = state.nameSelection) {
            is NameSelectionState.SelectedExisting -> sel.identity.id to sel.identity.displayName
            is NameSelectionState.CreateNew -> null to sel.displayName
            is NameSelectionState.Skipped -> null to null
            is NameSelectionState.Idle -> null to state.nameInput.trim().takeIf { it.isNotEmpty() }
        }

        _uiState.update {
            it.copy(isSavingDraft = true, errorMessage = null, validationErrors = emptyList(), lastSavedSummary = null)
        }

        viewModelScope.launch {
            val command = SaveDraftCommand(
                existingDraftId = state.editingDraftId,
                personnelId = personnelId,
                profession = state.profession,
                professionDetail = state.professionDetail.takeIf { state.profession == Profession.OTHER },
                room = state.room.trim().takeIf { it.isNotEmpty() },
                observedNameInput = rawName,
                observedAt = state.originalObservedAt ?: timeProvider.now(),
                m1Method = state.momentInputs[WhoMoment.BEFORE_PATIENT_CONTACT]?.method,
                m2Method = state.momentInputs[WhoMoment.BEFORE_CLEAN_ASEPTIC_PROCEDURE]?.method,
                m3Method = state.momentInputs[WhoMoment.AFTER_BODY_FLUID_EXPOSURE_RISK]?.method,
                m3Gloves = state.momentInputs[WhoMoment.AFTER_BODY_FLUID_EXPOSURE_RISK]?.glovesUsed,
                m4Method = state.momentInputs[WhoMoment.AFTER_PATIENT_CONTACT]?.method,
                m5Method = state.momentInputs[WhoMoment.AFTER_PATIENT_SURROUNDINGS]?.method,
                notes = state.notes
            )

            runCatching { draftRepository.saveDraft(command) }
                .onSuccess { saved ->
                    if (editDraftId != null) {
                        _uiState.update {
                            it.copy(
                                isSavingDraft = false,
                                lastDraftMessage = "Data sementara diperbarui (${saved.filledMomentsCount}/5 momen terisi). Belum dihitung di Beranda/Laporan."
                            )
                        }
                        onDraftSaved()
                    } else {
                        // Reset form cleanly after saving a new draft so observer can start another person.
                        _uiState.update { prev ->
                            MonitoringUiState(
                                todayObservationCount = prev.todayObservationCount,
                                lastDraftMessage = "Tersimpan sementara (${saved.filledMomentsCount}/5 momen terisi). Lanjutkan & edit dari tab Riwayat sebelum di-Finalisasi.",
                                activeZoneId = prev.activeZoneId,
                                availablePersonnel = prev.availablePersonnel,
                                availableRooms = prev.availableRooms,
                                availableProfessionDetails = prev.availableProfessionDetails
                            )
                        }
                    }
                }
                .onFailure { err ->
                    errorLogStore.record("MonitoringViewModel.onSaveDraft", err)
                    _uiState.update {
                        it.copy(
                            isSavingDraft = false,
                            errorMessage = "Draft gagal disimpan. Lihat detail di Debug Mode."
                        )
                    }
                }
        }
    }

    /** Validates all required fields and opens the final Recap confirmation before Commit/Submit. */
    fun onRequestSubmitRecap() {
        val state = _uiState.value
        if (state.isSaving || state.isSavingDraft) return

        val nameConfirmedOrSkipped = when (state.nameSelection) {
            is NameSelectionState.SelectedExisting,
            is NameSelectionState.CreateNew,
            is NameSelectionState.Skipped -> true
            is NameSelectionState.Idle -> state.nameInput.isBlank()
        }

        val validation = ObservationValidator.validateEvaluation(
            ObservationEvaluationDraft(
                profession = state.profession,
                professionDetail = state.professionDetail,
                room = state.room,
                nameInput = state.nameInput,
                nameConfirmedOrSkipped = nameConfirmedOrSkipped,
                moments = state.momentInputs,
                notes = state.notes
            )
        )

        if (validation is ValidationResult.Invalid) {
            _uiState.update {
                it.copy(
                    validationErrors = validation.errors,
                    errorMessage = null,
                    lastSavedSummary = null,
                    lastDraftMessage = null
                )
            }
            return
        }

        val prof = state.profession ?: return
        val profLabel = prof.displayLabel(state.professionDetail)
        val nameLabel = when (val sel = state.nameSelection) {
            is NameSelectionState.SelectedExisting -> "${sel.identity.displayName} (tersimpan)"
            is NameSelectionState.CreateNew -> "${sel.displayName} (orang baru)"
            is NameSelectionState.Skipped, is NameSelectionState.Idle -> "Tanpa nama"
        }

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

        _uiState.update {
            it.copy(
                validationErrors = emptyList(),
                errorMessage = null,
                showRecapDialog = true,
                finalizationAcknowledged = false,
                recap = ObservationRecap(
                    professionLabel = profLabel,
                    room = state.room.trim(),
                    nameLabel = nameLabel,
                    overallCompliant = compliantCount == WhoMoment.entries.size,
                    compliantMomentsCount = compliantCount,
                    entries = entries,
                    notes = state.notes.trim()
                )
            )
        }
    }

    fun onFinalizationAcknowledgedChanged(checked: Boolean) {
        _uiState.update { it.copy(finalizationAcknowledged = checked) }
    }

    fun onDismissRecap() {
        _uiState.update { it.copy(showRecapDialog = false, finalizationAcknowledged = false) }
    }

    /** Final Commit / Finalisasi: requires explicit warning checkbox acknowledgement. */
    fun onConfirmSubmit(onCommitted: () -> Unit = {}) {
        val state = _uiState.value
        if (state.isSaving || state.isSavingDraft || !state.finalizationAcknowledged) return
        val profession = state.profession ?: return

        val (personnelId, createNewName, aliasToConfirm, observedNameInput) = when (val sel = state.nameSelection) {
            is NameSelectionState.SelectedExisting ->
                Quad(sel.identity.id, null, sel.rawAliasToConfirm, state.nameInput.trim().ifEmpty { sel.identity.displayName })
            is NameSelectionState.CreateNew ->
                Quad(null, sel.displayName, null, sel.displayName)
            is NameSelectionState.Skipped, is NameSelectionState.Idle ->
                Quad(null, null, null, null)
        }

        val items = WhoMoment.entries.map { m ->
            val input = state.momentInputs[m] ?: MomentEvaluationInput()
            val method = input.method ?: return
            val performed = method != HandHygieneMethod.NOT_APPLICABLE
            val gloves = if (m.requiresGloves) {
                input.glovesUsed ?: return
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
            room = state.room.trim().takeIf { it.isNotEmpty() },
            observedNameInput = observedNameInput,
            observedAt = state.originalObservedAt ?: timeProvider.now(),
            items = items,
            glovesUsed = GloveUsage.NOT_APPLICABLE,
            notes = state.notes
        )

        _uiState.update {
            it.copy(
                isSaving = true,
                showRecapDialog = false,
                finalizationAcknowledged = false,
                errorMessage = null
            )
        }

        viewModelScope.launch {
            val result = runCatching {
                val draftId = state.editingDraftId
                if (draftId != null) {
                    draftRepository.commitDraft(draftId, batchCommand)
                } else {
                    observationRepository.saveObservationsBatch(batchCommand)
                }
            }
            result.onSuccess { saved ->
                val okCount = saved.count { it.isCompliant }
                val allFive = okCount == WhoMoment.entries.size
                val statusText = if (allFive) "PATUH (5/5)" else "TIDAK PATUH ($okCount/5 momen patuh)"
                if (editDraftId != null) {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            lastSavedSummary = "Evaluasi difinalisasi (terkunci): $statusText."
                        )
                    }
                    onCommitted()
                } else {
                    _uiState.update { prev ->
                        MonitoringUiState(
                            todayObservationCount = prev.todayObservationCount,
                            lastSavedSummary = "Evaluasi difinalisasi (terkunci & permanen): $statusText.",
                            activeZoneId = prev.activeZoneId,
                            availablePersonnel = prev.availablePersonnel,
                            availableRooms = prev.availableRooms,
                            availableProfessionDetails = prev.availableProfessionDetails
                        )
                    }
                }
            }.onFailure { err ->
                errorLogStore.record("MonitoringViewModel.onConfirmSubmit", err)
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = "Finalisasi gagal. Tidak ada data yang berubah. Lihat detail di Debug Mode."
                    )
                }
            }
        }
    }

    fun onDismissBanners() {
        _uiState.update { it.copy(lastSavedSummary = null, lastDraftMessage = null) }
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    class Factory(
        private val observationRepository: ObservationRepository,
        private val draftRepository: DraftRepository,
        private val personnelRepository: PersonnelRepository,
        private val settingsRepository: SettingsRepository,
        private val nameMatcher: NameMatcher,
        private val errorLogStore: ErrorLogStore,
        private val timeProvider: TimeProvider,
        private val editDraftId: UUID? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            MonitoringViewModel(
                observationRepository = observationRepository,
                draftRepository = draftRepository,
                personnelRepository = personnelRepository,
                settingsRepository = settingsRepository,
                nameMatcher = nameMatcher,
                errorLogStore = errorLogStore,
                timeProvider = timeProvider,
                editDraftId = editDraftId
            ) as T
    }
}
