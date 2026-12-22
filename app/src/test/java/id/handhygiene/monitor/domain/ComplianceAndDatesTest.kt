package id.handhygiene.monitor.domain

import id.handhygiene.monitor.domain.calculator.ComplianceCalculator
import id.handhygiene.monitor.domain.model.GloveUsage
import id.handhygiene.monitor.domain.model.HandHygieneMethod
import id.handhygiene.monitor.domain.model.Observation
import id.handhygiene.monitor.domain.model.ObservationWithPersonnel
import id.handhygiene.monitor.domain.model.Profession
import id.handhygiene.monitor.domain.model.ReportPeriodType
import id.handhygiene.monitor.domain.model.WhoMoment
import id.handhygiene.monitor.domain.time.PeriodBoundaryCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

class ComplianceAndDatesTest {

    private val jakarta = ZoneId.of("Asia/Jakarta")

    private fun obs(
        profession: Profession = Profession.NURSE,
        moment: WhoMoment = WhoMoment.BEFORE_PATIENT_CONTACT,
        performed: Boolean = true,
        method: HandHygieneMethod = if (performed) HandHygieneMethod.ALCOHOL_BASED_HANDRUB else HandHygieneMethod.NOT_APPLICABLE,
        gloves: GloveUsage = GloveUsage.NO,
        personnelId: UUID? = null,
        displayName: String? = null,
        observedAt: Instant = Instant.parse("2026-12-21T03:00:00Z")
    ): ObservationWithPersonnel = ObservationWithPersonnel(
        observation = Observation(
            id = UUID.randomUUID(),
            personnelId = personnelId,
            profession = profession,
            observedNameInput = displayName,
            observedAt = observedAt,
            moment = moment,
            handHygienePerformed = performed,
            method = method,
            glovesUsed = gloves,
            createdAt = observedAt,
            updatedAt = observedAt
        ),
        personnelDisplayName = displayName,
        personnelIsActive = if (personnelId != null) true else null
    )

    @Test
    fun emptyPeriodReturnsZeroTotalsAndNullPercentagesNoNaN() {
        val range = PeriodBoundaryCalculator.calculate(ReportPeriodType.TODAY, LocalDate.of(2026, 12, 21), jakarta)
        val report = ComplianceCalculator.calculate(emptyList(), range, jakarta)

        assertEquals(0, report.overall.total)
        assertEquals(0, report.overall.compliant)
        assertEquals(0, report.overall.nonCompliant)
        assertNull(report.overall.complianceRatePercent)
        assertNull(report.methodDistribution.handrubPercent)
        assertNull(report.methodDistribution.soapAndWaterPercent)
        assertNull(report.gloveDistribution.yesPercent)
        assertNull(report.gloveDistribution.noPercent)
        assertEquals("-", ComplianceCalculator.formatPercent(null))
    }

