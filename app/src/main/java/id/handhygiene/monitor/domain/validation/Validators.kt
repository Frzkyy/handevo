package id.handhygiene.monitor.domain.validation

import id.handhygiene.monitor.domain.model.GloveUsage
import id.handhygiene.monitor.domain.model.HandHygieneMethod
import id.handhygiene.monitor.domain.model.Profession
import id.handhygiene.monitor.domain.model.WhoMoment

data class ObservationDraft(
    val profession: Profession?,
    val professionDetail: String?,
    val nameInput: String,
    val nameConfirmedOrSkipped: Boolean,
    val moment: WhoMoment?,
    val performed: Boolean?,
    val method: HandHygieneMethod?,
    val glovesUsed: GloveUsage?,
    val notes: String
)

sealed interface ValidationError {
    data object ProfessionRequired : ValidationError
    data object MomentRequired : ValidationError
    data object PerformedRequired : ValidationError
    data object MethodRequired : ValidationError
    data object MethodMustBeNotApplicable : ValidationError
    data object GlovesRequired : ValidationError
    data object NameConfirmationRequired : ValidationError
    data class NotesTooLong(val maxLength: Int) : ValidationError
    data object BlankPersonnelName : ValidationError
}

sealed interface ValidationResult {
    data object Valid : ValidationResult
    data class Invalid(val errors: List<ValidationError>) : ValidationResult
}

object ObservationValidator {
    const val MAX_NOTES_LENGTH = 500
    const val MAX_NAME_LENGTH = 120
    const val MAX_PROFESSION_DETAIL_LENGTH = 80

    fun validate(draft: ObservationDraft): ValidationResult {
        val errors = mutableListOf<ValidationError>()

        if (draft.profession == null) {
            errors.add(ValidationError.ProfessionRequired)
        }
        if (draft.nameInput.isNotBlank() && !draft.nameConfirmedOrSkipped) {
            errors.add(ValidationError.NameConfirmationRequired)
        }
        if (draft.moment == null) {
            errors.add(ValidationError.MomentRequired)
        }
        when (draft.performed) {
            null -> errors.add(ValidationError.PerformedRequired)
            true -> {
                if (draft.method == null || draft.method == HandHygieneMethod.NOT_APPLICABLE) {
                    errors.add(ValidationError.MethodRequired)
                }
            }
            false -> {
                if (draft.method != null && draft.method != HandHygieneMethod.NOT_APPLICABLE) {
                    errors.add(ValidationError.MethodMustBeNotApplicable)
                }
            }
        }
        if (draft.glovesUsed == null) {
            errors.add(ValidationError.GlovesRequired)
        }
        if (draft.notes.length > MAX_NOTES_LENGTH) {
            errors.add(ValidationError.NotesTooLong(MAX_NOTES_LENGTH))
        }

        return if (errors.isEmpty()) ValidationResult.Valid else ValidationResult.Invalid(errors)
    }
}

object PersonnelValidator {
    fun validateDisplayName(name: String): ValidationResult =
        if (name.trim().isEmpty()) {
            ValidationResult.Invalid(listOf(ValidationError.BlankPersonnelName))
        } else {
            ValidationResult.Valid
        }
}
