package id.handhygiene.monitor.data.repository

import androidx.room.withTransaction
import id.handhygiene.monitor.data.local.dao.ObservationDao
import id.handhygiene.monitor.data.local.dao.PersonnelDao
import id.handhygiene.monitor.data.local.database.AppDatabase
import id.handhygiene.monitor.data.local.entity.ObservationEntity
import id.handhygiene.monitor.data.local.entity.PersonnelIdentityEntity
import id.handhygiene.monitor.data.local.entity.PersonnelNameAliasEntity
import id.handhygiene.monitor.domain.identity.NameNormalizer
import id.handhygiene.monitor.domain.model.HandHygieneMethod
import id.handhygiene.monitor.domain.model.Observation
import id.handhygiene.monitor.domain.model.ObservationWithPersonnel
import id.handhygiene.monitor.domain.model.TimeRange
import id.handhygiene.monitor.domain.repository.ObservationRepository
import id.handhygiene.monitor.domain.repository.SaveObservationBatchCommand
import id.handhygiene.monitor.domain.repository.SaveObservationCommand
import id.handhygiene.monitor.domain.time.TimeProvider
import id.handhygiene.monitor.domain.model.Profession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class RoomObservationRepository(
    private val database: AppDatabase,
    private val observationDao: ObservationDao,
    private val personnelDao: PersonnelDao,
    private val normalizer: NameNormalizer,
    private val timeProvider: TimeProvider
) : ObservationRepository {

    override fun observeInRange(timeRange: TimeRange): Flow<List<ObservationWithPersonnel>> =
        observationDao.observeInRange(
            startInclusive = timeRange.startInclusive?.toEpochMilli(),
            endExclusive = timeRange.endExclusive?.toEpochMilli()
        ).map { rows -> rows.map { it.toDomain() } }

    override suspend fun getInRangeSnapshot(timeRange: TimeRange): List<ObservationWithPersonnel> =
        observationDao.getInRangeSnapshot(
            startInclusive = timeRange.startInclusive?.toEpochMilli(),
            endExclusive = timeRange.endExclusive?.toEpochMilli()
        ).map { it.toDomain() }

    override suspend fun getById(id: UUID): ObservationWithPersonnel? =
        observationDao.getById(id.toString())?.toDomain()

    override suspend fun countInRange(timeRange: TimeRange): Int =
        observationDao.countInRange(
            startInclusive = timeRange.startInclusive?.toEpochMilli(),
            endExclusive = timeRange.endExclusive?.toEpochMilli()
        )

    override fun observeDistinctRooms(): Flow<List<String>> =
        observationDao.observeDistinctRooms()

    override fun observeDistinctProfessionDetails(): Flow<List<String>> =
        observationDao.observeDistinctProfessionDetails(Profession.OTHER.code)

    override suspend fun saveObservation(command: SaveObservationCommand): Observation {
        // Enforce core clinical integrity rules before entering the transaction.
        validatePerformedAndMethod(command.handHygienePerformed, command.method)

        val nowMs = timeProvider.now().toEpochMilli()

        return database.withTransaction {
            val resolvedPersonnelId = resolvePersonnelInTransaction(
                personnelId = command.personnelId,
                createNewPersonnelName = command.createNewPersonnelName,
                confirmAliasForExistingId = command.confirmAliasForExistingId,
                profession = command.profession,
                professionDetail = command.professionDetail,
                nowMs = nowMs
            )

            val notes = command.notes?.trim()?.takeIf { it.isNotEmpty() }
            val rawName = command.observedNameInput?.trim()?.takeIf { it.isNotEmpty() }
            val profDetail = if (command.profession == Profession.OTHER) {
                command.professionDetail?.trim()?.takeIf { it.isNotEmpty() }
            } else null
            val room = command.room?.trim()?.takeIf { it.isNotEmpty() }

            if (command.existingId != null) {
                val existingRow = observationDao.getById(command.existingId.toString())
                    ?: throw IllegalStateException("Observasi yang akan diubah tidak ditemukan.")
                val existing = existingRow.observation
                val updated = existing.copy(
                    personnelId = resolvedPersonnelId,
                    profession = command.profession.code,
                    professionDetail = profDetail,
                    observedNameInput = rawName,
                    // Preserve original observation timestamp on edit.
                    observedAtEpochMs = existing.observedAtEpochMs,
                    moment = command.moment.code,
                    handHygienePerformed = command.handHygienePerformed,
                    method = command.method.code,
                    glovesUsed = command.glovesUsed.code,
                    notes = notes,
                    updatedAtEpochMs = nowMs,
                    room = room
                )
                observationDao.update(updated)
                updated.toDomain()
            } else {
                val entity = ObservationEntity(
                    id = UUID.randomUUID().toString(),
                    personnelId = resolvedPersonnelId,
                    profession = command.profession.code,
                    professionDetail = profDetail,
                    observedNameInput = rawName,
                    observedAtEpochMs = command.observedAt.toEpochMilli(),
                    moment = command.moment.code,
                    handHygienePerformed = command.handHygienePerformed,
                    method = command.method.code,
                    glovesUsed = command.glovesUsed.code,
                    notes = notes,
                    createdAtEpochMs = nowMs,
                    updatedAtEpochMs = nowMs,
                    deletedAtEpochMs = null,
                    batchId = null,
                    room = room
                )
                observationDao.insert(entity)
                entity.toDomain()
            }
        }
    }

    override suspend fun saveObservationsBatch(command: SaveObservationBatchCommand): List<Observation> {
        require(command.items.isNotEmpty()) { "Minimal satu momen observasi harus tercatat." }
        require(command.items.map { it.moment }.toSet().size == command.items.size) {
            "Terdapat momen duplikat dalam satu sesi observasi."
        }
        command.items.forEach { item ->
            validatePerformedAndMethod(item.handHygienePerformed, item.method)
        }

        val nowMs = timeProvider.now().toEpochMilli()
        val batchId = UUID.randomUUID().toString()

        return database.withTransaction {
            val resolvedPersonnelId = resolvePersonnelInTransaction(
                personnelId = command.personnelId,
                createNewPersonnelName = command.createNewPersonnelName,
                confirmAliasForExistingId = command.confirmAliasForExistingId,
                profession = command.profession,
                professionDetail = command.professionDetail,
                nowMs = nowMs
            )

            val notes = command.notes?.trim()?.takeIf { it.isNotEmpty() }
            val rawName = command.observedNameInput?.trim()?.takeIf { it.isNotEmpty() }
            val profDetail = if (command.profession == Profession.OTHER) {
                command.professionDetail?.trim()?.takeIf { it.isNotEmpty() }
            } else null
            val room = command.room?.trim()?.takeIf { it.isNotEmpty() }
            val observedAtMs = command.observedAt.toEpochMilli()

            val entities = command.items.map { item ->
                ObservationEntity(
                    id = UUID.randomUUID().toString(),
                    personnelId = resolvedPersonnelId,
                    profession = command.profession.code,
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
            entities.map { it.toDomain() }
        }
    }

    private fun validatePerformedAndMethod(performed: Boolean, method: HandHygieneMethod) {
        if (performed) {
            require(
                method == HandHygieneMethod.ALCOHOL_BASED_HANDRUB ||
                    method == HandHygieneMethod.SOAP_AND_WATER
            ) { "Metode kebersihan tangan wajib dipilih jika dilakukan." }
        } else {
            require(method == HandHygieneMethod.NOT_APPLICABLE) {
                "Metode harus 'Tidak ada' jika kebersihan tangan tidak dilakukan."
            }
        }
    }

    private suspend fun resolvePersonnelInTransaction(
        personnelId: UUID?,
        createNewPersonnelName: String?,
        confirmAliasForExistingId: String?,
        profession: id.handhygiene.monitor.domain.model.Profession,
        professionDetail: String?,
        nowMs: Long
    ): String? = when {
        createNewPersonnelName != null -> {
            val cleanName = createNewPersonnelName.trim()
            require(cleanName.isNotEmpty()) { "Nama tidak boleh kosong." }
            val newId = UUID.randomUUID().toString()
            val normalized = normalizer.normalize(cleanName, profession).normalizedKey
            personnelDao.insert(
                PersonnelIdentityEntity(
                    id = newId,
                    displayName = cleanName,
                    normalizedName = normalized,
                    profession = profession.code,
                    professionDetail = if (profession == Profession.OTHER) {
                        professionDetail?.trim()?.takeIf { it.isNotEmpty() }
                    } else null,
                    isActive = true,
                    createdAtEpochMs = nowMs,
                    updatedAtEpochMs = nowMs
                )
            )
            newId
        }
        personnelId != null -> {
            val person = personnelDao.getById(personnelId.toString())
                ?: throw IllegalStateException("Identitas tenaga kesehatan tidak ditemukan.")
            // Save confirmed variant spelling as an alias for future matching.
            val aliasRaw = confirmAliasForExistingId?.trim()
            if (!aliasRaw.isNullOrEmpty()) {
                val normalizedAlias = normalizer.normalize(aliasRaw, profession).normalizedKey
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

    override suspend fun softDelete(id: UUID) {
        val nowMs = timeProvider.now().toEpochMilli()
        observationDao.softDelete(id.toString(), nowMs, nowMs)
    }

    override suspend fun restore(id: UUID) {
        val nowMs = timeProvider.now().toEpochMilli()
        observationDao.restore(id.toString(), nowMs)
    }
}
