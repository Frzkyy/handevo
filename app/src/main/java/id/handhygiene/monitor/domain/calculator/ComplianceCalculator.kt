package id.handhygiene.monitor.domain.calculator

import id.handhygiene.monitor.domain.model.GloveUsage
import id.handhygiene.monitor.domain.model.HandHygieneMethod
import id.handhygiene.monitor.domain.model.ObservationWithPersonnel
import id.handhygiene.monitor.domain.model.Profession
import id.handhygiene.monitor.domain.model.ReportPeriodType
import id.handhygiene.monitor.domain.model.TimeRange
import id.handhygiene.monitor.domain.model.WhoMoment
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
    /** Denominator excludes NOT_APPLICABLE per `docs/03-DATA-MODEL-AND-BUSINESS-RULES.md`. */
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
    val trends: List<TrendPoint>
)

/**
 * Single source of truth for compliance formulas used by BOTH the Dashboard UI
 * and the Excel (.xlsx) workbook exporter.
 */
object ComplianceCalculator {

    private val indonesianLocale = Locale("id", "ID")
    private val dayLabelFmt = DateTimeFormatter.ofPattern("dd MMM", indonesianLocale)
    private val monthLabelFmt = DateTimeFormatter.ofPattern("MMM yy", indonesianLocale)

    fun calculate(
        records: List<ObservationWithPersonnel>,
        timeRange: TimeRange,
        zoneId: ZoneId
    ): ComplianceReport {
        val validRecords = records.filter { it.observation.deletedAt == null && it.observation.isValidOpportunity }

        val overall = breakdownOf(validRecords)

        val byMoment = WhoMoment.entries.map { moment ->
            MomentCompliance(
                moment = moment,
                breakdown = breakdownOf(validRecords.filter { it.observation.moment == moment })
            )
        }

        val byProfession = Profession.entries.map { profession ->
            ProfessionCompliance(
                profession = profession,
                breakdown = breakdownOf(validRecords.filter { it.observation.profession == profession })
            )
        }

        val byPersonnel = validRecords
            .groupBy { row ->
                val obs = row.observation
                if (obs.personnelId != null) {
                    PersonnelGroupKey(obs.personnelId, obs.profession, row.resolvedDisplayName ?: "Tenaga Kesehatan")
                } else {
                    PersonnelGroupKey(null, obs.profession, "Tanpa nama (${obs.profession.labelId})")
                }
            }
            .map { (key, rows) ->
                PersonnelCompliance(
                    personnelId = key.personnelId,
                    displayName = key.displayName,
                    profession = key.profession,
                    breakdown = breakdownOf(rows)
                )
            }
            .sortedWith(
                compareBy<PersonnelCompliance> { it.personnelId == null }
                    .thenBy { it.profession.ordinal }
                    .thenBy { it.displayName.lowercase(Locale.ROOT) }
            )

        val handrub = validRecords.count { it.observation.method == HandHygieneMethod.ALCOHOL_BASED_HANDRUB }
        val soap = validRecords.count { it.observation.method == HandHygieneMethod.SOAP_AND_WATER }
        val methodNa = validRecords.count { it.observation.method == HandHygieneMethod.NOT_APPLICABLE }

        val gloveYes = validRecords.count { it.observation.glovesUsed == GloveUsage.YES }
        val gloveNo = validRecords.count { it.observation.glovesUsed == GloveUsage.NO }
        val gloveNa = validRecords.count { it.observation.glovesUsed == GloveUsage.NOT_APPLICABLE }

        val trends = buildTrends(validRecords, timeRange, zoneId)

        return ComplianceReport(
            overall = overall,
            byMoment = byMoment,
            byProfession = byProfession,
            byPersonnel = byPersonnel,
            methodDistribution = MethodDistribution(handrub, soap, methodNa),
            gloveDistribution = GloveDistribution(gloveYes, gloveNo, gloveNa),
            trends = trends
        )
    }

    private fun breakdownOf(rows: List<ObservationWithPersonnel>): ComplianceBreakdown {
        val total = rows.size
        val compliant = rows.count { it.observation.isCompliant }
        return ComplianceBreakdown(
            total = total,
            compliant = compliant,
            nonCompliant = total - compliant
        )
    }

    private fun buildTrends(
        rows: List<ObservationWithPersonnel>,
        timeRange: TimeRange,
        zoneId: ZoneId
    ): List<TrendPoint> {
        if (rows.isEmpty()) return emptyList()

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
            rows.groupBy { YearMonth.from(it.observation.observedAt.atZone(zoneId)) }
                .toSortedMap()
                .map { (ym, group) ->
                    TrendPoint(
                        label = ym.atDay(1).format(monthLabelFmt),
                        total = group.size,
                        compliant = group.count { it.observation.isCompliant }
                    )
                }
        } else {
            rows.groupBy { it.observation.observedAt.atZone(zoneId).toLocalDate() }
                .toSortedMap()
                .map { (date: LocalDate, group) ->
                    TrendPoint(
                        label = date.format(dayLabelFmt),
                        total = group.size,
                        compliant = group.count { it.observation.isCompliant }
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
