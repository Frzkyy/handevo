package id.handhygiene.monitor.domain

import id.handhygiene.monitor.domain.model.GloveUsage
import id.handhygiene.monitor.domain.model.HandHygieneMethod
import id.handhygiene.monitor.domain.model.Profession
import id.handhygiene.monitor.domain.model.WhoMoment
import id.handhygiene.monitor.domain.validation.ObservationBatchDraft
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
    fun batchWithCheckedMomentRequiresValidMethod() {
        val invalid = ObservationBatchDraft(
            profession = Profession.DOCTOR,
            professionDetail = null,
            nameInput = "",
            nameConfirmedOrSkipped = true,
            checkedMoments = setOf(WhoMoment.BEFORE_PATIENT_CONTACT),
            evaluateAllFiveMoments = true,
            method = HandHygieneMethod.NOT_APPLICABLE,
            glovesUsed = GloveUsage.NO,
            notes = ""
        )
        val res1 = ObservationValidator.validateBatch(invalid) as ValidationResult.Invalid
        assertTrue(ValidationError.MethodRequired in res1.errors)

        val valid = invalid.copy(method = HandHygieneMethod.ALCOHOL_BASED_HANDRUB)
        assertTrue(ObservationValidator.validateBatch(valid) is ValidationResult.Valid)
    }

    @Test
    fun batchWithZeroCheckedMomentsAllowsNullOrNotApplicableMethod() {
        val draftNullMethod = ObservationBatchDraft(
            profession = Profession.NURSE,
            professionDetail = null,
            nameInput = "",
            nameConfirmedOrSkipped = true,
            checkedMoments = emptySet(),
            evaluateAllFiveMoments = true,
            method = null,
            glovesUsed = GloveUsage.YES,
            notes = ""
        )
        assertTrue(ObservationValidator.validateBatch(draftNullMethod) is ValidationResult.Valid)

        val draftNaMethod = draftNullMethod.copy(method = HandHygieneMethod.NOT_APPLICABLE)
        assertTrue(ObservationValidator.validateBatch(draftNaMethod) is ValidationResult.Valid)

        val draftWithWrongMethod = draftNullMethod.copy(method = HandHygieneMethod.SOAP_AND_WATER)
        val res = ObservationValidator.validateBatch(draftWithWrongMethod) as ValidationResult.Invalid
        assertTrue(ValidationError.MethodMustBeNotApplicable in res.errors)
    }

    @Test
    fun batchWithZeroMomentsAndEvaluateAllDisabledIsRejected() {
        val draft = ObservationBatchDraft(
            profession = Profession.STUDENT,
            professionDetail = null,
            nameInput = "",
            nameConfirmedOrSkipped = true,
            checkedMoments = emptySet(),
            evaluateAllFiveMoments = false,
            method = HandHygieneMethod.NOT_APPLICABLE,
            glovesUsed = GloveUsage.NO,
            notes = ""
        )
        val res = ObservationValidator.validateBatch(draft) as ValidationResult.Invalid
        assertTrue(ValidationError.MomentRequired in res.errors)
    }

    @Test
    fun rejectsBlankPersonnelName() {
        val result = PersonnelValidator.validateDisplayName("   ")
        assertTrue(result is ValidationResult.Invalid)
    }
}
