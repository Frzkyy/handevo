package id.handhygiene.monitor.data.backup

import id.handhygiene.monitor.data.local.entity.DraftEvaluationEntity
import id.handhygiene.monitor.data.local.entity.ObservationEntity
import id.handhygiene.monitor.data.local.entity.PersonnelIdentityEntity
import id.handhygiene.monitor.data.local.entity.PersonnelNameAliasEntity
import id.handhygiene.monitor.domain.model.GloveUsage
import id.handhygiene.monitor.domain.model.HandHygieneMethod
import id.handhygiene.monitor.domain.model.Profession
import id.handhygiene.monitor.domain.model.WhoMoment
import java.security.MessageDigest
import java.util.UUID

data class BackupSettingsSnapshot(
    val hospitalName: String = "",
    val unitName: String = "",
    val timeZoneId: String = "Asia/Jakarta"
)

data class BackupPayload(
    val formatVersion: Int = CURRENT_FORMAT_VERSION,
    val exportedAtEpochMs: Long,
    val personnel: List<PersonnelIdentityEntity>,
    val aliases: List<PersonnelNameAliasEntity>,
    val observations: List<ObservationEntity>,
    val drafts: List<DraftEvaluationEntity> = emptyList(),
    val settings: BackupSettingsSnapshot? = null
) {
    companion object {
        const val CURRENT_FORMAT_VERSION = 3
        const val APP_SIGNATURE = "hand-hygiene-monitor-backup"
    }
}

/**
 * Pure-Kotlin zero-dependency JSON codec with SHA-256 integrity verification
 * for offline backup & restore. Works identically on Android runtime and JVM tests.
 */
object BackupCodec {

    fun encode(payload: BackupPayload): String {
        val bodyJson = buildBodyJson(payload)
        val sha256 = sha256Hex(bodyJson)
        return buildString(bodyJson.length + 180) {
            append("{")
            append("\"app\":"); appendJsonString(BackupPayload.APP_SIGNATURE); append(",")
            append("\"formatVersion\":${payload.formatVersion},")
            append("\"exportedAtEpochMs\":${payload.exportedAtEpochMs},")
            append("\"sha256\":"); appendJsonString(sha256); append(",")
            append("\"data\":$bodyJson")
            append("}")
        }
    }

