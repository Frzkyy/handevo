package id.handhygiene.monitor.domain.calculator

import id.handhygiene.monitor.domain.model.GloveUsage
import id.handhygiene.monitor.domain.model.HandHygieneMethod
import id.handhygiene.monitor.domain.model.ObservationWithPersonnel
import id.handhygiene.monitor.domain.model.Profession
import id.handhygiene.monitor.domain.model.ReportPeriodType
import id.handhygiene.monitor.domain.model.TimeRange
import id.handhygiene.monitor.domain.model.WhoMoment
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

data class ComplianceBreakdown(
    val total: Int,
    val compliant: Int,
    val nonCompliant: Int
) {
    /** Null when [total] == 0 so callers never show NaN or Infinity. */
    val complianceRatePercent: Double?
        get() = if (total == 0) null else (compliant.toDouble() / total.toDouble()) * 100.0
}

data class MomentCompliance(
    val moment: WhoMoment,
    val breakdown: ComplianceBreakdown
)

data class ProfessionCompliance(
    val profession: Profession,
    val breakdown: ComplianceBreakdown,
    /** Set for custom professions entered under [Profession.OTHER]. */
    val detailLabel: String? = null
) {
    val label: String get() = profession.displayLabel(detailLabel)
}

/** Detailed sub-profession compliance inside `Profession.OTHER` (e.g., Apoteker, CS, Labor). */
data class ProfessionDetailCompliance(
    val detailLabel: String,
    val breakdown: ComplianceBreakdown
)

data class PersonnelCompliance(
    val personnelId: UUID?,
    val displayName: String,
    val profession: Profession,
    val professionDetail: String?,
    val breakdown: ComplianceBreakdown
)

data class MethodDistribution(
    val handrubCount: Int,
    val soapAndWaterCount: Int,
    val notApplicableCount: Int
) {
    val performedTotal: Int get() = handrubCount + soapAndWaterCount
    val handrubPercent: Double?
        get() = if (performedTotal == 0) null else (handrubCount.toDouble() / performedTotal) * 100.0
    val soapAndWaterPercent: Double?
        get() = if (performedTotal == 0) null else (soapAndWaterCount.toDouble() / performedTotal) * 100.0
}

data class GloveDistribution(
    val yesCount: Int,
    val noCount: Int,
    val notApplicableCount: Int
) {
    /** Denominator excludes NOT_APPLICABLE. */
    val applicableTotal: Int get() = yesCount + noCount
    val yesPercent: Double?
        get() = if (applicableTotal == 0) null else (yesCount.toDouble() / applicableTotal) * 100.0
    val noPercent: Double?
        get() = if (applicableTotal == 0) null else (noCount.toDouble() / applicableTotal) * 100.0
}

data class TrendPoint(
    val label: String,
    val total: Int,
    val compliant: Int
) {
    val complianceRatePercent: Double?
        get() = if (total == 0) null else (compliant.toDouble() / total.toDouble()) * 100.0
}

/** Compliance summary for a specific ward / room (case-insensitive grouping). */
data class RoomCompliance(
    val roomLabel: String,
    val breakdown: ComplianceBreakdown
)

data class ComplianceReport(
    val overall: ComplianceBreakdown,
    val byMoment: List<MomentCompliance>,
    val byProfession: List<ProfessionCompliance>,
    val otherProfessionDetails: List<ProfessionDetailCompliance>,
    val byRoom: List<RoomCompliance> = emptyList(),
    val byPersonnel: List<PersonnelCompliance>,
    val methodDistribution: MethodDistribution,
    val gloveDistribution: GloveDistribution,
    val trends: List<TrendPoint>
)

/**
 * Single evaluation session representing 1 recorded person check (all rows sharing a `batchId`,
 * or 1 legacy single-moment row where `batchId == null`).
 *
 * **Handevo compliance rule:**
 * - M1, M2, M4, M5: Compliant when method is `Handwash` or `Handrub` (NOT `Tidak`).
 * - M3 (After body fluid exposure risk): Compliant ONLY when method is `Handwash` or `Handrub`
 *   **AND** `glovesUsed == GloveUsage.YES`.
 * - Overall batch session: **PATUH** ONLY when all 5/5 WHO Moments are individually compliant.
 */
