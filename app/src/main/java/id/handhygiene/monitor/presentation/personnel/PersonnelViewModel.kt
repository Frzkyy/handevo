package id.handhygiene.monitor.presentation.personnel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.handhygiene.monitor.domain.model.PersonnelIdentity
import id.handhygiene.monitor.domain.model.PersonnelSummary
import id.handhygiene.monitor.domain.model.Profession
import id.handhygiene.monitor.domain.repository.PersonnelRepository
import id.handhygiene.monitor.domain.validation.PersonnelValidator
import id.handhygiene.monitor.domain.validation.ValidationResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PersonnelUiState(
    val query: String = "",
    val professionFilter: Profession? = null,
    val includeInactive: Boolean = false,
    val items: List<PersonnelSummary> = emptyList(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val feedbackMessage: String? = null,
    val editorTarget: PersonnelIdentity? = null,
    val isEditorOpen: Boolean = false,
    val editorName: String = "",
    val editorProfession: Profession = Profession.NURSE,
    val editorProfessionDetail: String = "",
    val editorNameError: String? = null,
    val editorProfessionDetailError: String? = null,
    val isSaving: Boolean = false,
    val deactivateTarget: PersonnelIdentity? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class PersonnelViewModel(
    private val repository: PersonnelRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(PersonnelUiState())
    val uiState: StateFlow<PersonnelUiState> = _uiState.asStateFlow()

    private val queryFlow = MutableStateFlow("")
    private val filterFlow = MutableStateFlow<Profession?>(null)
    private val includeInactiveFlow = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            combine(queryFlow, filterFlow, includeInactiveFlow) { q, prof, inc ->
                Triple(q, prof, inc)
            }
                .flatMapLatest { (q, prof, inc) ->
                    repository.observeSummaries(q, prof, inc)
                }
                .catch { err ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = err.message) }
                }
                .collect { items ->
                    _uiState.update { it.copy(items = items, isLoading = false, errorMessage = null) }
                }
        }
    }

    fun onQueryChanged(value: String) {
        _uiState.update { it.copy(query = value) }
        queryFlow.value = value
    }

    fun onProfessionFilterChanged(profession: Profession?) {
        _uiState.update { it.copy(professionFilter = profession) }
        filterFlow.value = profession
    }

    fun onIncludeInactiveChanged(include: Boolean) {
        _uiState.update { it.copy(includeInactive = include) }
        includeInactiveFlow.value = include
    }

    fun onOpenAddDialog() {
        _uiState.update {
            it.copy(
                isEditorOpen = true,
                editorTarget = null,
                editorName = "",
                editorProfession = it.professionFilter ?: Profession.NURSE,
                editorProfessionDetail = "",
                editorNameError = null,
                editorProfessionDetailError = null
            )
        }
    }

    fun onOpenEditDialog(identity: PersonnelIdentity) {
        _uiState.update {
            it.copy(
                isEditorOpen = true,
                editorTarget = identity,
                editorName = identity.displayName,
                editorProfession = if (identity.profession == Profession.STUDENT) Profession.OTHER else identity.profession,
                editorProfessionDetail = identity.professionDetail.orEmpty(),
                editorNameError = null,
                editorProfessionDetailError = null
            )
        }
    }

    fun onDismissEditor() {
        _uiState.update {
            it.copy(
                isEditorOpen = false,
                editorTarget = null,
                editorNameError = null,
                editorProfessionDetailError = null
            )
        }
    }

    fun onEditorNameChanged(value: String) {
        _uiState.update { it.copy(editorName = value, editorNameError = null) }
    }

    fun onEditorProfessionChanged(profession: Profession) {
        _uiState.update {
            it.copy(
                editorProfession = profession,
                editorProfessionDetail = if (profession == Profession.OTHER) it.editorProfessionDetail else "",
                editorProfessionDetailError = null
            )
        }
    }

    fun onEditorProfessionDetailChanged(value: String) {
        _uiState.update { it.copy(editorProfessionDetail = value, editorProfessionDetailError = null) }
    }

    fun onSaveEditor() {
        val state = _uiState.value
        if (state.isSaving) return

        val validation = PersonnelValidator.validate(
            state.editorName,
            state.editorProfession,
            state.editorProfessionDetail
        )
        if (validation is ValidationResult.Invalid) {
            _uiState.update {
                it.copy(
                    editorNameError = if (id.handhygiene.monitor.domain.validation.ValidationError.BlankPersonnelName in validation.errors) {
                        "Nama tidak boleh kosong."
                    } else null,
                    editorProfessionDetailError = if (id.handhygiene.monitor.domain.validation.ValidationError.ProfessionDetailRequired in validation.errors) {
                        "Isi jenis profesi lainnya (mis. Apoteker, CS, Labor)."
                    } else null
                )
            }
            return
        }

        _uiState.update { it.copy(isSaving = true, errorMessage = null) }
        viewModelScope.launch {
            runCatching {
                val target = state.editorTarget
                if (target == null) {
                    repository.addPersonnel(
                        displayName = state.editorName,
                        profession = state.editorProfession,
                        professionDetail = state.editorProfessionDetail.takeIf { state.editorProfession == Profession.OTHER }
                    )
                } else {
                    repository.updatePersonnel(
                        id = target.id,
                        displayName = state.editorName,
                        profession = state.editorProfession,
                        professionDetail = state.editorProfessionDetail.takeIf { state.editorProfession == Profession.OTHER }
                    )
                }
            }.onSuccess {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        isEditorOpen = false,
                        editorTarget = null,
                        feedbackMessage = "Data tenaga kesehatan disimpan."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isSaving = false, errorMessage = err.message ?: "Gagal menyimpan data.")
                }
            }
        }
    }

    fun onRequestDeactivate(identity: PersonnelIdentity) {
        _uiState.update { it.copy(deactivateTarget = identity) }
    }

    fun onDismissDeactivate() {
        _uiState.update { it.copy(deactivateTarget = null) }
    }

    fun onConfirmDeactivate() {
        val target = _uiState.value.deactivateTarget ?: return
        viewModelScope.launch {
            runCatching { repository.setActive(target.id, false) }
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            deactivateTarget = null,
                            feedbackMessage = "${target.displayName} dinonaktifkan. Riwayat observasi tetap tersimpan."
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(deactivateTarget = null, errorMessage = err.message) }
                }
        }
    }

    fun onReactivate(identity: PersonnelIdentity) {
        viewModelScope.launch {
            runCatching { repository.setActive(identity.id, true) }
                .onSuccess {
                    _uiState.update {
                        it.copy(feedbackMessage = "${identity.displayName} diaktifkan kembali.")
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message) }
                }
        }
    }

    fun onClearFeedback() {
        _uiState.update { it.copy(feedbackMessage = null) }
    }

    class Factory(
        private val repository: PersonnelRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            PersonnelViewModel(repository) as T
    }
}