    fun decode(rawJson: String): BackupPayload {
        val cleanedJson = rawJson.removePrefix("\uFEFF")
        val rootObj = MiniJsonParser(cleanedJson).parseObject()
        val app = rootObj["app"] as? String
            ?: throw IllegalArgumentException("File backup tidak dikenali (field 'app' tidak ditemukan).")
        if (app != BackupPayload.APP_SIGNATURE) {
            throw IllegalArgumentException("File bukan backup resmi Monitor Kebersihan Tangan.")
        }

        val version = (rootObj["formatVersion"] as? Number)?.toInt()
            ?: throw IllegalArgumentException("Versi format backup tidak valid.")
        if (version < 1 || version > BackupPayload.CURRENT_FORMAT_VERSION) {
            throw IllegalArgumentException("Versi backup ($version) tidak didukung oleh versi aplikasi ini.")
        }

        val exportedAt = (rootObj["exportedAtEpochMs"] as? Number)?.toLong() ?: 0L
        val expectedHash = (rootObj["sha256"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
            ?: throw IllegalArgumentException("Checksum integritas (sha256) backup tidak ditemukan.")
        val dataObj = rootObj["data"] as? Map<*, *>
            ?: throw IllegalArgumentException("Isi data backup tidak ditemukan atau rusak.")

        // Verify SHA-256 checksum strictly against the exact "data" JSON slice.
        val marker = "\"data\":"
        val idx = cleanedJson.indexOf(marker)
        if (idx < 0) {
            throw IllegalArgumentException("Struktur blok 'data' backup tidak valid.")
        }
        val slice = cleanedJson.substring(idx + marker.length).trimEnd().removeSuffix("}").trim()
        val actualHash = sha256Hex(slice)
        if (!actualHash.equals(expectedHash, ignoreCase = true)) {
            throw IllegalArgumentException("Pemeriksaan integritas (checksum) backup gagal. File mungkin rusak atau terpotong.")
        }

        val personnel = parseList(dataObj["personnel"]).map { m ->
            val id = m.reqUuid("id")
            val prof = m.reqString("profession").also { Profession.fromCode(it) }
            PersonnelIdentityEntity(
                id = id,
                displayName = m.reqString("displayName"),
                normalizedName = m.reqString("normalizedName"),
                profession = prof,
                professionDetail = m.optString("professionDetail"),
                isActive = m.reqBool("isActive"),
                createdAtEpochMs = m.reqLong("createdAtEpochMs"),
                updatedAtEpochMs = m.reqLong("updatedAtEpochMs")
            )
        }

        val aliases = parseList(dataObj["aliases"]).map { m ->
            PersonnelNameAliasEntity(
                id = m.reqUuid("id"),
                personnelId = m.reqUuid("personnelId"),
                rawAlias = m.reqString("rawAlias"),
                normalizedAlias = m.reqString("normalizedAlias"),
                createdAtEpochMs = m.reqLong("createdAtEpochMs")
            )
        }

        val observations = parseList(dataObj["observations"]).map { m ->
            val performed = m.reqBool("handHygienePerformed")
            val methodCode = m.reqString("method")
            val parsedMethod = HandHygieneMethod.fromCode(methodCode)
            val isClinicallyValid = if (performed) {
                parsedMethod == HandHygieneMethod.ALCOHOL_BASED_HANDRUB ||
                    parsedMethod == HandHygieneMethod.SOAP_AND_WATER
            } else {
                parsedMethod == HandHygieneMethod.NOT_APPLICABLE
            }
            if (!isClinicallyValid) {
                throw IllegalArgumentException("Data observasi tidak konsisten (performed=$performed, method=$methodCode).")
            }
            ObservationEntity(
                id = m.reqUuid("id"),
                personnelId = m.optUuid("personnelId"),
                profession = m.reqString("profession").also { Profession.fromCode(it) },
                professionDetail = m.optString("professionDetail"),
                observedNameInput = m.optString("observedNameInput"),
                observedAtEpochMs = m.reqLong("observedAtEpochMs"),
                moment = m.reqString("moment").also { WhoMoment.fromCode(it) },
                handHygienePerformed = performed,
                method = methodCode,
                glovesUsed = m.reqString("glovesUsed").also { GloveUsage.fromCode(it) },
                notes = m.optString("notes"),
                createdAtEpochMs = m.reqLong("createdAtEpochMs"),
                updatedAtEpochMs = m.reqLong("updatedAtEpochMs"),
                deletedAtEpochMs = m.optLong("deletedAtEpochMs"),
                batchId = m.optUuid("batchId"),
                room = m.optString("room")
            )
        }

        val drafts = parseList(dataObj["drafts"]).map { m ->
            DraftEvaluationEntity(
                id = m.reqUuid("id"),
                personnelId = m.optUuid("personnelId"),
                profession = m.optString("profession")?.also { Profession.fromCode(it) },
                professionDetail = m.optString("professionDetail"),
                observedNameInput = m.optString("observedNameInput"),
                observedAtEpochMs = m.reqLong("observedAtEpochMs"),
                m1Method = m.optString("m1Method")?.also { HandHygieneMethod.fromCode(it) },
                m2Method = m.optString("m2Method")?.also { HandHygieneMethod.fromCode(it) },
                m3Method = m.optString("m3Method")?.also { HandHygieneMethod.fromCode(it) },
                m3Gloves = m.optString("m3Gloves")?.also { GloveUsage.fromCode(it) },
                m4Method = m.optString("m4Method")?.also { HandHygieneMethod.fromCode(it) },
                m5Method = m.optString("m5Method")?.also { HandHygieneMethod.fromCode(it) },
                room = m.optString("room"),
                notes = m.optString("notes"),
                createdAtEpochMs = m.reqLong("createdAtEpochMs"),
                updatedAtEpochMs = m.reqLong("updatedAtEpochMs")
            )
        }

        @Suppress("UNCHECKED_CAST")
        val settingsMap = dataObj["settings"] as? Map<String, Any?>
        val settingsSnapshot = settingsMap?.let { sm ->
            BackupSettingsSnapshot(
                hospitalName = sm.optString("hospitalName").orEmpty(),
                unitName = sm.optString("unitName").orEmpty(),
                timeZoneId = sm.optString("timeZoneId").orEmpty().ifBlank { "Asia/Jakarta" }
            )
        }

        return BackupPayload(
            formatVersion = version,
            exportedAtEpochMs = exportedAt,
            personnel = personnel,
            aliases = aliases,
            observations = observations,
            drafts = drafts,
            settings = settingsSnapshot
        )
    }

    private fun buildBodyJson(payload: BackupPayload): String = buildString {
        append("{\"personnel\":[")
        payload.personnel.forEachIndexed { idx, p ->
            if (idx > 0) append(",")
            append("{")
            appendField("id", p.id); append(",")
            appendField("displayName", p.displayName); append(",")
            appendField("normalizedName", p.normalizedName); append(",")
            appendField("profession", p.profession); append(",")
            appendNullableField("professionDetail", p.professionDetail); append(",")
            append("\"isActive\":${p.isActive},")
            append("\"createdAtEpochMs\":${p.createdAtEpochMs},")
            append("\"updatedAtEpochMs\":${p.updatedAtEpochMs}")
            append("}")
        }
        append("],\"aliases\":[")
        payload.aliases.forEachIndexed { idx, a ->
            if (idx > 0) append(",")
            append("{")
            appendField("id", a.id); append(",")
            appendField("personnelId", a.personnelId); append(",")
            appendField("rawAlias", a.rawAlias); append(",")
            appendField("normalizedAlias", a.normalizedAlias); append(",")
            append("\"createdAtEpochMs\":${a.createdAtEpochMs}")
            append("}")
        }
        append("],\"observations\":[")
        payload.observations.forEachIndexed { idx, o ->
            if (idx > 0) append(",")
            append("{")
            appendField("id", o.id); append(",")
            appendNullableField("personnelId", o.personnelId); append(",")
            appendField("profession", o.profession); append(",")
            appendNullableField("professionDetail", o.professionDetail); append(",")
            appendNullableField("observedNameInput", o.observedNameInput); append(",")
            append("\"observedAtEpochMs\":${o.observedAtEpochMs},")
            appendField("moment", o.moment); append(",")
            append("\"handHygienePerformed\":${o.handHygienePerformed},")
            appendField("method", o.method); append(",")
            appendField("glovesUsed", o.glovesUsed); append(",")
            appendNullableField("notes", o.notes); append(",")
            append("\"createdAtEpochMs\":${o.createdAtEpochMs},")
            append("\"updatedAtEpochMs\":${o.updatedAtEpochMs},")
            append("\"deletedAtEpochMs\":${o.deletedAtEpochMs ?: "null"},")
            appendNullableField("batchId", o.batchId); append(",")
            appendNullableField("room", o.room)
            append("}")
        }
        append("],\"drafts\":[")
        payload.drafts.forEachIndexed { idx, d ->
            if (idx > 0) append(",")
            append("{")
            appendField("id", d.id); append(",")
            appendNullableField("personnelId", d.personnelId); append(",")
            appendNullableField("profession", d.profession); append(",")
            appendNullableField("professionDetail", d.professionDetail); append(",")
            appendNullableField("observedNameInput", d.observedNameInput); append(",")
            append("\"observedAtEpochMs\":${d.observedAtEpochMs},")
            appendNullableField("m1Method", d.m1Method); append(",")
            appendNullableField("m2Method", d.m2Method); append(",")
            appendNullableField("m3Method", d.m3Method); append(",")
            appendNullableField("m3Gloves", d.m3Gloves); append(",")
            appendNullableField("m4Method", d.m4Method); append(",")
            appendNullableField("m5Method", d.m5Method); append(",")
            appendNullableField("room", d.room); append(",")
            appendNullableField("notes", d.notes); append(",")
            append("\"createdAtEpochMs\":${d.createdAtEpochMs},")
            append("\"updatedAtEpochMs\":${d.updatedAtEpochMs}")
            append("}")
        }
        append("]")
        payload.settings?.let { s ->
            append(",\"settings\":{")
            appendField("hospitalName", s.hospitalName); append(",")
            appendField("unitName", s.unitName); append(",")
            appendField("timeZoneId", s.timeZoneId)
            append("}")
        }
        append("}")
    }

    private fun StringBuilder.appendField(key: String, value: String) {
        appendJsonString(key); append(":"); appendJsonString(value)
    }

    private fun StringBuilder.appendNullableField(key: String, value: String?) {
        appendJsonString(key); append(":")
        if (value == null) append("null") else appendJsonString(value)
    }

    private fun StringBuilder.appendJsonString(value: String) {
        append('"')
        for (ch in value) {
            when (ch) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch.code < 0x20) {
                    append("\\u${ch.code.toString(16).padStart(4, '0')}")
                } else {
                    append(ch)
                }
            }
        }
        append('"')
    }

