package id.handhygiene.monitor.domain

import id.handhygiene.monitor.domain.model.GloveUsage
import id.handhygiene.monitor.domain.model.HandHygieneMethod
import id.handhygiene.monitor.domain.model.Profession
import id.handhygiene.monitor.domain.model.WhoMoment
import id.handhygiene.monitor.domain.validation.MomentEvaluationInput
import id.handhygiene.monitor.domain.validation.ObservationEvaluationDraft
import id.handhygiene.monitor.domain.validation.ObservationValidator
import id.handhygiene.monitor.domain.validation.PersonnelValidator
import id.handhygiene.monitor.domain.validation.ValidationError
import id.handhygiene.monitor.domain.validation.ValidationResult
import org.junit.Assert.assertTrue
import org.junit.Test

class ObservationValidatorTest {

    private fun completeMoments(m3Gloves: GloveUsage? = GloveUsage.YES): Map<WhoMoment, MomentEvaluationInput> =
        WhoMoment.entries.associateWith { m ->
            MomentEvaluationInput(
                method = HandHygieneMethod.SOAP_AND_WATER,
                glovesUsed = if (m.requiresGloves) m3Gloves else null
            )
        }

    @Test
    fun validFiveMomentEvaluationPasses() {
        val draft = ObservationEvaluationDraft(
            profession = Profession.NURSE,
            professionDetail = null,
            room = "IGD",
            nameInput = "",
            nameConfirmedOrSkipped = true,
            moments = completeMoments(),
            notes = ""
        )
        assertTrue(ObservationValidator.validateEvaluation(draft) is ValidationResult.Valid)
    }

    @Test
    fun blankRoomIsRejectedOnFinalization() {
        val draft = ObservationEvaluationDraft(
            profession = Profession.NURSE,
            professionDetail = null,
            room = "   ",
            nameInput = "",
            nameConfirmedOrSkipped = true,
            moments = completeMoments(),
            notes = ""
        )
        val res = ObservationValidator.validateEvaluation(draft) as ValidationResult.Invalid
        assertTrue(ValidationError.RoomRequired in res.errors)
    }

    @Test
    fun otherProfessionRequiresDetail() {
        val invalid = ObservationEvaluationDraft(
            profession = Profession.OTHER,
            professionDetail = "   ",
            room = "ICU",
            nameInput = "",
            nameConfirmedOrSkipped = true,
            moments = completeMoments(),
            notes = ""
        )
        val res = ObservationValidator.validateEvaluation(invalid) as ValidationResult.Invalid
        assertTrue(ValidationError.ProfessionDetailRequired in res.errors)

        val valid = invalid.copy(professionDetail = "Apoteker")
        assertTrue(ObservationValidator.validateEvaluation(valid) is ValidationResult.Valid)
    }

    @Test
    fun moment3RequiresExplicitGloveSelection() {
        val draft = ObservationEvaluationDraft(
            profession = Profession.DOCTOR,
            professionDetail = null,
            room = "IGD",
            nameInput = "",
            nameConfirmedOrSkipped = true,
            moments = completeMoments(m3Gloves = null),
            notes = ""
        )
        val res = ObservationValidator.validateEvaluation(draft) as ValidationResult.Invalid
        assertTrue(ValidationError.Moment3GlovesRequired in res.errors)
    }

    @Test
    fun incompleteMomentMethodIsRejected() {
        val map = completeMoments().toMutableMap()
        map[WhoMoment.AFTER_PATIENT_SURROUNDINGS] = MomentEvaluationInput(method = null)
        val draft = ObservationEvaluationDraft(
            profession = Profession.DOCTOR,
            professionDetail = null,
            room = "IGD",
            nameInput = "",
            nameConfirmedOrSkipped = true,
            moments = map,
            notes = ""
        )
        val res = ObservationValidator.validateEvaluation(draft) as ValidationResult.Invalid
        assertTrue(ValidationError.MomentSelectionIncomplete(WhoMoment.AFTER_PATIENT_SURROUNDINGS) in res.errors)
    }

    @Test
    fun rejectsUnconfirmedNameInput() {
        val draft = ObservationEvaluationDraft(
            profession = Profession.DOCTOR,
            professionDetail = null,
            room = "IGD",
            nameInput = "dr. Nadin",
            nameConfirmedOrSkipped = false,
            moments = completeMoments(),
            notes = ""
        )
        val res = ObservationValidator.validateEvaluation(draft) as ValidationResult.Invalid
        assertTrue(ValidationError.NameConfirmationRequired in res.errors)
    }

    @Test
    fun personnelValidatorEnforcesOtherProfessionDetail() {
        val invalid = PersonnelValidator.validate("Budi", Profession.OTHER, "") as ValidationResult.Invalid
        assertTrue(ValidationError.ProfessionDetailRequired in invalid.errors)
        assertTrue(PersonnelValidator.validate("Budi", Profession.OTHER, "CS") is ValidationResult.Valid)
    }

    @Test
    fun rejectsBlankPersonnelName() {
        val result = PersonnelValidator.validateDisplayName("   ")
        assertTrue(result is ValidationResult.Invalid)
    }

    @Test
    fun rejectsOverlongRoomNameAndProfessionDetail() {
        val draft = ObservationEvaluationDraft(
            profession = Profession.OTHER,
            professionDetail = "a".repeat(ObservationValidator.MAX_PROFESSION_DETAIL_LENGTH + 1),
            room = "r".repeat(ObservationValidator.MAX_ROOM_LENGTH + 1),
            nameInput = "n".repeat(ObservationValidator.MAX_NAME_LENGTH + 1),
            nameConfirmedOrSkipped = true,
            moments = completeMoments(),
            notes = ""
        )
        val res = ObservationValidator.validateEvaluation(draft) as ValidationResult.Invalid
        assertTrue(res.errors.any { it is ValidationError.ProfessionDetailTooLong })
        assertTrue(res.errors.any { it is ValidationError.RoomTooLong })
        assertTrue(res.errors.any { it is ValidationError.NameTooLong })
    }
}
