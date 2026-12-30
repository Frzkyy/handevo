package id.handhygiene.monitor.data

import id.handhygiene.monitor.data.backup.BackupCodec
import id.handhygiene.monitor.data.backup.BackupPayload
import id.handhygiene.monitor.data.backup.BackupSettingsSnapshot
import id.handhygiene.monitor.data.local.entity.DraftEvaluationEntity
import id.handhygiene.monitor.data.local.entity.ObservationEntity
import id.handhygiene.monitor.data.local.entity.PersonnelIdentityEntity
import id.handhygiene.monitor.data.local.entity.PersonnelNameAliasEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.UUID

class BackupCodecTest {

    @Test
    fun roundTripPreservesAllEntitiesSpecialCharsAndBatchId() {
        val pId = UUID.randomUUID().toString()
        val aId = UUID.randomUUID().toString()
        val oId = UUID.randomUUID().toString()
        val batchId = UUID.randomUUID().toString()

        val payload = BackupPayload(
            exportedAtEpochMs = 1797950000000L,
            personnel = listOf(
                PersonnelIdentityEntity(
                    id = pId,
                    displayName = "dr. Nurhadi, Sp.PD",
                    normalizedName = "nurhadi sp pd",
                    profession = "DOCTOR",
                    professionDetail = null,
                    isActive = true,
                    createdAtEpochMs = 1000L,
                    updatedAtEpochMs = 2000L
                )
            ),
            aliases = listOf(
                PersonnelNameAliasEntity(
                    id = aId,
                    personnelId = pId,
                    rawAlias = "Dokter Nurhadi",
                    normalizedAlias = "nurhadi",
                    createdAtEpochMs = 1500L
                )
            ),
            observations = listOf(
                ObservationEntity(
                    id = oId,
                    personnelId = pId,
                    profession = "DOCTOR",
                    professionDetail = null,
                    room = "IGD",
                    observedNameInput = "dr. Nurhadi",
                    observedAtEpochMs = 3000L,
                    moment = "BEFORE_PATIENT_CONTACT",
                    handHygienePerformed = true,
                    method = "ALCOHOL_BASED_HANDRUB",
                    glovesUsed = "NO",
                    notes = "Baris 1\n\"kutip\" & \\backslash\\ — ok",
                    createdAtEpochMs = 3000L,
                    updatedAtEpochMs = 3000L,
                    deletedAtEpochMs = null,
                    batchId = batchId
                )
            ),
            drafts = listOf(
                DraftEvaluationEntity(
                    id = UUID.randomUUID().toString(),
                    personnelId = pId,
                    profession = "DOCTOR",
                    professionDetail = null,
                    room = "ICU Lantai 2",
                    observedNameInput = "dr. Nurhadi",
                    observedAtEpochMs = 4000L,
                    m1Method = "SOAP_AND_WATER",
                    m2Method = null,
                    m3Method = null,
                    m3Gloves = "YES",
                    m4Method = null,
                    m5Method = null,
                    notes = "Belum selesai",
                    createdAtEpochMs = 4000L,
                    updatedAtEpochMs = 4500L
                )
            )
        )

        val encoded = BackupCodec.encode(payload)
        val decoded = BackupCodec.decode(encoded)

        assertEquals(1, decoded.personnel.size)
        assertEquals(pId, decoded.personnel.single().id)
        assertEquals("dr. Nurhadi, Sp.PD", decoded.personnel.single().displayName)
        assertEquals(1, decoded.aliases.size)
        assertEquals("Dokter Nurhadi", decoded.aliases.single().rawAlias)
        assertEquals(1, decoded.observations.size)
        val obs = decoded.observations.single()
        assertEquals(oId, obs.id)
        assertEquals(batchId, obs.batchId)
        assertEquals("IGD", obs.room)
        assertEquals("Baris 1\n\"kutip\" & \\backslash\\ — ok", obs.notes)
        assertNull(obs.deletedAtEpochMs)
        assertEquals(1, decoded.drafts.size)
        assertEquals("ICU Lantai 2", decoded.drafts.single().room)
        assertEquals("SOAP_AND_WATER", decoded.drafts.single().m1Method)
        assertNull(decoded.drafts.single().m2Method)
        assertEquals("YES", decoded.drafts.single().m3Gloves)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsTamperedBackupChecksum() {
        val payload = BackupPayload(
            exportedAtEpochMs = 1000L,
            personnel = emptyList(),
            aliases = emptyList(),
            observations = emptyList()
        )
        val encoded = BackupCodec.encode(payload)
        val tampered = encoded.replace("\"personnel\":[]", "\"personnel\":[ ]")
        BackupCodec.decode(tampered)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsBackupWithoutChecksum() {
        val raw = """{"app":"hand-hygiene-monitor-backup","formatVersion":3,"exportedAtEpochMs":1000,"data":{"personnel":[],"aliases":[],"observations":[],"drafts":[]}}"""
        BackupCodec.decode(raw)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsBackupWithInvalidEnumCode() {
        val payload = BackupPayload(
            exportedAtEpochMs = 1000L,
            personnel = listOf(
                PersonnelIdentityEntity(
                    id = UUID.randomUUID().toString(),
                    displayName = "Test",
                    normalizedName = "test",
                    profession = "INVALID_PROF",
                    professionDetail = null,
                    isActive = true,
                    createdAtEpochMs = 1000L,
                    updatedAtEpochMs = 1000L
                )
            ),
            aliases = emptyList(),
            observations = emptyList()
        )
        val encoded = BackupCodec.encode(payload)
        BackupCodec.decode(encoded)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsBackupWithInvalidUuid() {
        val payload = BackupPayload(
            exportedAtEpochMs = 1000L,
            personnel = listOf(
                PersonnelIdentityEntity(
                    id = "not-a-uuid",
                    displayName = "Test",
                    normalizedName = "test",
                    profession = "DOCTOR",
                    professionDetail = null,
                    isActive = true,
                    createdAtEpochMs = 1000L,
                    updatedAtEpochMs = 1000L
                )
            ),
            aliases = emptyList(),
            observations = emptyList()
        )
        val encoded = BackupCodec.encode(payload)
        BackupCodec.decode(encoded)
    }

    @Test
    fun decodesBackupWithUtf8BomAndPreservesSettingsSnapshot() {
        val payload = BackupPayload(
            exportedAtEpochMs = 2000L,
            personnel = emptyList(),
            aliases = emptyList(),
            observations = emptyList(),
            drafts = emptyList(),
            settings = BackupSettingsSnapshot(
                hospitalName = "RSUD Contoh",
                unitName = "IGD",
                timeZoneId = "Asia/Makassar"
            )
        )
        val encodedWithBom = "\uFEFF" + BackupCodec.encode(payload)
        val decoded = BackupCodec.decode(encodedWithBom)
        assertEquals("RSUD Contoh", decoded.settings?.hospitalName)
        assertEquals("IGD", decoded.settings?.unitName)
        assertEquals("Asia/Makassar", decoded.settings?.timeZoneId)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsBackupWithClinicallyInconsistentObservation() {
        val payload = BackupPayload(
            exportedAtEpochMs = 3000L,
            personnel = emptyList(),
            aliases = emptyList(),
            observations = listOf(
                ObservationEntity(
                    id = UUID.randomUUID().toString(),
                    personnelId = null,
                    profession = "DOCTOR",
                    professionDetail = null,
                    observedNameInput = null,
                    observedAtEpochMs = 3000L,
                    moment = "BEFORE_PATIENT_CONTACT",
                    handHygienePerformed = true,
                    method = "NOT_APPLICABLE",
                    glovesUsed = "NOT_APPLICABLE",
                    notes = null,
                    createdAtEpochMs = 3000L,
                    updatedAtEpochMs = 3000L,
                    deletedAtEpochMs = null,
                    batchId = null,
                    room = "IGD"
                )
            )
        )
        val encoded = BackupCodec.encode(payload)
        BackupCodec.decode(encoded)
    }
}
