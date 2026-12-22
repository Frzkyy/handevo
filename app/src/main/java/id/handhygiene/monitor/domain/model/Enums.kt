package id.handhygiene.monitor.domain.model

/**
 * Stable string codes are persisted in Room rather than enum ordinals so schema
 * evolution and reordering cannot corrupt historical records.
 */
enum class Profession(val code: String, val labelId: String) {
    DOCTOR("DOCTOR", "Dokter"),
    NURSE("NURSE", "Perawat"),
    STUDENT("STUDENT", "Mahasiswa"),
    OTHER("OTHER", "Profesi Lainnya");

    companion object {
        fun fromCode(code: String): Profession =
            entries.firstOrNull { it.code == code }
                ?: throw IllegalArgumentException("Unknown Profession code: $code")
    }
}

enum class WhoMoment(val code: String, val number: Int, val labelId: String) {
    BEFORE_PATIENT_CONTACT("BEFORE_PATIENT_CONTACT", 1, "Sebelum kontak pasien"),
    BEFORE_CLEAN_ASEPTIC_PROCEDURE("BEFORE_CLEAN_ASEPTIC_PROCEDURE", 2, "Sebelum tindakan aseptik"),
    AFTER_BODY_FLUID_EXPOSURE_RISK("AFTER_BODY_FLUID_EXPOSURE_RISK", 3, "Setelah risiko cairan tubuh"),
    AFTER_PATIENT_CONTACT("AFTER_PATIENT_CONTACT", 4, "Setelah kontak pasien"),
    AFTER_PATIENT_SURROUNDINGS("AFTER_PATIENT_SURROUNDINGS", 5, "Setelah kontak lingkungan pasien");

    companion object {
        fun fromCode(code: String): WhoMoment =
            entries.firstOrNull { it.code == code }
                ?: throw IllegalArgumentException("Unknown WhoMoment code: $code")
    }
}

enum class HandHygieneMethod(val code: String, val labelId: String) {
    ALCOHOL_BASED_HANDRUB("ALCOHOL_BASED_HANDRUB", "Handrub (alkohol)"),
    SOAP_AND_WATER("SOAP_AND_WATER", "Sabun dan air"),
    NOT_APPLICABLE("NOT_APPLICABLE", "Tidak ada");

    companion object {
        fun fromCode(code: String): HandHygieneMethod =
            entries.firstOrNull { it.code == code }
                ?: throw IllegalArgumentException("Unknown HandHygieneMethod code: $code")
    }
}

enum class GloveUsage(val code: String, val labelId: String) {
    YES("YES", "Ya"),
    NO("NO", "Tidak"),
    NOT_APPLICABLE("NOT_APPLICABLE", "Tidak Berlaku");

    companion object {
        fun fromCode(code: String): GloveUsage =
            entries.firstOrNull { it.code == code }
                ?: throw IllegalArgumentException("Unknown GloveUsage code: $code")
    }
}