    @Test
    fun mixedComplianceMethodsAndGlovesUseCorrectDenominators() {
        val drId = UUID.randomUUID()
        val rows = listOf(
            // Compliant handrub with gloves YES (gloves must NOT alter compliance)
            obs(Profession.DOCTOR, WhoMoment.BEFORE_PATIENT_CONTACT, true, HandHygieneMethod.ALCOHOL_BASED_HANDRUB, GloveUsage.YES, drId, "dr. Nadin"),
            // Compliant soap & water with gloves NO
            obs(Profession.DOCTOR, WhoMoment.AFTER_PATIENT_CONTACT, true, HandHygieneMethod.SOAP_AND_WATER, GloveUsage.NO, drId, "dr. Nadin"),
            // Non-compliant with gloves YES (gloves do NOT make it compliant!)
            obs(Profession.NURSE, WhoMoment.BEFORE_CLEAN_ASEPTIC_PROCEDURE, false, HandHygieneMethod.NOT_APPLICABLE, GloveUsage.YES),
            // Non-compliant with gloves NOT_APPLICABLE (excluded from glove % denominator)
            obs(Profession.STUDENT, WhoMoment.AFTER_PATIENT_SURROUNDINGS, false, HandHygieneMethod.NOT_APPLICABLE, GloveUsage.NOT_APPLICABLE)
        )

        val range = PeriodBoundaryCalculator.calculate(ReportPeriodType.TODAY, LocalDate.of(2026, 12, 21), jakarta)
        val report = ComplianceCalculator.calculate(rows, range, jakarta)

        assertEquals(4, report.overall.total)
        assertEquals(2, report.overall.compliant)
        assertEquals(2, report.overall.nonCompliant)
        assertEquals(50.0, report.overall.complianceRatePercent!!, 0.001)

        // Method denominator = performed only (2)
        assertEquals(2, report.methodDistribution.performedTotal)
        assertEquals(50.0, report.methodDistribution.handrubPercent!!, 0.001)
        assertEquals(50.0, report.methodDistribution.soapAndWaterPercent!!, 0.001)
        assertEquals(2, report.methodDistribution.notApplicableCount)

        // Glove denominator = YES + NO only (3), NOT_APPLICABLE excluded (1)
        assertEquals(3, report.gloveDistribution.applicableTotal)
        assertEquals(2, report.gloveDistribution.yesCount)
        assertEquals(1, report.gloveDistribution.noCount)
        assertEquals(1, report.gloveDistribution.notApplicableCount)
        assertEquals(66.666, report.gloveDistribution.yesPercent!!, 0.01)
        assertEquals(33.333, report.gloveDistribution.noPercent!!, 0.01)

        // Doctor has multiple observations on same date -> 2 total, 2 compliant (100%)
        val doctor = report.byProfession.first { it.profession == Profession.DOCTOR }
        assertEquals(2, doctor.breakdown.total)
        assertEquals(100.0, doctor.breakdown.complianceRatePercent!!, 0.001)

        // Nurse anonymous -> 1 total, 0 compliant (0%)
        val nurse = report.byProfession.first { it.profession == Profession.NURSE }
        assertEquals(1, nurse.breakdown.total)
        assertEquals(0.0, nurse.breakdown.complianceRatePercent!!, 0.001)
    }

    @Test
    fun halfOpenPeriodBoundariesRespectAsiaJakartaLocalMidnight() {
        // 2026-12-21 00:00 WIB == 2026-12-20 17:00 UTC
        val range = PeriodBoundaryCalculator.calculate(
            ReportPeriodType.TODAY,
            LocalDate.of(2026, 12, 21),
            jakarta
        )
        assertEquals(Instant.parse("2026-12-20T17:00:00Z"), range.startInclusive)
        assertEquals(Instant.parse("2026-12-21T17:00:00Z"), range.endExclusive)
    }

    @Test
    fun weekStartsMondayAndCrossesYearBoundaryCorrectly() {
        // Wednesday 2026-12-30 -> week Mon 2026-12-28 .. Sun 2027-01-03
        val range = PeriodBoundaryCalculator.calculate(
            ReportPeriodType.THIS_WEEK,
            LocalDate.of(2026, 12, 30),
            jakarta
        )
        assertEquals(LocalDate.of(2026, 12, 28), range.startDate)
        assertEquals(LocalDate.of(2027, 1, 3), range.endDate)
        assertTrue(range.endExclusive!!.isAfter(range.startInclusive))
    }

    @Test
    fun professionScopedReportAndMethodGloveTrendsMatchDomainRules() {
        val day1 = Instant.parse("2026-12-20T03:00:00Z")
        val day2 = Instant.parse("2026-12-21T03:00:00Z")
        val rows = listOf(
            obs(Profession.DOCTOR, WhoMoment.BEFORE_PATIENT_CONTACT, true, HandHygieneMethod.ALCOHOL_BASED_HANDRUB, GloveUsage.YES, observedAt = day1),
            obs(Profession.DOCTOR, WhoMoment.AFTER_PATIENT_CONTACT, true, HandHygieneMethod.SOAP_AND_WATER, GloveUsage.NO, observedAt = day2),
            obs(Profession.NURSE, WhoMoment.BEFORE_PATIENT_CONTACT, false, HandHygieneMethod.NOT_APPLICABLE, GloveUsage.YES, observedAt = day2)
        )
        val range = PeriodBoundaryCalculator.calculate(
            ReportPeriodType.CUSTOM,
            LocalDate.of(2026, 12, 21),
            jakarta,
            customStart = LocalDate.of(2026, 12, 20),
            customEnd = LocalDate.of(2026, 12, 21)
        )

        val docReport = ComplianceCalculator.calculateForProfession(rows, Profession.DOCTOR, range, jakarta)
        assertEquals(2, docReport.overall.total)
        assertEquals(2, docReport.overall.compliant)
        assertEquals(2, docReport.handrubTrends.size)
        assertEquals(100.0, docReport.handrubTrends.first().complianceRatePercent!!, 0.001)
        assertEquals(0.0, docReport.handrubTrends.last().complianceRatePercent!!, 0.001)
        assertEquals(2, docReport.gloveTrends.size)
        assertEquals(100.0, docReport.gloveTrends.first().complianceRatePercent!!, 0.001)
        assertEquals(0.0, docReport.gloveTrends.last().complianceRatePercent!!, 0.001)

        val nurseReport = ComplianceCalculator.calculateForProfession(rows, Profession.NURSE, range, jakarta)
        assertEquals(1, nurseReport.overall.total)
        assertEquals(0, nurseReport.overall.compliant)
        assertEquals(0, nurseReport.handrubTrends.size) // no performed actions
        assertEquals(1, nurseReport.gloveTrends.size)
    }

