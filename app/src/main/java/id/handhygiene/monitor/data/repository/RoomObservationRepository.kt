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
import id.handhygiene.monitor.domain.repository.SaveObservationCommand
import id.handhygiene.monitor.domain.time.TimeProvider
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

    override suspend fun saveObservation(command: SaveObservationCommand): Observation {
        // Enforce core clinical integrity rules before entering the transaction.
        if (command.handHygienePerformed) {
            require(
                command.method == HandHygieneMethod.ALCOHOL_BASED_HANDRUB ||
                    command.method == HandHygieneMethod.SOAP_AND_WATER
            ) { "Metode kebersihan tangan wajib dipilih jika dilakukan." }
        } else {
            require(command.method == HandHygieneMethod.NOT_APPLICABLE) {
                "Metode harus 'Tidak berlaku' jika kebersihan tangan tidak dilakukan."
            }
        }

        val nowMs = timeProvider.now().toEpochMilli()

        return database.withTransaction {
            val resolvedPersonnelId: String? = when {
                command.createNewPersonnelName != null -> {
                    val cleanName = command.createNewPersonnelName.trim()
                    require(cleanName.isNotEmpty()) { "Nama tidak boleh kosong." }
                    val newId = UUID.randomUUID().toString()
                    val normalized = normalizer.normalize(cleanName, command.profession).normalizedKey
                    personnelDao.insert(
                        PersonnelIdentityEntity(
                            id = newId,
                            displayName = cleanName,
                            normalizedName = normalized,
                            profession = command.profession.code,
                            professionDetail = command.professionDetail?.trim()?.takeIf { it.isNotEmpty() },
                            isActive = true,
                            createdAtEpochMs = nowMs,
                            updatedAtEpochMs = nowMs
                        )
                    )
                    newId
                }
                command.personnelId != null -> {
                    val person = personnelDao.getById(command.personnelId.toString())
                        ?: throw IllegalStateException("Identitas tenaga kesehatan tidak ditemukan.")
                    // Save confirmed variant spelling as an alias for future matching.
                    val aliasRaw = command.confirmAliasForExistingId?.trim()
                    if (!aliasRaw.isNullOrEmpty()) {
                        val normalizedAlias = normalizer.normalize(aliasRaw, command.profession).normalizedKey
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

            val notes = command.notes?.trim()?.takeIf { it.isNotEmpty() }
            val rawName = command.observedNameInput?.trim()?.takeIf { it.isNotEmpty() }
            val profDetail = command.professionDetail?.trim()?.takeIf { it.isNotEmpty() }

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
                    updatedAtEpochMs = nowMs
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
                    deletedAtEpochMs = null
                )
                observationDao.insert(entity)
                entity.toDomain()
            }
        }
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
