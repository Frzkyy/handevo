package id.handhygiene.monitor.domain.model

/**
 * Stable string codes are persisted in Room rather than enum ordinals so schema
 * evolution and reordering cannot corrupt historical records.
 */
enum class Profession(val code: String, val labelId: String) {
    DOCTOR("DOCTOR", "Dokter"),
    NURSE("NURSE", "Perawat"),
    /** Retained strictly for safe decoding of legacy database rows; hidden from active UI. */
    STUDENT("STUDENT", "Mahasiswa (lama)"),
    OTHER("OTHER", "Profesi Lainnya");

    /** Label tampilan: nama profesi lainnya (mis. "CS") menggantikan "Profesi Lainnya". */
    fun displayLabel(detail: String?): String =
        if (this == OTHER) detail?.trim()?.takeIf { it.isNotEmpty() } ?: labelId else labelId

    companion object {
        /** Active selectable professions (Mahasiswa removed per business rule update). */
        val activeEntries: List<Profession> = listOf(DOCTOR, NURSE, OTHER)

        fun fromCode(code: String): Profession =
            entries.firstOrNull { it.code == code }
                ?: throw IllegalArgumentException("Unknown Profession code: $code")
    }
}

enum class WhoMoment(val code: String, val number: Int, val labelId: String, val shortLabel: String) {
    BEFORE_PATIENT_CONTACT("BEFORE_PATIENT_CONTACT", 1, "Sebelum kontak dengan pasien", "M1"),
    BEFORE_CLEAN_ASEPTIC_PROCEDURE("BEFORE_CLEAN_ASEPTIC_PROCEDURE", 2, "Sebelum melakukan tindakan aseptik", "M2"),
    AFTER_BODY_FLUID_EXPOSURE_RISK("AFTER_BODY_FLUID_EXPOSURE_RISK", 3, "Setelah kontak dengan cairan tubuh pasien", "M3"),
    AFTER_PATIENT_CONTACT("AFTER_PATIENT_CONTACT", 4, "Setelah kontak dengan pasien", "M4"),
    AFTER_PATIENT_SURROUNDINGS("AFTER_PATIENT_SURROUNDINGS", 5, "Setelah kontak dengan lingkungan pasien", "M5");

    val requiresGloves: Boolean
        get() = this == AFTER_BODY_FLUID_EXPOSURE_RISK

    companion object {
        fun fromCode(code: String): WhoMoment =
            entries.firstOrNull { it.code == code }
                ?: throw IllegalArgumentException("Unknown WhoMoment code: $code")
    }
}

enum class HandHygieneMethod(val code: String, val labelId: String) {
    SOAP_AND_WATER("SOAP_AND_WATER", "Handwash"),
    ALCOHOL_BASED_HANDRUB("ALCOHOL_BASED_HANDRUB", "Handrub"),
    NOT_APPLICABLE("NOT_APPLICABLE", "Tidak");

    companion object {
        fun fromCode(code: String): HandHygieneMethod =
            entries.firstOrNull { it.code == code }
                ?: throw IllegalArgumentException("Unknown HandHygieneMethod code: $code")
    }
}

enum class GloveUsage(val code: String, val labelId: String) {
    YES("YES", "Sarung tangan"),
    NO("NO", "Tidak"),
    NOT_APPLICABLE("NOT_APPLICABLE", "Tidak Berlaku");

    companion object {
        fun fromCode(code: String): GloveUsage =
            entries.firstOrNull { it.code == code }
                ?: throw IllegalArgumentException("Unknown GloveUsage code: $code")
    }
}
