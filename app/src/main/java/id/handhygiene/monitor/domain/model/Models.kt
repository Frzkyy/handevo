package id.handhygiene.monitor.domain.model

import java.time.Instant
import java.time.LocalDate
import java.util.UUID

data class PersonnelIdentity(
    val id: UUID,
    val displayName: String,
    val normalizedName: String,
    val profession: Profession,
    val professionDetail: String? = null,
    val isActive: Boolean = true,
    val createdAt: Instant,
    val updatedAt: Instant
)

data class PersonnelNameAlias(
    val id: UUID,
    val personnelId: UUID,
    val rawAlias: String,
    val normalizedAlias: String,
    val createdAt: Instant
)

data class PersonnelSummary(
    val identity: PersonnelIdentity,
    val observationCount: Int,
    val aliasCount: Int
)

data class Observation(
    val id: UUID,
    val personnelId: UUID?,
    val profession: Profession,
    val professionDetail: String? = null,
    val observedNameInput: String? = null,
    val observedAt: Instant,
    val moment: WhoMoment,
    val handHygienePerformed: Boolean,
    val method: HandHygieneMethod,
    val glovesUsed: GloveUsage,
    val notes: String? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
    val deletedAt: Instant? = null,
    val batchId: UUID? = null
) {
    /**
     * Compliance rule:
     * - Method must be Handwash (SOAP_AND_WATER) or Handrub (ALCOHOL_BASED_HANDRUB) — NOT "Tidak".
     * - For Moment 3 (After body fluid exposure risk), gloves (GloveUsage.YES) are MANDATORY;
     *   missing gloves renders Moment 3 non-compliant even if hand hygiene was performed.
     */
    val isCompliant: Boolean
        get() {
            val methodOk = handHygienePerformed &&
                (method == HandHygieneMethod.ALCOHOL_BASED_HANDRUB ||
                    method == HandHygieneMethod.SOAP_AND_WATER)
            if (!methodOk) return false
            return if (moment.requiresGloves) {
                glovesUsed == GloveUsage.YES
            } else {
                true
            }
        }

    val isValidOpportunity: Boolean
        get() = when {
            handHygienePerformed -> method == HandHygieneMethod.ALCOHOL_BASED_HANDRUB ||
                method == HandHygieneMethod.SOAP_AND_WATER
            else -> method == HandHygieneMethod.NOT_APPLICABLE
        }
}

data class ObservationWithPersonnel(
    val observation: Observation,
    val personnelDisplayName: String?,
    val personnelIsActive: Boolean?
) {
    val resolvedDisplayName: String?
        get() = personnelDisplayName ?: observation.observedNameInput?.takeIf { it.isNotBlank() }
}

data class AppSettings(
    val hospitalName: String = "",
    val unitName: String = "",
    val observerName: String = "",
    val timeZoneId: String = DEFAULT_TIME_ZONE_ID
) {
    companion object {
        const val DEFAULT_TIME_ZONE_ID = "Asia/Jakarta"
    }
}

enum class ReportPeriodType(val labelId: String) {
    TODAY("Hari ini"),
    THIS_WEEK("Minggu ini"),
    THIS_MONTH("Bulan ini"),
    THIS_YEAR("Tahun ini"),
    ALL_TIME("Semua waktu"),
    CUSTOM("Rentang khusus")
}

data class TimeRange(
    val periodType: ReportPeriodType,
    val startInclusive: Instant?,
    val endExclusive: Instant?,
    val startDate: LocalDate?,
    val endDate: LocalDate?,
    val zoneId: String
)
