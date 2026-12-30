package id.handhygiene.monitor.data.repository

import id.handhygiene.monitor.data.local.dao.PersonnelDao
import id.handhygiene.monitor.data.local.entity.PersonnelIdentityEntity
import id.handhygiene.monitor.data.local.entity.PersonnelNameAliasEntity
import id.handhygiene.monitor.domain.identity.IdentityCandidateSource
import id.handhygiene.monitor.domain.identity.NameNormalizer
import id.handhygiene.monitor.domain.model.PersonnelIdentity
import id.handhygiene.monitor.domain.model.PersonnelNameAlias
import id.handhygiene.monitor.domain.model.PersonnelSummary
import id.handhygiene.monitor.domain.model.Profession
import id.handhygiene.monitor.domain.repository.PersonnelRepository
import id.handhygiene.monitor.domain.time.TimeProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class RoomPersonnelRepository(
    private val dao: PersonnelDao,
    private val normalizer: NameNormalizer,
    private val timeProvider: TimeProvider
) : PersonnelRepository {

    override fun observeSummaries(
        query: String,
        professionFilter: Profession?,
        includeInactive: Boolean
    ): Flow<List<PersonnelSummary>> =
        dao.observeSummaries(
            query = escapeLikeQuery(query.trim()),
            profession = professionFilter?.code,
            includeInactive = includeInactive
        ).map { rows -> rows.map { it.toDomain() } }

    private fun escapeLikeQuery(input: String): String =
        input
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")

    override suspend fun getById(id: UUID): PersonnelIdentity? =
        dao.getById(id.toString())?.toDomain()

    override suspend fun getAliasesFor(personnelId: UUID): List<PersonnelNameAlias> =
        dao.getAliasesFor(personnelId.toString()).map { it.toDomain() }

    override suspend fun getActiveWithAliasesByProfession(
        profession: Profession
    ): List<IdentityCandidateSource> {
        val people = dao.getActiveByProfession(profession.code).map { it.toDomain() }
        val aliasesByPerson = dao.getAliasesForActiveProfession(profession.code)
            .map { it.toDomain() }
            .groupBy { it.personnelId }
        return people.map { person ->
            IdentityCandidateSource(
                identity = person,
                aliases = aliasesByPerson[person.id].orEmpty()
            )
        }
    }

    override suspend fun addPersonnel(
        displayName: String,
        profession: Profession,
        professionDetail: String?
    ): PersonnelIdentity {
        val cleanName = displayName.trim()
        require(cleanName.isNotEmpty()) { "Nama tidak boleh kosong." }
        val now = timeProvider.now().toEpochMilli()
        val normalized = normalizer.normalize(cleanName, profession).normalizedKey
        val entity = PersonnelIdentityEntity(
            id = UUID.randomUUID().toString(),
            displayName = cleanName,
            normalizedName = normalized,
            profession = profession.code,
            professionDetail = if (profession == Profession.OTHER) {
                professionDetail?.trim()?.takeIf { it.isNotEmpty() }
            } else null,
            isActive = true,
            createdAtEpochMs = now,
            updatedAtEpochMs = now
        )
        dao.insert(entity)
        return entity.toDomain()
    }

    override suspend fun updatePersonnel(
        id: UUID,
        displayName: String,
        profession: Profession,
        professionDetail: String?
    ): PersonnelIdentity {
        val cleanName = displayName.trim()
        require(cleanName.isNotEmpty()) { "Nama tidak boleh kosong." }
        val existing = dao.getById(id.toString())
            ?: throw IllegalStateException("Tenaga kesehatan tidak ditemukan.")
        val now = timeProvider.now().toEpochMilli()
        val normalized = normalizer.normalize(cleanName, profession).normalizedKey
        val updated = existing.copy(
            displayName = cleanName,
            normalizedName = normalized,
            profession = profession.code,
            professionDetail = if (profession == Profession.OTHER) {
                professionDetail?.trim()?.takeIf { it.isNotEmpty() }
            } else null,
            updatedAtEpochMs = now
        )
        dao.update(updated)
        if (existing.profession != profession.code) {
            val existingAliases = dao.getAliasesFor(existing.id)
            if (existingAliases.isNotEmpty()) {
                dao.deleteAliasesFor(existing.id)
                val seenNormalized = mutableSetOf(normalized)
                existingAliases.forEach { alias ->
                    val renormalized = normalizer.normalize(alias.rawAlias, profession).normalizedKey
                    if (renormalized.isNotEmpty() && seenNormalized.add(renormalized)) {
                        dao.insertAliasIfAbsent(
                            alias.copy(normalizedAlias = renormalized)
                        )
                    }
                }
            }
        }
        return updated.toDomain()
    }

    override suspend fun setActive(id: UUID, isActive: Boolean) {
        val now = timeProvider.now().toEpochMilli()
        dao.setActive(id.toString(), isActive, now)
    }

    override suspend fun addAliasIfAbsent(
        personnelId: UUID,
        rawAlias: String,
        profession: Profession
    ) {
        val trimmed = rawAlias.trim()
        if (trimmed.isEmpty()) return
        val normalized = normalizer.normalize(trimmed, profession).normalizedKey
        if (normalized.isEmpty()) return
        val person = dao.getById(personnelId.toString()) ?: return
        // Do not duplicate the identity's own normalized display name as an alias.
        if (person.normalizedName == normalized) return
        val entity = PersonnelNameAliasEntity(
            id = UUID.randomUUID().toString(),
            personnelId = personnelId.toString(),
            rawAlias = trimmed,
            normalizedAlias = normalized,
            createdAtEpochMs = timeProvider.now().toEpochMilli()
        )
        dao.insertAliasIfAbsent(entity)
    }
}