    private fun sha256Hex(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun parseList(value: Any?): List<Map<String, Any?>> {
        val list = value as? List<*> ?: return emptyList()
        return list.map { item ->
            @Suppress("UNCHECKED_CAST")
            (item as? Map<String, Any?>)
                ?: throw IllegalArgumentException("Struktur item backup tidak valid.")
        }
    }

    private fun Map<String, Any?>.reqString(key: String): String =
        this[key] as? String ?: throw IllegalArgumentException("Field '$key' hilang atau tidak valid.")

    private fun Map<String, Any?>.reqUuid(key: String): String {
        val raw = reqString(key)
        runCatching { UUID.fromString(raw) }
            .getOrElse { throw IllegalArgumentException("Field '$key' bukan UUID yang valid.") }
        return raw
    }

    private fun Map<String, Any?>.optString(key: String): String? =
        this[key] as? String

    private fun Map<String, Any?>.optUuid(key: String): String? {
        val raw = optString(key) ?: return null
        runCatching { UUID.fromString(raw) }
            .getOrElse { throw IllegalArgumentException("Field '$key' bukan UUID yang valid.") }
        return raw
    }

    private fun Map<String, Any?>.reqBool(key: String): Boolean =
        this[key] as? Boolean ?: throw IllegalArgumentException("Field '$key' hilang atau tidak valid.")

    private fun Map<String, Any?>.reqLong(key: String): Long =
        (this[key] as? Number)?.toLong() ?: throw IllegalArgumentException("Field '$key' hilang atau tidak valid.")

    private fun Map<String, Any?>.optLong(key: String): Long? =
        (this[key] as? Number)?.toLong()

    private class MiniJsonParser(private val src: String) {
        private var pos = 0

        fun parseObject(): Map<String, Any?> {
            skipWs()
            val v = readValue()
            skipWs()
            if (pos != src.length) throw IllegalArgumentException("Karakter tak terduga di akhir JSON.")
            @Suppress("UNCHECKED_CAST")
            return v as? Map<String, Any?> ?: throw IllegalArgumentException("Akar JSON harus berupa objek.")
        }

        private fun readValue(): Any? {
            skipWs()
            if (pos >= src.length) throw IllegalArgumentException("JSON terpotong.")
            return when (src[pos]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't' -> { expectLiteral("true"); true }
                'f' -> { expectLiteral("false"); false }
                'n' -> { expectLiteral("null"); null }
                '-', in '0'..'9' -> readNumber()
                else -> throw IllegalArgumentException("Token JSON tidak valid pada posisi $pos.")
            }
        }

        private fun readObject(): Map<String, Any?> {
            expect('{')
            val map = LinkedHashMap<String, Any?>()
            skipWs()
            if (peek() == '}') {
                pos++; return map
            }
            while (true) {
                skipWs()
                val key = readString()
                skipWs()
                expect(':')
                val value = readValue()
                map[key] = value
                skipWs()
                when (peek()) {
                    ',' -> pos++
                    '}' -> { pos++; return map }
                    else -> throw IllegalArgumentException("Diharapkan ',' atau '}' pada posisi $pos.")
                }
            }
        }

        private fun readArray(): List<Any?> {
            expect('[')
            val list = ArrayList<Any?>()
            skipWs()
            if (peek() == ']') {
                pos++; return list
            }
            while (true) {
                list.add(readValue())
                skipWs()
                when (peek()) {
                    ',' -> pos++
                    ']' -> { pos++; return list }
                    else -> throw IllegalArgumentException("Diharapkan ',' atau ']' pada posisi $pos.")
                }
            }
        }

        private fun readString(): String {
            expect('"')
            val sb = StringBuilder()
            while (pos < src.length) {
                val ch = src[pos++]
                if (ch == '"') return sb.toString()
                if (ch == '\\') {
                    if (pos >= src.length) throw IllegalArgumentException("Escape sequence tidak lengkap.")
                    when (val esc = src[pos++]) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (pos + 4 > src.length) throw IllegalArgumentException("Unicode escape tidak lengkap.")
                            val hex = src.substring(pos, pos + 4)
                            sb.append(hex.toInt(16).toChar())
                            pos += 4
                        }
                        else -> throw IllegalArgumentException("Escape character tidak dikenal: \\$esc")
                    }
                } else {
                    sb.append(ch)
                }
            }
            throw IllegalArgumentException("String JSON tidak ditutup.")
        }

        private fun readNumber(): Number {
            val start = pos
            if (peek() == '-') pos++
            while (pos < src.length && src[pos].isDigit()) pos++
            var isFloat = false
            if (peek() == '.') {
                isFloat = true
                pos++
                while (pos < src.length && src[pos].isDigit()) pos++
            }
            if (peek() == 'e' || peek() == 'E') {
                isFloat = true
                pos++
                if (peek() == '+' || peek() == '-') pos++
                while (pos < src.length && src[pos].isDigit()) pos++
            }
            val token = src.substring(start, pos)
            return if (isFloat) token.toDouble() else token.toLong()
        }

        private fun expectLiteral(literal: String) {
            if (!src.startsWith(literal, pos)) {
                throw IllegalArgumentException("Diharapkan '$literal' pada posisi $pos.")
            }
            pos += literal.length
        }

        private fun expect(expected: Char) {
            if (pos >= src.length || src[pos] != expected) {
                throw IllegalArgumentException("Diharapkan '$expected' pada posisi $pos.")
            }
            pos++
        }

        private fun peek(): Char? = if (pos < src.length) src[pos] else null

        private fun skipWs() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }
    }
}
