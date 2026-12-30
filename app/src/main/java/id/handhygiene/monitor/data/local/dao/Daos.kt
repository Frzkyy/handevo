package id.handhygiene.monitor.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import id.handhygiene.monitor.data.local.entity.DraftEvaluationEntity
import id.handhygiene.monitor.data.local.entity.ObservationEntity
import id.handhygiene.monitor.data.local.entity.ObservationWithPersonnelRow
import id.handhygiene.monitor.data.local.entity.PersonnelIdentityEntity
import id.handhygiene.monitor.data.local.entity.PersonnelNameAliasEntity
import id.handhygiene.monitor.data.local.entity.PersonnelSummaryRow
import kotlinx.coroutines.flow.Flow

@Dao
interface PersonnelDao {

    @Query(
        """
        SELECT p.*,
            (SELECT COUNT(DISTINCT COALESCE(o.batch_id, o.id)) FROM observations o WHERE o.personnel_id = p.id AND o.deleted_at_epoch_ms IS NULL) AS observation_count,
            (SELECT COUNT(*) FROM personnel_name_aliases a WHERE a.personnel_id = p.id) AS alias_count
        FROM personnel_identities p
        WHERE (:includeInactive = 1 OR p.is_active = 1)
          AND (:profession IS NULL OR p.profession = :profession)
          AND (
              :query = ''
              OR p.display_name LIKE '%' || :query || '%' ESCAPE '\'
              OR p.normalized_name LIKE '%' || :query || '%' ESCAPE '\'
              OR COALESCE(p.profession_detail, '') LIKE '%' || :query || '%' ESCAPE '\'
              OR EXISTS (
                  SELECT 1 FROM personnel_name_aliases a
                  WHERE a.personnel_id = p.id
                    AND (
                        a.raw_alias LIKE '%' || :query || '%' ESCAPE '\'
                        OR a.normalized_alias LIKE '%' || :query || '%' ESCAPE '\'
                    )
              )
          )
        ORDER BY p.is_active DESC, p.display_name COLLATE NOCASE ASC
        """
    )
    fun observeSummaries(
        query: String,
        profession: String?,
        includeInactive: Boolean
    ): Flow<List<PersonnelSummaryRow>>

    @Query("SELECT * FROM personnel_identities WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): PersonnelIdentityEntity?

    @Query(
        """
        SELECT * FROM personnel_identities
        WHERE profession = :profession AND is_active = 1
        ORDER BY display_name COLLATE NOCASE ASC
        """
    )
    suspend fun getActiveByProfession(profession: String): List<PersonnelIdentityEntity>

    @Query("SELECT * FROM personnel_name_aliases WHERE personnel_id = :personnelId ORDER BY created_at_epoch_ms ASC")
    suspend fun getAliasesFor(personnelId: String): List<PersonnelNameAliasEntity>

    @Query(
        """
        SELECT a.* FROM personnel_name_aliases a
        INNER JOIN personnel_identities p ON p.id = a.personnel_id
        WHERE p.profession = :profession AND p.is_active = 1
        """
    )
    suspend fun getAliasesForActiveProfession(profession: String): List<PersonnelNameAliasEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: PersonnelIdentityEntity)

    @Update
    suspend fun update(entity: PersonnelIdentityEntity)

    @Query("UPDATE personnel_identities SET is_active = :isActive, updated_at_epoch_ms = :updatedAt WHERE id = :id")
    suspend fun setActive(id: String, isActive: Boolean, updatedAt: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAliasIfAbsent(alias: PersonnelNameAliasEntity)

    @Query("DELETE FROM personnel_name_aliases WHERE personnel_id = :personnelId")
    suspend fun deleteAliasesFor(personnelId: String)

    @Query("SELECT * FROM personnel_identities ORDER BY created_at_epoch_ms ASC")
    suspend fun getAll(): List<PersonnelIdentityEntity>

    @Query("SELECT * FROM personnel_name_aliases ORDER BY created_at_epoch_ms ASC")
    suspend fun getAllAliases(): List<PersonnelNameAliasEntity>

    @Upsert
    suspend fun upsertAll(entities: List<PersonnelIdentityEntity>)

    @Upsert
    suspend fun upsertAliases(aliases: List<PersonnelNameAliasEntity>)

    @Query("SELECT COUNT(*) FROM personnel_identities")
    suspend fun countAll(): Int

    @Query("DELETE FROM personnel_name_aliases")
    suspend fun deleteAllAliases()

    @Query("DELETE FROM personnel_identities")
    suspend fun deleteAllPersonnel()
}

@Dao
interface ObservationDao {