data class EvaluationSession(
    val sessionKey: UUID,
    val personnelId: UUID?,
    val displayName: String,
    val profession: Profession,
    val professionDetail: String?,
    val observedAt: Instant,
    val isBatch: Boolean,
    val rows: List<ObservationWithPersonnel>,
    val compliantMomentSet: Set<WhoMoment>,
    val isCompliant: Boolean,
    val moment3Gloves: GloveUsage,
    val room: String = UNASSIGNED_ROOM_LABEL
) {
    val totalMomentsInSession: Int get() = rows.size
    val compliantMomentsCount: Int get() = compliantMomentSet.size

    companion object {
        const val UNASSIGNED_ROOM_LABEL = "Belum diisi"
    }
}

/**
 * Single source of truth for compliance formulas used by Dashboard UI,
 * Reports UI, History summary, and Excel (.xlsx) workbook exporter.
 */
object ComplianceCalculator {

    private val indonesianLocale = Locale("id", "ID")
    private val dayLabelFmt = DateTimeFormatter.ofPattern("dd MMM", indonesianLocale)
    private val monthLabelFmt = DateTimeFormatter.ofPattern("MMM yy", indonesianLocale)

    /** Groups valid raw DB rows into 1 [EvaluationSession] per recorded check (no ×5 inflation). */
    fun groupIntoSessions(records: List<ObservationWithPersonnel>): List<EvaluationSession> {
        val valid = records.filter { it.observation.deletedAt == null && it.observation.isValidOpportunity }
        if (valid.isEmpty()) return emptyList()

        return valid
            .groupBy { it.observation.batchId ?: it.observation.id }
            .map { (key, rows) ->
                val ordered = rows.sortedBy { it.observation.moment.number }
                val first = ordered.first()
                val obs0 = first.observation
                val isBatch = obs0.batchId != null

                val compliantMoments = ordered
                    .filter { it.observation.isCompliant }
                    .map { it.observation.moment }
                    .toSet()

                val sessionCompliant = if (isBatch) {
                    compliantMoments.size == WhoMoment.entries.size
                } else {
                    obs0.isCompliant
                }

                val m3Gloves = ordered
                    .firstOrNull { it.observation.moment.requiresGloves }
                    ?.observation?.glovesUsed
                    ?: obs0.glovesUsed

                val detail = obs0.professionDetail?.trim()?.takeIf { it.isNotEmpty() }
                val displayName = first.resolvedDisplayName
                    ?: "Tanpa nama (${obs0.profession.displayLabel(detail)})"

                val roomLabel = obs0.room?.trim()?.takeIf { it.isNotEmpty() }
                    ?: EvaluationSession.UNASSIGNED_ROOM_LABEL

                EvaluationSession(
                    sessionKey = key,
                    personnelId = obs0.personnelId,
                    displayName = displayName,
                    profession = obs0.profession,
                    professionDetail = detail,
                    observedAt = obs0.observedAt,
                    isBatch = isBatch,
                    rows = ordered,
                    compliantMomentSet = compliantMoments,
                    isCompliant = sessionCompliant,
                    moment3Gloves = m3Gloves,
                    room = roomLabel
                )
            }
            .sortedBy { it.observedAt }
    }

