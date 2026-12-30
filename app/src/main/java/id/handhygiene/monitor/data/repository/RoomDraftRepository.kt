package id.handhygiene.monitor.data.repository

import androidx.room.withTransaction
import id.handhygiene.monitor.data.local.dao.DraftDao
import id.handhygiene.monitor.data.local.dao.ObservationDao
import id.handhygiene.monitor.data.local.dao.PersonnelDao
import id.handhygiene.monitor.data.local.database.AppDatabase
import id.handhygiene.monitor.data.local.entity.DraftEvaluationEntity
import id.handhygiene.monitor.data.local.entity.ObservationEntity
import id.handhygiene.monitor.data.local.entity.PersonnelIdentityEntity
import id.handhygiene.monitor.data.local.entity.PersonnelNameAliasEntity
import id.handhygiene.monitor.domain.identity.NameNormalizer
import id.handhygiene.monitor.domain.model.DraftEvaluation
import id.handhygiene.monitor.domain.model.HandHygieneMethod
import id.handhygiene.monitor.domain.model.Observation
import id.handhygiene.monitor.domain.model.TimeRange
import id.handhygiene.monitor.domain.repository.DraftRepository
import id.handhygiene.monitor.domain.repository.SaveDraftCommand
import id.handhygiene.monitor.domain.repository.SaveObservationBatchCommand
import id.handhygiene.monitor.domain.time.TimeProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class RoomDraftRepository(
    private val database: AppDatabase,
    private val draftDao: DraftDao,
    private val observationDao: ObservationDao,
    private val personnelDao: PersonnelDao,
    private val normalizer: NameNormalizer,
    private val timeProvider: TimeProvider
) : DraftRepository {

    override fun observeInRange(timeRange: TimeRange): Flow<List<DraftEvaluation>> =
        draftDao.observeInRange(
            startInclusive = timeRange.startInclusive?.toEpochMilli(),
            endExclusive = timeRange.endExclusive?.toEpochMilli()
        ).map { list -> list.map { it.toDomain() } }

    override suspend fun getById(id: UUID): DraftEvaluation? =
        draftDao.getById(id.toString())?.toDomain()

    override suspend fun saveDraft(command: SaveDraftCommand): DraftEvaluation {
        val nowMs = timeProvider.now().toEpochMilli()
        val existing = command.existingDraftId?.let { draftDao.getById(it.toString()) }
        val id = existing?.id ?: UUID.randomUUID().toString()
        val createdMs = existing?.createdAtEpochMs ?: nowMs
        val observedMs = existing?.observedAtEpochMs ?: command.observedAt.toEpochMilli()

        val entity = DraftEvaluationEntity(
            id = id,
            personnelId = command.personnelId?.toString(),
            profession = command.profession?.code,
            professionDetail = command.professionDetail?.trim()?.takeIf { it.isNotEmpty() },
            observedNameInput = command.observedNameInput?.trim()?.takeIf { it.isNotEmpty() },
            observedAtEpochMs = observedMs,
            m1Method = command.m1Method?.code,
            m2Method = command.m2Method?.code,
            m3Method = command.m3Method?.code,
            m3Gloves = command.m3Gloves?.code,
            m4Method = command.m4Method?.code,
            m5Method = command.m5Method?.code,
            room = command.room?.trim()?.takeIf { it.isNotEmpty() },
            notes = command.notes?.trim()?.takeIf { it.isNotEmpty() },
            createdAtEpochMs = createdMs,
            updatedAtEpochMs = nowMs
        )
        draftDao.upsert(entity)
        return entity.toDomain()
    }

    /**
     * Atomically promotes a draft to finalized immutable observations and removes the draft.
     */
    override suspend fun commitDraft(
        draftId: UUID,
        batchCommand: SaveObservationBatchCommand
    ): List<Observation> {
        require(batchCommand.items.isNotEmpty()) { "Minimal satu momen observasi harus tercatat." }
        require(batchCommand.items.map { it.moment }.toSet().size == batchCommand.items.size) {
            "Terdapat momen duplikat dalam satu sesi observasi."
        }
        batchCommand.items.forEach { item ->
            if (item.handHygienePerformed) {
                require(
                    item.method == HandHygieneMethod.ALCOHOL_BASED_HANDRUB ||
                        item.method == HandHygieneMethod.SOAP_AND_WATER
                ) { "Metode kebersihan tangan wajib dipilih jika dilakukan." }
            } else {
                require(item.method == HandHygieneMethod.NOT_APPLICABLE) {
                    "Metode harus 'Tidak' jika tidak dilakukan."
                }
            }
        }

        val nowMs = timeProvider.now().toEpochMilli()
        val batchId = UUID.randomUUID().toString()

        return database.withTransaction {
            val existingDraft = draftDao.getById(draftId.toString())
                ?: throw IllegalStateException("Draft tidak ditemukan atau sudah difinalisasi.")
            val profDetail = if (batchCommand.profession == id.handhygiene.monitor.domain.model.Profession.OTHER) {
                batchCommand.professionDetail?.trim()?.takeIf { it.isNotEmpty() }
            } else null
            val resolvedPersonnelId: String? = when {
                batchCommand.createNewPersonnelName != null -> {
                    val cleanName = batchCommand.createNewPersonnelName.trim()
                    require(cleanName.isNotEmpty()) { "Nama tidak boleh kosong." }
                    val newId = UUID.randomUUID().toString()
                    val normalized = normalizer.normalize(cleanName, batchCommand.profession).normalizedKey
                    personnelDao.insert(
                        PersonnelIdentityEntity(
                            id = newId,
                            displayName = cleanName,
                            normalizedName = normalized,
                            profession = batchCommand.profession.code,
                            professionDetail = profDetail,
                            isActive = true,
                            createdAtEpochMs = nowMs,
                            updatedAtEpochMs = nowMs
                        )
                    )
                    newId
                }
                batchCommand.personnelId != null -> {
                    val person = personnelDao.getById(batchCommand.personnelId.toString())
                        ?: throw IllegalStateException("Identitas tenaga kesehatan tidak ditemukan.")
                    val aliasRaw = batchCommand.confirmAliasForExistingId?.trim()
                    if (!aliasRaw.isNullOrEmpty()) {
                        val normalizedAlias = normalizer.normalize(aliasRaw, batchCommand.profession).normalizedKey
                        if (normalizedAlias.isNotEmpty() && normalizedAlias != person.normalizedName) {
                            personnelDao.insertAliasIfAbsent(
                                PersonnelNameAliasEntity(
                                    id = UUID.randomUUID().toString(),
                                    personnelId = person.id,
                                    rawAlias = aliasRaw,
                                    normalizedAlias = normalizedAlias,
                                    createdAtEpochMs = nowMs
                                )
                            )
                        }
                    }
                    person.id
                }
                else -> null
            }

            val notes = batchCommand.notes?.trim()?.takeIf { it.isNotEmpty() }
            val rawName = batchCommand.observedNameInput?.trim()?.takeIf { it.isNotEmpty() }
            val room = batchCommand.room?.trim()?.takeIf { it.isNotEmpty() }
            val observedAtMs = existingDraft.observedAtEpochMs

            val entities = batchCommand.items.map { item ->
                ObservationEntity(
                    id = UUID.randomUUID().toString(),
                    personnelId = resolvedPersonnelId,
                    profession = batchCommand.profession.code,
                    professionDetail = profDetail,
                    observedNameInput = rawName,
                    observedAtEpochMs = observedAtMs,
                    moment = item.moment.code,
                    handHygienePerformed = item.handHygienePerformed,
                    method = item.method.code,
                    glovesUsed = item.glovesUsed.code,
                    notes = notes,
                    createdAtEpochMs = nowMs,
                    updatedAtEpochMs = nowMs,
                    deletedAtEpochMs = null,
                    batchId = batchId,
                    room = room
                )
            }

            observationDao.insertAll(entities)
            draftDao.deleteById(draftId.toString())
            entities.map { it.toDomain() }
        }
    }

    override suspend fun deleteDraft(id: UUID) {
        draftDao.deleteById(id.toString())
    }
}
