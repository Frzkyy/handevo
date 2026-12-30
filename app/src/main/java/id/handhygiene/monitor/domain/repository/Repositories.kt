package id.handhygiene.monitor.domain.repository

import id.handhygiene.monitor.domain.identity.IdentityCandidateSource
import id.handhygiene.monitor.domain.model.AppSettings
import id.handhygiene.monitor.domain.model.DraftEvaluation
import id.handhygiene.monitor.domain.model.GloveUsage
import id.handhygiene.monitor.domain.model.HandHygieneMethod
import id.handhygiene.monitor.domain.model.Observation
import id.handhygiene.monitor.domain.model.ObservationWithPersonnel
import id.handhygiene.monitor.domain.model.PersonnelIdentity
import id.handhygiene.monitor.domain.model.PersonnelNameAlias
import id.handhygiene.monitor.domain.model.PersonnelSummary
import id.handhygiene.monitor.domain.model.Profession
import id.handhygiene.monitor.domain.model.TimeRange
import id.handhygiene.monitor.domain.model.WhoMoment
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.util.UUID

interface PersonnelRepository {
    fun observeSummaries(
        query: String,
        professionFilter: Profession?,
        includeInactive: Boolean
    ): Flow<List<PersonnelSummary>>

    suspend fun getById(id: UUID): PersonnelIdentity?
    suspend fun getAliasesFor(personnelId: UUID): List<PersonnelNameAlias>
    suspend fun getActiveWithAliasesByProfession(profession: Profession): List<IdentityCandidateSource>

    suspend fun addPersonnel(
        displayName: String,
        profession: Profession,
        professionDetail: String?
    ): PersonnelIdentity

    suspend fun updatePersonnel(
        id: UUID,
        displayName: String,
        profession: Profession,
        professionDetail: String?
    ): PersonnelIdentity

    suspend fun setActive(id: UUID, isActive: Boolean)

    suspend fun addAliasIfAbsent(
        personnelId: UUID,
        rawAlias: String,
        profession: Profession
    )
}

data class SaveObservationCommand(
    val existingId: UUID? = null,
    val personnelId: UUID? = null,
    val createNewPersonnelName: String? = null,
    val confirmAliasForExistingId: String? = null,
    val profession: Profession,
    val professionDetail: String? = null,
    val observedNameInput: String? = null,
    val observedAt: Instant,
    val moment: WhoMoment,
    val handHygienePerformed: Boolean,
    val method: HandHygieneMethod,
    val glovesUsed: GloveUsage,
    val room: String? = null,
    val notes: String? = null
)

data class SaveObservationBatchItem(
    val moment: WhoMoment,
    val handHygienePerformed: Boolean,
    val method: HandHygieneMethod,
    val glovesUsed: GloveUsage = GloveUsage.NOT_APPLICABLE
)

data class SaveObservationBatchCommand(
    val personnelId: UUID? = null,
    val createNewPersonnelName: String? = null,
    val confirmAliasForExistingId: String? = null,
    val profession: Profession,
    val professionDetail: String? = null,
    val observedNameInput: String? = null,
    val observedAt: Instant,
    val items: List<SaveObservationBatchItem>,
    val glovesUsed: GloveUsage = GloveUsage.NOT_APPLICABLE,
    val room: String? = null,
    val notes: String? = null
)

data class DatabaseHealth(
    val personnelCount: Int,
    val activeObservationCount: Int,
    val draftCount: Int = 0,
    val isWalActive: Boolean = true,
    val integrityOk: Boolean = true
)

data class SaveDraftCommand(
    val existingDraftId: UUID? = null,
    val personnelId: UUID? = null,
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
    val notes: String? = null
)

interface DraftRepository {
    fun observeInRange(timeRange: TimeRange): Flow<List<DraftEvaluation>>
    suspend fun getById(id: UUID): DraftEvaluation?
    suspend fun saveDraft(command: SaveDraftCommand): DraftEvaluation
    suspend fun commitDraft(draftId: UUID, batchCommand: SaveObservationBatchCommand): List<Observation>
    suspend fun deleteDraft(id: UUID)
}

interface ObservationRepository {
    fun observeInRange(timeRange: TimeRange): Flow<List<ObservationWithPersonnel>>
    suspend fun getInRangeSnapshot(timeRange: TimeRange): List<ObservationWithPersonnel>
    suspend fun getById(id: UUID): ObservationWithPersonnel?
    suspend fun countInRange(timeRange: TimeRange): Int
    fun observeDistinctRooms(): Flow<List<String>>
    fun observeDistinctProfessionDetails(): Flow<List<String>>
    suspend fun saveObservation(command: SaveObservationCommand): Observation
    suspend fun saveObservationsBatch(command: SaveObservationBatchCommand): List<Observation>
    suspend fun softDelete(id: UUID)
    suspend fun restore(id: UUID)
}

interface SettingsRepository {
    val settingsFlow: Flow<AppSettings>
    suspend fun updateSettings(settings: AppSettings)
    suspend fun recordAutoBackupResult(epochMs: Long, location: String)
}