    fun calculate(
        records: List<ObservationWithPersonnel>,
        timeRange: TimeRange,
        zoneId: ZoneId
    ): ComplianceReport {
        val validRows = records.filter { it.observation.deletedAt == null && it.observation.isValidOpportunity }
        val sessions = groupIntoSessions(validRows)

        val overall = breakdownOfSessions(sessions)

        val byMoment = WhoMoment.entries.map { moment ->
            val momentRows = validRows.filter { it.observation.moment == moment }
            MomentCompliance(
                moment = moment,
                breakdown = breakdownOfRows(momentRows)
            )
        }

        // Always list active professions (Doctor, Nurse, Other). Include legacy Student only if data exists.
        val hasLegacyStudent = sessions.any { it.profession == Profession.STUDENT }
        val reportProfessions = if (hasLegacyStudent) Profession.entries else Profession.activeEntries

        // Detailed breakdown inside `Profession.OTHER` (e.g., Apoteker, CS, Labor)
        val otherSessions = sessions.filter { it.profession == Profession.OTHER }
        val otherDetails = otherSessions
            .groupBy { session ->
                session.professionDetail?.trim()?.takeIf { it.isNotEmpty() }?.lowercase(Locale.ROOT)
            }
            .map { (key, list) ->
                val label = if (key == null) {
                    UNSPECIFIED_PROFESSION_DETAIL_LABEL
                } else {
                    list.firstNotNullOfOrNull { it.professionDetail?.trim()?.takeIf(String::isNotEmpty) } ?: key
                }
                ProfessionDetailCompliance(
                    detailLabel = label,
                    breakdown = breakdownOfSessions(list)
                )
            }
            .sortedWith(
                compareBy<ProfessionDetailCompliance> { it.detailLabel == UNSPECIFIED_PROFESSION_DETAIL_LABEL }
                    .thenBy { it.detailLabel.lowercase(Locale.ROOT) }
            )

        // Each custom profession gets its own row (Dokter | Perawat | CS | ...).
        val byProfession = reportProfessions.flatMap { profession ->
            if (profession == Profession.OTHER && otherDetails.isNotEmpty()) {
                otherDetails.map {
                    ProfessionCompliance(
                        profession = profession,
                        breakdown = it.breakdown,
                        detailLabel = it.detailLabel
                    )
                }
            } else {
                listOf(
                    ProfessionCompliance(
                        profession = profession,
                        breakdown = breakdownOfSessions(sessions.filter { it.profession == profession })
                    )
                )
            }
        }

        val byPersonnel = sessions
            .groupBy { session ->
                if (session.personnelId != null) {
                    PersonnelGroupKey(
                        personnelId = session.personnelId,
                        profession = null,
                        professionDetail = null,
                        normalizedDisplayName = ""
                    )
                } else {
                    PersonnelGroupKey(
                        personnelId = null,
                        profession = session.profession,
                        professionDetail = session.professionDetail?.lowercase(Locale.ROOT),
                        normalizedDisplayName = session.displayName.trim().lowercase(Locale.ROOT)
                    )
                }
            }
            .map { (key, list) ->
                val latest = list.last()
                PersonnelCompliance(
                    personnelId = key.personnelId,
                    displayName = latest.displayName,
                    profession = latest.profession,
                    professionDetail = latest.professionDetail,
                    breakdown = breakdownOfSessions(list)
                )
            }
            .sortedWith(
                compareBy<PersonnelCompliance> { it.personnelId == null }
                    .thenBy { it.profession.ordinal }
                    .thenBy { it.displayName.lowercase(Locale.ROOT) }
            )

        // Keep raw distributions for Excel Sheet 5 consistency
        val handrub = validRows.count { it.observation.method == HandHygieneMethod.ALCOHOL_BASED_HANDRUB }
        val soap = validRows.count { it.observation.method == HandHygieneMethod.SOAP_AND_WATER }
        val methodNa = validRows.count { it.observation.method == HandHygieneMethod.NOT_APPLICABLE }

        val gloveYes = validRows.count { it.observation.glovesUsed == GloveUsage.YES }
        val gloveNo = validRows.count { it.observation.glovesUsed == GloveUsage.NO }
        val gloveNa = validRows.count { it.observation.glovesUsed == GloveUsage.NOT_APPLICABLE }

        val trends = buildSessionTrends(sessions, timeRange, zoneId) { it.isCompliant }

        // Per-room breakdown grouped case-insensitively (legacy rows with null room -> "Belum diisi")
        val byRoom = sessions
            .groupBy { it.room.trim().lowercase(Locale.ROOT) }
            .map { (key, list) ->
                val label = if (key == EvaluationSession.UNASSIGNED_ROOM_LABEL.lowercase(Locale.ROOT)) {
                    EvaluationSession.UNASSIGNED_ROOM_LABEL
                } else {
                    list.firstOrNull()?.room?.trim() ?: key
                }
                RoomCompliance(
                    roomLabel = label,
                    breakdown = breakdownOfSessions(list)
                )
            }
            .sortedWith(
                compareBy<RoomCompliance> { it.roomLabel == EvaluationSession.UNASSIGNED_ROOM_LABEL }
                    .thenBy { it.roomLabel.lowercase(Locale.ROOT) }
            )

        return ComplianceReport(
            overall = overall,
            byMoment = byMoment,
            byProfession = byProfession,
            otherProfessionDetails = otherDetails,
            byRoom = byRoom,
            byPersonnel = byPersonnel,
            methodDistribution = MethodDistribution(handrub, soap, methodNa),
            gloveDistribution = GloveDistribution(gloveYes, gloveNo, gloveNa),
            trends = trends
        )
    }

