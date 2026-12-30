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
    val batchId: UUID? = null,
    val room: String? = null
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

/**
 * Unsubmitted (in-progress) evaluation session. Kept strictly separate from [Observation]
 * so drafts never affect Dashboard charts, Reports, or Excel exports until explicitly committed.
 */
data class DraftEvaluation(
    val id: UUID,
    val personnelId: UUID?,
    val profession: Profession?,
    val professionDetail: String? = null,
    val observedNameInput: String? = null,
    val observedAt: Instant,
    val m1Method: HandHygieneMethod? = null,
    val m2Method: HandHygieneMethod? = null,
    val m3Method: HandHygieneMethod? = null,
    val m3Gloves: GloveUsage? = null,
    val m4Method: HandHygieneMethod? = null,
    val m5Method: HandHygieneMethod? = null,
    val room: String? = null,
    val notes: String? = null,
    val createdAt: Instant,
    val updatedAt: Instant
) {
    fun methodFor(moment: WhoMoment): HandHygieneMethod? = when (moment) {
        WhoMoment.BEFORE_PATIENT_CONTACT -> m1Method
        WhoMoment.BEFORE_CLEAN_ASEPTIC_PROCEDURE -> m2Method
        WhoMoment.AFTER_BODY_FLUID_EXPOSURE_RISK -> m3Method
        WhoMoment.AFTER_PATIENT_CONTACT -> m4Method
        WhoMoment.AFTER_PATIENT_SURROUNDINGS -> m5Method
    }

    val filledMomentsCount: Int
        get() = WhoMoment.entries.count { m ->
            val hasMethod = methodFor(m) != null
            val hasGloves = !m.requiresGloves || (m3Gloves == GloveUsage.YES || m3Gloves == GloveUsage.NO)
            hasMethod && hasGloves
        }
}

data class AppSettings(
    val hospitalName: String = "",
    val unitName: String = "",
    val observerName: String = "",
    val timeZoneId: String = DEFAULT_TIME_ZONE_ID,
    val autoBackupEnabled: Boolean = true,
    val autoBackupIntervalDays: Int = DEFAULT_AUTO_BACKUP_INTERVAL_DAYS,
    val lastAutoBackupEpochMs: Long? = null,
    val lastAutoBackupLocation: String = ""
) {
    companion object {
        const val DEFAULT_TIME_ZONE_ID = "Asia/Jakarta"
        const val DEFAULT_AUTO_BACKUP_INTERVAL_DAYS = 7
        const val MIN_AUTO_BACKUP_INTERVAL_DAYS = 1
        const val MAX_AUTO_BACKUP_INTERVAL_DAYS = 365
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