    @Test
    fun strictFiveOfFiveBatchRuleCountsOneSessionNotFive() {
        val t = Instant.parse("2026-12-21T03:00:00Z")
        val batchA = UUID.randomUUID()
        val batchB = UUID.randomUUID()
        val personId = UUID.randomUUID()

        // Person A: 5/5 moments done -> 1 evaluation, PATUH
        val rowsA = WhoMoment.entries.map { m ->
            obs(
                profession = Profession.NURSE,
                moment = m,
                performed = true,
                method = HandHygieneMethod.ALCOHOL_BASED_HANDRUB,
                gloves = GloveUsage.YES,
                personnelId = personId,
                displayName = "Perawat A",
                observedAt = t
            ).let { it.copy(observation = it.observation.copy(batchId = batchA)) }
        }

        // Person B: 4/5 moments done (even with handrub & gloves) -> 1 evaluation, TIDAK PATUH
        val rowsB = WhoMoment.entries.mapIndexed { idx, m ->
            val performed = idx < 4
            obs(
                profession = Profession.NURSE,
                moment = m,
                performed = performed,
                method = if (performed) HandHygieneMethod.ALCOHOL_BASED_HANDRUB else HandHygieneMethod.NOT_APPLICABLE,
                gloves = GloveUsage.YES,
                personnelId = null,
                displayName = null,
                observedAt = t.plusSeconds(60)
            ).let { it.copy(observation = it.observation.copy(batchId = batchB)) }
        }

        val range = PeriodBoundaryCalculator.calculate(ReportPeriodType.TODAY, LocalDate.of(2026, 12, 21), jakarta)
        val report = ComplianceCalculator.calculate(rowsA + rowsB, range, jakarta)

        // Must be 2 evaluations total (NOT 10!), 1 patuh (5/5), 1 tidak patuh (4/5) -> 50%
        assertEquals(2, report.overall.total)
        assertEquals(1, report.overall.compliant)
        assertEquals(1, report.overall.nonCompliant)
        assertEquals(50.0, report.overall.complianceRatePercent!!, 0.001)

        // Per-moment counts: each moment was evaluated 2 times
        report.byMoment.forEachIndexed { idx, mc ->
            assertEquals(2, mc.breakdown.total)
            assertEquals(if (idx < 4) 2 else 1, mc.breakdown.compliant)
        }

        // Profession nurse: 1/2 patuh (NOT 5/5!)
        val nurse = report.byProfession.first { it.profession == Profession.NURSE }
        assertEquals(2, nurse.breakdown.total)
        assertEquals(1, nurse.breakdown.compliant)

        // Method & gloves counted per session (2 sessions total, NOT 10)
        assertEquals(2, report.methodDistribution.handrubCount)
        assertEquals(2, report.gloveDistribution.yesCount)
    }

    @Test
    fun customRangeIsInclusiveOfStartAndEndLocalDates() {
        val range = PeriodBoundaryCalculator.calculate(
            ReportPeriodType.CUSTOM,
            LocalDate.of(2026, 12, 21),
            jakarta,
            customStart = LocalDate.of(2026, 12, 1),
            customEnd = LocalDate.of(2026, 12, 31)
        )
        assertEquals(Instant.parse("2026-11-30T17:00:00Z"), range.startInclusive)
        assertEquals(Instant.parse("2026-12-31T17:00:00Z"), range.endExclusive)
    }
}