    @Query(
        """
        SELECT o.*,
            p.display_name AS personnel_display_name,
            p.is_active AS personnel_is_active
        FROM observations o
        LEFT JOIN personnel_identities p ON p.id = o.personnel_id
        WHERE o.deleted_at_epoch_ms IS NULL
          AND (:startInclusive IS NULL OR o.observed_at_epoch_ms >= :startInclusive)
          AND (:endExclusive IS NULL OR o.observed_at_epoch_ms < :endExclusive)
        ORDER BY o.observed_at_epoch_ms DESC
        """
    )
    fun observeInRange(
        startInclusive: Long?,
        endExclusive: Long?
    ): Flow<List<ObservationWithPersonnelRow>>

    @Query(
        """
        SELECT o.*,
            p.display_name AS personnel_display_name,
            p.is_active AS personnel_is_active
        FROM observations o
        LEFT JOIN personnel_identities p ON p.id = o.personnel_id
        WHERE o.deleted_at_epoch_ms IS NULL
          AND (:startInclusive IS NULL OR o.observed_at_epoch_ms >= :startInclusive)
          AND (:endExclusive IS NULL OR o.observed_at_epoch_ms < :endExclusive)
        ORDER BY o.observed_at_epoch_ms ASC
        """
    )
    suspend fun getInRangeSnapshot(
        startInclusive: Long?,
        endExclusive: Long?
    ): List<ObservationWithPersonnelRow>

    @Query(
        """
        SELECT o.*,
            p.display_name AS personnel_display_name,
            p.is_active AS personnel_is_active
        FROM observations o
        LEFT JOIN personnel_identities p ON p.id = o.personnel_id
        WHERE o.id = :id AND o.deleted_at_epoch_ms IS NULL
        LIMIT 1
        """
    )
    suspend fun getById(id: String): ObservationWithPersonnelRow?

    @Query(
        """
        SELECT COUNT(*) FROM observations
        WHERE deleted_at_epoch_ms IS NULL
          AND (:startInclusive IS NULL OR observed_at_epoch_ms >= :startInclusive)
          AND (:endExclusive IS NULL OR observed_at_epoch_ms < :endExclusive)
        """
    )
    suspend fun countInRange(startInclusive: Long?, endExclusive: Long?): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: ObservationEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(entities: List<ObservationEntity>)

    @Query("SELECT * FROM observations ORDER BY observed_at_epoch_ms ASC")
    suspend fun getAllIncludingDeleted(): List<ObservationEntity>

    @Upsert
    suspend fun upsertAll(entities: List<ObservationEntity>)

    @Query("SELECT COUNT(DISTINCT COALESCE(batch_id, id)) FROM observations WHERE deleted_at_epoch_ms IS NULL")
    suspend fun countActiveAll(): Int

    @Query("DELETE FROM observations")
    suspend fun deleteAllObservations()

    @Update
    suspend fun update(entity: ObservationEntity)

    @Query("UPDATE observations SET deleted_at_epoch_ms = :deletedAt, updated_at_epoch_ms = :updatedAt WHERE id = :id")
    suspend fun softDelete(id: String, deletedAt: Long, updatedAt: Long)

    @Query("SELECT DISTINCT room FROM observations WHERE deleted_at_epoch_ms IS NULL AND room IS NOT NULL AND TRIM(room) != '' ORDER BY room COLLATE NOCASE ASC")
    fun observeDistinctRooms(): Flow<List<String>>

    @Query("SELECT DISTINCT profession_detail FROM observations WHERE deleted_at_epoch_ms IS NULL AND profession = :professionCode AND profession_detail IS NOT NULL AND TRIM(profession_detail) != '' ORDER BY profession_detail COLLATE NOCASE ASC")
    fun observeDistinctProfessionDetails(professionCode: String): Flow<List<String>>

    @Query("UPDATE observations SET deleted_at_epoch_ms = NULL, updated_at_epoch_ms = :updatedAt WHERE id = :id")
    suspend fun restore(id: String, updatedAt: Long)
}

@Dao
interface DraftDao {

    @Query(
        """
        SELECT * FROM draft_evaluations
        WHERE (:startInclusive IS NULL OR observed_at_epoch_ms >= :startInclusive)
          AND (:endExclusive IS NULL OR observed_at_epoch_ms < :endExclusive)
        ORDER BY updated_at_epoch_ms DESC
        """
    )
    fun observeInRange(
        startInclusive: Long?,
        endExclusive: Long?
    ): Flow<List<DraftEvaluationEntity>>

    @Query("SELECT * FROM draft_evaluations WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DraftEvaluationEntity?

    @Query("SELECT * FROM draft_evaluations ORDER BY updated_at_epoch_ms DESC")
    suspend fun getAll(): List<DraftEvaluationEntity>

    @Query("SELECT COUNT(*) FROM draft_evaluations")
    suspend fun countAll(): Int

    @Upsert
    suspend fun upsert(entity: DraftEvaluationEntity)

    @Upsert
    suspend fun upsertAll(entities: List<DraftEvaluationEntity>)

    @Query("DELETE FROM draft_evaluations WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM draft_evaluations")
    suspend fun deleteAll()
}
