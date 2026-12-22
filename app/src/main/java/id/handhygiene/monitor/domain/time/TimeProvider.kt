package id.handhygiene.monitor.domain.time

import id.handhygiene.monitor.domain.model.ReportPeriodType
import id.handhygiene.monitor.domain.model.TimeRange
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

interface TimeProvider {
    fun now(): Instant
    fun today(zoneId: ZoneId): LocalDate = now().atZone(zoneId).toLocalDate()
}

object SystemTimeProvider : TimeProvider {
    override fun now(): Instant = Instant.now()
}

/**
 * Date/time boundary calculations using explicit local calendar days and half-open
 * intervals `[startInclusive, endExclusive)` converted to UTC [Instant]s.
 */
object PeriodBoundaryCalculator {

    val WEEK_START: DayOfWeek = DayOfWeek.MONDAY

    private val INDONESIAN_LOCALE = Locale("id", "ID")
    val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy", INDONESIAN_LOCALE)
    val SHORT_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy", INDONESIAN_LOCALE)
    val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", INDONESIAN_LOCALE)
    val DATE_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm", INDONESIAN_LOCALE)
    val FILE_TIMESTAMP_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmm", Locale.US)

    fun safeZoneId(zoneIdString: String): ZoneId =
        runCatching { ZoneId.of(zoneIdString) }
            .getOrElse { ZoneId.of("Asia/Jakarta") }

    fun dayRange(date: LocalDate, zoneId: ZoneId): Pair<Instant, Instant> {
        val start = date.atStartOfDay(zoneId).toInstant()
        val end = date.plusDays(1).atStartOfDay(zoneId).toInstant()
        return start to end
    }

    fun calculate(
        periodType: ReportPeriodType,
        referenceDate: LocalDate,
        zoneId: ZoneId,
        customStart: LocalDate? = null,
        customEnd: LocalDate? = null
    ): TimeRange {
        val (startDate, endDate) = when (periodType) {
            ReportPeriodType.TODAY -> referenceDate to referenceDate
            ReportPeriodType.THIS_WEEK -> {
                val start = referenceDate.with(TemporalAdjusters.previousOrSame(WEEK_START))
                start to start.plusDays(6)
            }
            ReportPeriodType.THIS_MONTH -> {
                val start = referenceDate.withDayOfMonth(1)
                start to start.withDayOfMonth(start.lengthOfMonth())
            }
            ReportPeriodType.THIS_YEAR -> {
                val start = referenceDate.withDayOfYear(1)
                start to referenceDate.withDayOfYear(start.lengthOfYear())
            }
            ReportPeriodType.ALL_TIME -> null to null
            ReportPeriodType.CUSTOM -> {
                val s = customStart ?: referenceDate
                val e = customEnd ?: referenceDate
                require(!s.isAfter(e)) { "Tanggal mulai tidak boleh melewati tanggal selesai." }
                s to e
            }
        }

        val startInstant = startDate?.atStartOfDay(zoneId)?.toInstant()
        val endInstant = endDate?.plusDays(1)?.atStartOfDay(zoneId)?.toInstant()

        return TimeRange(
            periodType = periodType,
            startInclusive = startInstant,
            endExclusive = endInstant,
            startDate = startDate,
            endDate = endDate,
            zoneId = zoneId.id
        )
    }

    fun formatPeriodLabel(range: TimeRange): String {
        val start = range.startDate
        val end = range.endDate
        return when {
            range.periodType == ReportPeriodType.ALL_TIME || start == null || end == null ->
                "Semua waktu"
            start == end -> start.format(DATE_FORMATTER)
            else -> "${start.format(DATE_FORMATTER)} – ${end.format(DATE_FORMATTER)}"
        }
    }

    fun formatLocalDate(instant: Instant, zoneId: ZoneId): String =
        instant.atZone(zoneId).toLocalDate().format(SHORT_DATE_FORMATTER)

    fun formatLocalTime(instant: Instant, zoneId: ZoneId): String =
        instant.atZone(zoneId).toLocalTime().format(TIME_FORMATTER)

    fun formatLocalDateTime(instant: Instant, zoneId: ZoneId): String =
        instant.atZone(zoneId).format(DATE_TIME_FORMATTER)
}
