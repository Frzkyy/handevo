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
    val breakdown: ComplianceBreakdown
)

data class PersonnelCompliance(
    val personnelId: UUID?,
    val displayName: String,
    val profession: Profession,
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

data class ComplianceReport(
    val overall: ComplianceBreakdown,
    val byMoment: List<MomentCompliance>,
    val byProfession: List<ProfessionCompliance>,
    val byPersonnel: List<PersonnelCompliance>,
    val methodDistribution: MethodDistribution,
    val gloveDistribution: GloveDistribution,
    val trends: List<TrendPoint>,
    val handrubTrends: List<TrendPoint> = emptyList(),
    val gloveTrends: List<TrendPoint> = emptyList()
)

/**
 * Single evaluation session representing 1 recorded person check (all rows sharing a `batchId`,
 * or 1 legacy single-moment row where `batchId == null`).
 *
 * **Handevo compliance rule (RSUD Indrasari Rengat):**
 * - For a batch evaluation: **COMPLIANT (Patuh) ONLY when all 5/5 WHO Moments are complied with**.
 *   Even 4/5, 3/5, 2/5, 1/5, or 0/5 — regardless of hand sanitizer or gloves — is **NON-COMPLIANT**.
 * - For a legacy single row without `batchId`: uses its individual `isCompliant` flag.
 */
data class EvaluationSession(
    val sessionKey: UUID,
    val personnelId: UUID?,
    val displayName: String,
    val profession: Profession,
    val observedAt: Instant,
    val isBatch: Boolean,
    val rows: List<ObservationWithPersonnel>,
    val compliantMomentSet: Set<WhoMoment>,
    val isCompliant: Boolean,
    val method: HandHygieneMethod,
    val glovesUsed: GloveUsage
) {
    val totalMomentsInSession: Int get() = rows.size
    val compliantMomentsCount: Int get() = compliantMomentSet.size
}

/**
 * Single source of truth for compliance formulas used by BOTH the Dashboard UI,
 * History summary, and the Excel (.xlsx) workbook exporter.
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

                // Strict 5/5 rule for batch evaluations: anything < 5 is NON-COMPLIANT.
                val sessionCompliant = if (isBatch) {
                    compliantMoments.size == WhoMoment.entries.size
                } else {
                    obs0.isCompliant
                }

                // Representative method for the evaluation session.
                val sessionMethod = ordered
                    .firstOrNull {
                        it.observation.method == HandHygieneMethod.ALCOHOL_BASED_HANDRUB ||
                            it.observation.method == HandHygieneMethod.SOAP_AND_WATER
                    }?.observation?.method
                    ?: HandHygieneMethod.NOT_APPLICABLE

                val displayName = first.resolvedDisplayName
                    ?: "Tanpa nama (${obs0.profession.labelId})"

                EvaluationSession(
                    sessionKey = key,
                    personnelId = obs0.personnelId,
                    displayName = displayName,
                    profession = obs0.profession,
                    observedAt = obs0.observedAt,
                    isBatch = isBatch,
                    rows = ordered,
                    compliantMomentSet = compliantMoments,
                    isCompliant = sessionCompliant,
                    method = sessionMethod,
                    glovesUsed = obs0.glovesUsed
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

        // Per-moment counts come from valid rows of each moment (1 per session for that moment).
        val byMoment = WhoMoment.entries.map { moment ->
            val momentRows = validRows.filter { it.observation.moment == moment }
            MomentCompliance(
                moment = moment,
                breakdown = breakdownOfRows(momentRows)
            )
        }

        val byProfession = Profession.entries.map { profession ->
            ProfessionCompliance(
                profession = profession,
                breakdown = breakdownOfSessions(sessions.filter { it.profession == profession })
            )
        }

        val byPersonnel = sessions
            .groupBy { session ->
                PersonnelGroupKey(
                    personnelId = session.personnelId,
                    profession = session.profession,
                    displayName = session.displayName
                )
            }
            .map { (key, list) ->
                PersonnelCompliance(
                    personnelId = key.personnelId,
                    displayName = key.displayName,
                    profession = key.profession,
                    breakdown = breakdownOfSessions(list)
                )
            }
            .sortedWith(
                compareBy<PersonnelCompliance> { it.personnelId == null }
                    .thenBy { it.profession.ordinal }
                    .thenBy { it.displayName.lowercase(Locale.ROOT) }
            )

        val handrub = sessions.count { it.method == HandHygieneMethod.ALCOHOL_BASED_HANDRUB }
        val soap = sessions.count { it.method == HandHygieneMethod.SOAP_AND_WATER }
        val methodNa = sessions.count { it.method == HandHygieneMethod.NOT_APPLICABLE }

        val gloveYes = sessions.count { it.glovesUsed == GloveUsage.YES }
        val gloveNo = sessions.count { it.glovesUsed == GloveUsage.NO }
        val gloveNa = sessions.count { it.glovesUsed == GloveUsage.NOT_APPLICABLE }

        val trends = buildSessionTrends(sessions, timeRange, zoneId) { it.isCompliant }
        val handrubTrends = buildSessionTrends(
            sessions.filter { it.method != HandHygieneMethod.NOT_APPLICABLE },
            timeRange,
            zoneId
        ) { it.method == HandHygieneMethod.ALCOHOL_BASED_HANDRUB }
        val gloveTrends = buildSessionTrends(
            sessions.filter { it.glovesUsed != GloveUsage.NOT_APPLICABLE },
            timeRange,
            zoneId
        ) { it.glovesUsed == GloveUsage.YES }

        return ComplianceReport(
            overall = overall,
            byMoment = byMoment,
            byProfession = byProfession,
            byPersonnel = byPersonnel,
            methodDistribution = MethodDistribution(handrub, soap, methodNa),
            gloveDistribution = GloveDistribution(gloveYes, gloveNo, gloveNa),
            trends = trends,
            handrubTrends = handrubTrends,
            gloveTrends = gloveTrends
        )
    }

    /** Reuses the exact same domain rules for profession-scoped Dashboard views (Point 5). */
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

    fun formatPercent(value: Double?): String =
        if (value == null) "-" else String.format(Locale("id", "ID"), "%.1f%%", value)

    private data class PersonnelGroupKey(
        val personnelId: UUID?,
        val profession: Profession,
        val displayName: String
    )
}
