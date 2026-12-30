package id.handhygiene.monitor.domain.validation

import id.handhygiene.monitor.domain.model.GloveUsage
import id.handhygiene.monitor.domain.model.HandHygieneMethod
import id.handhygiene.monitor.domain.model.Profession
import id.handhygiene.monitor.domain.model.WhoMoment

data class ObservationDraft(
    val profession: Profession?,
    val professionDetail: String?,
    val room: String = "",
    val nameInput: String,
    val nameConfirmedOrSkipped: Boolean,
    val moment: WhoMoment?,
    val performed: Boolean?,
    val method: HandHygieneMethod?,
    val glovesUsed: GloveUsage?,
    val notes: String
)

/**
 * Per-moment input for the 5-moment evaluation form:
 * - Each moment M1..M5 requires choosing Handwash / Handrub / Tidak.
 * - M3 (After body fluid exposure risk) ALSO requires choosing Sarung tangan (YES) / Tidak (NO).
 */
data class MomentEvaluationInput(
    val method: HandHygieneMethod? = null,
    val glovesUsed: GloveUsage? = null
)

data class ObservationEvaluationDraft(
    val profession: Profession?,
    val professionDetail: String?,
    val room: String = "",
    val nameInput: String,
    val nameConfirmedOrSkipped: Boolean,
    val moments: Map<WhoMoment, MomentEvaluationInput>,
    val notes: String
)

sealed interface ValidationError {
    data object ProfessionRequired : ValidationError
    data object ProfessionDetailRequired : ValidationError
    data object RoomRequired : ValidationError
    data object MomentRequired : ValidationError
    data class MomentSelectionIncomplete(val moment: WhoMoment) : ValidationError
    data object Moment3GlovesRequired : ValidationError
    data object PerformedRequired : ValidationError
    data object MethodRequired : ValidationError
    data object MethodMustBeNotApplicable : ValidationError
    data object GlovesRequired : ValidationError
    data object NameConfirmationRequired : ValidationError
    data class NotesTooLong(val maxLength: Int) : ValidationError
    data class NameTooLong(val maxLength: Int) : ValidationError
    data class ProfessionDetailTooLong(val maxLength: Int) : ValidationError
    data class RoomTooLong(val maxLength: Int) : ValidationError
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
    const val MAX_ROOM_LENGTH = 80

    fun validate(draft: ObservationDraft): ValidationResult {
        val errors = mutableListOf<ValidationError>()

        if (draft.profession == null) {
            errors.add(ValidationError.ProfessionRequired)
        } else if (draft.profession == Profession.OTHER) {
            if (draft.professionDetail.isNullOrBlank()) {
                errors.add(ValidationError.ProfessionDetailRequired)
            } else if (draft.professionDetail.trim().length > MAX_PROFESSION_DETAIL_LENGTH) {
                errors.add(ValidationError.ProfessionDetailTooLong(MAX_PROFESSION_DETAIL_LENGTH))
            }
        }

        if (draft.room.isBlank()) {
            errors.add(ValidationError.RoomRequired)
        } else if (draft.room.trim().length > MAX_ROOM_LENGTH) {
            errors.add(ValidationError.RoomTooLong(MAX_ROOM_LENGTH))
        }
        if (draft.nameInput.trim().length > MAX_NAME_LENGTH) {
            errors.add(ValidationError.NameTooLong(MAX_NAME_LENGTH))
        }
        if (draft.nameInput.isNotBlank() && !draft.nameConfirmedOrSkipped) {
            errors.add(ValidationError.NameConfirmationRequired)
        }
        val moment = draft.moment
        if (moment == null) {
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
        if (moment?.requiresGloves == true &&
            (draft.glovesUsed == null || draft.glovesUsed == GloveUsage.NOT_APPLICABLE)
        ) {
            errors.add(ValidationError.Moment3GlovesRequired)
        }
        if (draft.notes.length > MAX_NOTES_LENGTH) {
            errors.add(ValidationError.NotesTooLong(MAX_NOTES_LENGTH))
        }

        return if (errors.isEmpty()) ValidationResult.Valid else ValidationResult.Invalid(errors)
    }

    fun validateEvaluation(draft: ObservationEvaluationDraft): ValidationResult {
        val errors = mutableListOf<ValidationError>()

        if (draft.profession == null) {
            errors.add(ValidationError.ProfessionRequired)
        } else if (draft.profession == Profession.OTHER) {
            if (draft.professionDetail.isNullOrBlank()) {
                errors.add(ValidationError.ProfessionDetailRequired)
            } else if (draft.professionDetail.trim().length > MAX_PROFESSION_DETAIL_LENGTH) {
                errors.add(ValidationError.ProfessionDetailTooLong(MAX_PROFESSION_DETAIL_LENGTH))
            }
        }

        if (draft.room.isBlank()) {
            errors.add(ValidationError.RoomRequired)
        } else if (draft.room.trim().length > MAX_ROOM_LENGTH) {
            errors.add(ValidationError.RoomTooLong(MAX_ROOM_LENGTH))
        }

        if (draft.nameInput.trim().length > MAX_NAME_LENGTH) {
            errors.add(ValidationError.NameTooLong(MAX_NAME_LENGTH))
        }

        if (draft.nameInput.isNotBlank() && !draft.nameConfirmedOrSkipped) {
            errors.add(ValidationError.NameConfirmationRequired)
        }

        WhoMoment.entries.forEach { moment ->
            val input = draft.moments[moment]
            if (input?.method == null) {
                errors.add(ValidationError.MomentSelectionIncomplete(moment))
            }
            if (moment.requiresGloves && (input?.glovesUsed != GloveUsage.YES && input?.glovesUsed != GloveUsage.NO)) {
                errors.add(ValidationError.Moment3GlovesRequired)
            }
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

    fun validate(name: String, profession: Profession, professionDetail: String): ValidationResult {
        val errors = mutableListOf<ValidationError>()
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) {
            errors.add(ValidationError.BlankPersonnelName)
        } else if (trimmedName.length > ObservationValidator.MAX_NAME_LENGTH) {
            errors.add(ValidationError.NameTooLong(ObservationValidator.MAX_NAME_LENGTH))
        }
        if (profession == Profession.OTHER) {
            val trimmedDetail = professionDetail.trim()
            if (trimmedDetail.isEmpty()) {
                errors.add(ValidationError.ProfessionDetailRequired)
            } else if (trimmedDetail.length > ObservationValidator.MAX_PROFESSION_DETAIL_LENGTH) {
                errors.add(ValidationError.ProfessionDetailTooLong(ObservationValidator.MAX_PROFESSION_DETAIL_LENGTH))
            }
        }
        return if (errors.isEmpty()) ValidationResult.Valid else ValidationResult.Invalid(errors)
    }
}