    /** Returns normalized room labels present in [records] (sorted, "Belum diisi" last). */
    fun extractDistinctRooms(records: List<ObservationWithPersonnel>): List<String> =
        groupIntoSessions(records)
            .groupBy { it.room.trim().lowercase(Locale.ROOT) }
            .map { (key, list) ->
                if (key == EvaluationSession.UNASSIGNED_ROOM_LABEL.lowercase(Locale.ROOT)) {
                    EvaluationSession.UNASSIGNED_ROOM_LABEL
                } else {
                    list.first().room.trim()
                }
            }
            .sortedWith(
                compareBy<String> { it == EvaluationSession.UNASSIGNED_ROOM_LABEL }
                    .thenBy { it.lowercase(Locale.ROOT) }
            )

    /** Filters records to a specific room (case-insensitive) and computes its report using identical rules. */
    fun calculateForRoom(
        records: List<ObservationWithPersonnel>,
        roomLabel: String?,
        timeRange: TimeRange,
        zoneId: ZoneId
    ): ComplianceReport {
        if (roomLabel == null) return calculate(records, timeRange, zoneId)
        val target = roomLabel.trim().lowercase(Locale.ROOT)
        val filtered = records.filter { row ->
            val r = row.observation.room?.trim()?.takeIf { it.isNotEmpty() }
                ?: EvaluationSession.UNASSIGNED_ROOM_LABEL
            r.lowercase(Locale.ROOT) == target
        }
        return calculate(filtered, timeRange, zoneId)
    }

    /** Reuses the exact same domain rules for profession-scoped Dashboard views. */
    fun calculateForProfession(
        records: List<ObservationWithPersonnel>,
        profession: Profession,
        timeRange: TimeRange,
        zoneId: ZoneId
    ): ComplianceReport = calculate(
        records = records.filter { it.observation.profession == profession },
        timeRange = timeRange,
        zoneId = zoneId
    )

    private fun breakdownOfSessions(sessions: List<EvaluationSession>): ComplianceBreakdown {
        val total = sessions.size
        val compliant = sessions.count { it.isCompliant }
        return ComplianceBreakdown(
            total = total,
            compliant = compliant,
            nonCompliant = total - compliant
        )
    }

    private fun breakdownOfRows(rows: List<ObservationWithPersonnel>): ComplianceBreakdown {
        val total = rows.size
        val compliant = rows.count { it.observation.isCompliant }
        return ComplianceBreakdown(
            total = total,
            compliant = compliant,
            nonCompliant = total - compliant
        )
    }

    private fun buildSessionTrends(
        sessions: List<EvaluationSession>,
        timeRange: TimeRange,
        zoneId: ZoneId,
        numeratorPredicate: (EvaluationSession) -> Boolean
    ): List<TrendPoint> {
        if (sessions.isEmpty()) return emptyList()

        val useMonthly = when (timeRange.periodType) {
            ReportPeriodType.THIS_YEAR, ReportPeriodType.ALL_TIME -> true
            ReportPeriodType.CUSTOM -> {
                val start = timeRange.startDate
                val end = timeRange.endDate
                start != null && end != null && java.time.temporal.ChronoUnit.DAYS.between(start, end) > 62
            }
            else -> false
        }

        return if (useMonthly) {
            sessions.groupBy { YearMonth.from(it.observedAt.atZone(zoneId)) }
                .toSortedMap()
                .map { (ym, group) ->
                    TrendPoint(
                        label = ym.atDay(1).format(monthLabelFmt),
                        total = group.size,
                        compliant = group.count(numeratorPredicate)
                    )
                }
        } else {
            sessions.groupBy { it.observedAt.atZone(zoneId).toLocalDate() }
                .toSortedMap()
                .map { (date: LocalDate, group) ->
                    TrendPoint(
                        label = date.format(dayLabelFmt),
                        total = group.size,
                        compliant = group.count(numeratorPredicate)
                    )
                }
        }
    }

    const val UNSPECIFIED_PROFESSION_DETAIL_LABEL = "Belum dirinci"

    fun formatPercent(value: Double?): String =
        if (value == null) "-" else String.format(Locale("id", "ID"), "%.1f%%", value)

    private data class PersonnelGroupKey(
        val personnelId: UUID?,
        val profession: Profession?,
        val professionDetail: String?,
        val normalizedDisplayName: String
    )
}
