package id.handhygiene.monitor.domain

import id.handhygiene.monitor.domain.model.GloveUsage
import id.handhygiene.monitor.domain.model.HandHygieneMethod
import id.handhygiene.monitor.domain.model.Profession
import id.handhygiene.monitor.domain.model.WhoMoment
import id.handhygiene.monitor.domain.validation.ObservationDraft
import id.handhygiene.monitor.domain.validation.ObservationValidator
import id.handhygiene.monitor.domain.validation.PersonnelValidator
import id.handhygiene.monitor.domain.validation.ValidationError
import id.handhygiene.monitor.domain.validation.ValidationResult
import org.junit.Assert.assertTrue
import org.junit.Test

class ObservationValidatorTest {

    @Test
    fun anonymousObservationWithProfessionIsValid() {
        val draft = ObservationDraft(
            profession = Profession.NURSE,
            professionDetail = null,
            nameInput = "",
            nameConfirmedOrSkipped = true,
            moment = WhoMoment.BEFORE_PATIENT_CONTACT,
            performed = true,
            method = HandHygieneMethod.ALCOHOL_BASED_HANDRUB,
            glovesUsed = GloveUsage.NO,
            notes = ""
        )
        assertTrue(ObservationValidator.validate(draft) is ValidationResult.Valid)
    }

    @Test
    fun rejectsMissingProfession() {
        val draft = ObservationDraft(
            profession = null,
            professionDetail = null,
            nameInput = "",
            nameConfirmedOrSkipped = true,
            moment = WhoMoment.AFTER_PATIENT_CONTACT,
            performed = false,
            method = HandHygieneMethod.NOT_APPLICABLE,
            glovesUsed = GloveUsage.YES,
            notes = ""
        )
        val result = ObservationValidator.validate(draft) as ValidationResult.Invalid
        assertTrue(ValidationError.ProfessionRequired in result.errors)
    }

    @Test
    fun rejectsPerformedWithoutValidMethod() {
        val draft = ObservationDraft(
            profession = Profession.DOCTOR,
            professionDetail = null,
            nameInput = "",
            nameConfirmedOrSkipped = true,
            moment = WhoMoment.BEFORE_CLEAN_ASEPTIC_PROCEDURE,
            performed = true,
            method = HandHygieneMethod.NOT_APPLICABLE,
            glovesUsed = GloveUsage.YES,
            notes = ""
        )
        val result = ObservationValidator.validate(draft) as ValidationResult.Invalid
        assertTrue(ValidationError.MethodRequired in result.errors)
    }

    @Test
    fun rejectsUnconfirmedNameInput() {
        val draft = ObservationDraft(
            profession = Profession.DOCTOR,
            professionDetail = null,
            nameInput = "dr. Nadin",
            nameConfirmedOrSkipped = false,
            moment = WhoMoment.BEFORE_PATIENT_CONTACT,
            performed = true,
            method = HandHygieneMethod.SOAP_AND_WATER,
            glovesUsed = GloveUsage.NO,
            notes = ""
        )
        val result = ObservationValidator.validate(draft) as ValidationResult.Invalid
        assertTrue(ValidationError.NameConfirmationRequired in result.errors)
    }

    @Test
    fun rejectsBlankPersonnelName() {
        val result = PersonnelValidator.validateDisplayName("   ")
        assertTrue(result is ValidationResult.Invalid)
    }
}
