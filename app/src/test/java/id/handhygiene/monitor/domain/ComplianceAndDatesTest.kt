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
        professionDetail: String? = null,
        moment: WhoMoment = WhoMoment.BEFORE_PATIENT_CONTACT,
        performed: Boolean = true,
        method: HandHygieneMethod = if (performed) HandHygieneMethod.ALCOHOL_BASED_HANDRUB else HandHygieneMethod.NOT_APPLICABLE,
        gloves: GloveUsage = if (moment.requiresGloves) GloveUsage.YES else GloveUsage.NOT_APPLICABLE,
        personnelId: UUID? = null,
        displayName: String? = null,
        observedAt: Instant = Instant.parse("2026-12-21T03:00:00Z"),
        batchId: UUID? = null,
        room: String? = "IGD"
    ): ObservationWithPersonnel = ObservationWithPersonnel(
        observation = Observation(
            id = UUID.randomUUID(),
            personnelId = personnelId,
            profession = profession,
            professionDetail = professionDetail,
            room = room,
            observedNameInput = displayName,
            observedAt = observedAt,
            moment = moment,
            handHygienePerformed = performed,
            method = method,
            glovesUsed = gloves,
            createdAt = observedAt,
            updatedAt = observedAt,
            batchId = batchId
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
        assertEquals("-", ComplianceCalculator.formatPercent(null))
    }

    @Test
    fun moment3RequiresGlovesEvenWhenHandHygieneIsPerformed() {
        val batchWithGloves = UUID.randomUUID()
        val batchNoGloves = UUID.randomUUID()
        val t = Instant.parse("2026-12-21T03:00:00Z")

        val compliantSession = WhoMoment.entries.map { m ->
            obs(
                profession = Profession.DOCTOR,
                moment = m,
                performed = true,
                method = HandHygieneMethod.SOAP_AND_WATER,
                gloves = if (m.requiresGloves) GloveUsage.YES else GloveUsage.NOT_APPLICABLE,
                batchId = batchWithGloves,
                observedAt = t
            )
        }
        val missingGlovesSession = WhoMoment.entries.map { m ->
            obs(
                profession = Profession.DOCTOR,
                moment = m,
                performed = true,
                method = HandHygieneMethod.ALCOHOL_BASED_HANDRUB,
                gloves = if (m.requiresGloves) GloveUsage.NO else GloveUsage.NOT_APPLICABLE,
                batchId = batchNoGloves,
                observedAt = t.plusSeconds(60)
            )
        }

        val range = PeriodBoundaryCalculator.calculate(ReportPeriodType.TODAY, LocalDate.of(2026, 12, 21), jakarta)
        val report = ComplianceCalculator.calculate(compliantSession + missingGlovesSession, range, jakarta)

        // 2 sessions total: only the one WITH gloves on M3 is compliant -> 50%
        assertEquals(2, report.overall.total)
        assertEquals(1, report.overall.compliant)
        assertEquals(1, report.overall.nonCompliant)
        assertEquals(50.0, report.overall.complianceRatePercent!!, 0.001)

        // M1, M2, M4, M5 are 2/2 compliant; M3 is 1/2 compliant (missing gloves failed it!)
        report.byMoment.forEach { mc ->
            val expected = if (mc.moment.requiresGloves) 1 else 2
            assertEquals("Moment ${mc.moment}", expected, mc.breakdown.compliant)
        }
    }

    @Test
    fun otherProfessionDetailsAreGroupedCaseInsensitively() {
        val b1 = UUID.randomUUID()
        val b2 = UUID.randomUUID()
        val b3 = UUID.randomUUID()
        val t = Instant.parse("2026-12-21T03:00:00Z")

        val apoteker1 = WhoMoment.entries.map { m ->
            obs(Profession.OTHER, "Apoteker", m, true, HandHygieneMethod.SOAP_AND_WATER, if (m.requiresGloves) GloveUsage.YES else GloveUsage.NOT_APPLICABLE, batchId = b1, observedAt = t)
        }
        val apoteker2 = WhoMoment.entries.map { m ->
            obs(Profession.OTHER, "apoteker", m, false, HandHygieneMethod.NOT_APPLICABLE, if (m.requiresGloves) GloveUsage.NO else GloveUsage.NOT_APPLICABLE, batchId = b2, observedAt = t)
        }
        val cs = WhoMoment.entries.map { m ->
            obs(Profession.OTHER, "CS", m, true, HandHygieneMethod.ALCOHOL_BASED_HANDRUB, if (m.requiresGloves) GloveUsage.YES else GloveUsage.NOT_APPLICABLE, batchId = b3, observedAt = t)
        }

        val range = PeriodBoundaryCalculator.calculate(ReportPeriodType.TODAY, LocalDate.of(2026, 12, 21), jakarta)
        val report = ComplianceCalculator.calculate(apoteker1 + apoteker2 + cs, range, jakarta)

        assertEquals(2, report.otherProfessionDetails.size)
        val apoDetail = report.otherProfessionDetails.first { it.detailLabel.equals("Apoteker", ignoreCase = true) }
        assertEquals(2, apoDetail.breakdown.total)
        assertEquals(1, apoDetail.breakdown.compliant)
        assertEquals(50.0, apoDetail.breakdown.complianceRatePercent!!, 0.001)

        val csDetail = report.otherProfessionDetails.first { it.detailLabel == "CS" }
        assertEquals(1, csDetail.breakdown.total)
        assertEquals(1, csDetail.breakdown.compliant)
        assertEquals(100.0, csDetail.breakdown.complianceRatePercent!!, 0.001)
    }

    @Test
    fun mahasiswaExcludedFromActiveProfessionsWhenNoLegacyRows() {
        val range = PeriodBoundaryCalculator.calculate(ReportPeriodType.TODAY, LocalDate.of(2026, 12, 21), jakarta)
        val report = ComplianceCalculator.calculate(emptyList(), range, jakarta)
        assertEquals(listOf(Profession.DOCTOR, Profession.NURSE, Profession.OTHER), report.byProfession.map { it.profession })
    }

    @Test
    fun halfOpenPeriodBoundariesRespectAsiaJakartaLocalMidnight() {
        val range = PeriodBoundaryCalculator.calculate(ReportPeriodType.TODAY, LocalDate.of(2026, 12, 21), jakarta)
        assertEquals(Instant.parse("2026-12-20T17:00:00Z"), range.startInclusive)
        assertEquals(Instant.parse("2026-12-21T17:00:00Z"), range.endExclusive)
    }

    @Test
    fun weekStartsMondayAndCrossesYearBoundaryCorrectly() {
        val range = PeriodBoundaryCalculator.calculate(ReportPeriodType.THIS_WEEK, LocalDate.of(2026, 12, 30), jakarta)
        assertEquals(LocalDate.of(2026, 12, 28), range.startDate)
        assertEquals(LocalDate.of(2027, 1, 3), range.endDate)
        assertTrue(range.endExclusive!!.isAfter(range.startInclusive))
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

    @Test
    fun roomsAreGroupedCaseInsensitivelyAndUnassignedSortedLast() {
        val t = Instant.parse("2026-12-21T03:00:00Z")
        val bIgd1 = UUID.randomUUID()
        val bIgd2 = UUID.randomUUID()
        val bIcu = UUID.randomUUID()
        val bNull = UUID.randomUUID()

        val igdCompliant = WhoMoment.entries.map { m ->
            obs(Profession.DOCTOR, null, m, true, HandHygieneMethod.SOAP_AND_WATER, if (m.requiresGloves) GloveUsage.YES else GloveUsage.NOT_APPLICABLE, batchId = bIgd1, observedAt = t, room = "IGD")
        }
        val igdNonCompliant = WhoMoment.entries.map { m ->
            obs(Profession.NURSE, null, m, false, HandHygieneMethod.NOT_APPLICABLE, if (m.requiresGloves) GloveUsage.NO else GloveUsage.NOT_APPLICABLE, batchId = bIgd2, observedAt = t, room = "igd")
        }
        val icuCompliant = WhoMoment.entries.map { m ->
            obs(Profession.NURSE, null, m, true, HandHygieneMethod.ALCOHOL_BASED_HANDRUB, if (m.requiresGloves) GloveUsage.YES else GloveUsage.NOT_APPLICABLE, batchId = bIcu, observedAt = t, room = "ICU")
        }
        val legacyNull = WhoMoment.entries.map { m ->
            obs(Profession.DOCTOR, null, m, true, HandHygieneMethod.SOAP_AND_WATER, if (m.requiresGloves) GloveUsage.YES else GloveUsage.NOT_APPLICABLE, batchId = bNull, observedAt = t, room = null)
        }

        val all = igdCompliant + igdNonCompliant + icuCompliant + legacyNull
        val range = PeriodBoundaryCalculator.calculate(ReportPeriodType.TODAY, LocalDate.of(2026, 12, 21), jakarta)
        val report = ComplianceCalculator.calculate(all, range, jakarta)

        assertEquals(listOf("ICU", "IGD", "Belum diisi"), ComplianceCalculator.extractDistinctRooms(all))
        assertEquals(3, report.byRoom.size)
        assertEquals("Belum diisi", report.byRoom.last().roomLabel)

        val igdReport = ComplianceCalculator.calculateForRoom(all, "IGD", range, jakarta)
        assertEquals(2, igdReport.overall.total)
        assertEquals(1, igdReport.overall.compliant)
        assertEquals(50.0, igdReport.overall.complianceRatePercent!!, 0.001)

        val icuReport = ComplianceCalculator.calculateForRoom(all, "icu", range, jakarta)
        assertEquals(1, icuReport.overall.total)
        assertEquals(100.0, icuReport.overall.complianceRatePercent!!, 0.001)
    }

    @Test
    fun byPersonnelGroupsSamePersonnelIdAcrossProfessionChangeAndCaseInsensitiveUnlinked() {
        val t = Instant.parse("2026-12-21T03:00:00Z")
        val pId = UUID.randomUUID()
        val s1 = WhoMoment.entries.map { m ->
            obs(Profession.NURSE, null, m, true, HandHygieneMethod.SOAP_AND_WATER, if (m.requiresGloves) GloveUsage.YES else GloveUsage.NOT_APPLICABLE, personnelId = pId, displayName = "Siti", batchId = UUID.nameUUIDFromBytes("b1".toByteArray()), observedAt = t)
        }
        val s2 = WhoMoment.entries.map { m ->
            obs(Profession.DOCTOR, null, m, true, HandHygieneMethod.SOAP_AND_WATER, if (m.requiresGloves) GloveUsage.YES else GloveUsage.NOT_APPLICABLE, personnelId = pId, displayName = "dr. Siti", batchId = UUID.nameUUIDFromBytes("b2".toByteArray()), observedAt = t.plusSeconds(60))
        }
        val u1 = WhoMoment.entries.map { m ->
            obs(Profession.NURSE, null, m, true, HandHygieneMethod.SOAP_AND_WATER, if (m.requiresGloves) GloveUsage.YES else GloveUsage.NOT_APPLICABLE, personnelId = null, displayName = "Budi", batchId = UUID.nameUUIDFromBytes("b3".toByteArray()), observedAt = t)
        }
        val u2 = WhoMoment.entries.map { m ->
            obs(Profession.NURSE, null, m, false, HandHygieneMethod.NOT_APPLICABLE, if (m.requiresGloves) GloveUsage.NO else GloveUsage.NOT_APPLICABLE, personnelId = null, displayName = "budi", batchId = UUID.nameUUIDFromBytes("b4".toByteArray()), observedAt = t.plusSeconds(60))
        }
        val range = PeriodBoundaryCalculator.calculate(ReportPeriodType.TODAY, LocalDate.of(2026, 12, 21), jakarta)
        val report = ComplianceCalculator.calculate(s1 + s2 + u1 + u2, range, jakarta)

        assertEquals(2, report.byPersonnel.size)
        val linked = report.byPersonnel.first { it.personnelId == pId }
        assertEquals(2, linked.breakdown.total)
        val unlinked = report.byPersonnel.first { it.personnelId == null }
        assertEquals(2, unlinked.breakdown.total)
        assertEquals(1, unlinked.breakdown.compliant)
    }
}
