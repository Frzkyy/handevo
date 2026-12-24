package id.handhygiene.monitor.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import id.handhygiene.monitor.domain.model.DraftEvaluation
import id.handhygiene.monitor.domain.model.GloveUsage
import id.handhygiene.monitor.domain.model.HandHygieneMethod
import id.handhygiene.monitor.domain.model.Observation
import id.handhygiene.monitor.domain.model.ObservationWithPersonnel
import id.handhygiene.monitor.domain.model.PersonnelIdentity
import id.handhygiene.monitor.domain.model.PersonnelNameAlias
import id.handhygiene.monitor.domain.model.PersonnelSummary
import id.handhygiene.monitor.domain.model.Profession
import id.handhygiene.monitor.domain.model.WhoMoment
import java.time.Instant
import java.util.UUID

@Entity(
    tableName = "personnel_identities",
    indices = [
        Index(value = ["profession", "is_active"]),
        Index(value = ["profession", "normalized_name"])
    ]
)
data class PersonnelIdentityEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "display_name")
    val displayName: String,
    @ColumnInfo(name = "normalized_name")
    val normalizedName: String,
    @ColumnInfo(name = "profession")
    val profession: String,
    @ColumnInfo(name = "profession_detail")
    val professionDetail: String?,
    @ColumnInfo(name = "is_active")
    val isActive: Boolean,
    @ColumnInfo(name = "created_at_epoch_ms")
    val createdAtEpochMs: Long,
    @ColumnInfo(name = "updated_at_epoch_ms")
    val updatedAtEpochMs: Long
) {
    fun toDomain(): PersonnelIdentity = PersonnelIdentity(
        id = UUID.fromString(id),
        displayName = displayName,
        normalizedName = normalizedName,
        profession = Profession.fromCode(profession),
        professionDetail = professionDetail,
        isActive = isActive,
        createdAt = Instant.ofEpochMilli(createdAtEpochMs),
        updatedAt = Instant.ofEpochMilli(updatedAtEpochMs)
    )
}

@Entity(
    tableName = "personnel_name_aliases",
    foreignKeys = [
        ForeignKey(
            entity = PersonnelIdentityEntity::class,
            parentColumns = ["id"],
            childColumns = ["personnel_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["personnel_id"]),
        // Uniqueness is scoped per identity, NOT globally, so different people may share a name.
        Index(value = ["personnel_id", "normalized_alias"], unique = true),
        Index(value = ["normalized_alias"])
    ]
)
data class PersonnelNameAliasEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "personnel_id")
    val personnelId: String,
    @ColumnInfo(name = "raw_alias")
    val rawAlias: String,
    @ColumnInfo(name = "normalized_alias")
    val normalizedAlias: String,
    @ColumnInfo(name = "created_at_epoch_ms")
    val createdAtEpochMs: Long
) {
    fun toDomain(): PersonnelNameAlias = PersonnelNameAlias(
        id = UUID.fromString(id),
        personnelId = UUID.fromString(personnelId),
        rawAlias = rawAlias,
        normalizedAlias = normalizedAlias,
        createdAt = Instant.ofEpochMilli(createdAtEpochMs)
    )
}

@Entity(
    tableName = "observations",
    foreignKeys = [
        ForeignKey(
            entity = PersonnelIdentityEntity::class,
            parentColumns = ["id"],
            childColumns = ["personnel_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["observed_at_epoch_ms"]),
        Index(value = ["personnel_id"]),
        Index(value = ["profession"]),
        Index(value = ["moment"]),
        Index(value = ["deleted_at_epoch_ms"]),
        Index(value = ["batch_id"]),
        Index(value = ["room"])
    ]
)
data class ObservationEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "personnel_id")
    val personnelId: String?,
    @ColumnInfo(name = "profession")
    val profession: String,
    @ColumnInfo(name = "profession_detail")
    val professionDetail: String?,
    @ColumnInfo(name = "observed_name_input")
    val observedNameInput: String?,
    @ColumnInfo(name = "observed_at_epoch_ms")
    val observedAtEpochMs: Long,
    @ColumnInfo(name = "moment")
    val moment: String,
    @ColumnInfo(name = "hand_hygiene_performed")
    val handHygienePerformed: Boolean,
    @ColumnInfo(name = "method")
    val method: String,
    @ColumnInfo(name = "gloves_used")
    val glovesUsed: String,
    @ColumnInfo(name = "notes")
    val notes: String?,
    @ColumnInfo(name = "created_at_epoch_ms")
    val createdAtEpochMs: Long,
    @ColumnInfo(name = "updated_at_epoch_ms")
    val updatedAtEpochMs: Long,
    @ColumnInfo(name = "deleted_at_epoch_ms")
    val deletedAtEpochMs: Long?,
    @ColumnInfo(name = "batch_id")
    val batchId: String? = null,
    @ColumnInfo(name = "room")
    val room: String? = null
) {
    fun toDomain(): Observation = Observation(
        id = UUID.fromString(id),
        personnelId = personnelId?.let(UUID::fromString),
        profession = Profession.fromCode(profession),
        professionDetail = professionDetail,
        observedNameInput = observedNameInput,
        observedAt = Instant.ofEpochMilli(observedAtEpochMs),
        moment = WhoMoment.fromCode(moment),
        handHygienePerformed = handHygienePerformed,
        method = HandHygieneMethod.fromCode(method),
        glovesUsed = GloveUsage.fromCode(glovesUsed),
        notes = notes,
        createdAt = Instant.ofEpochMilli(createdAtEpochMs),
        updatedAt = Instant.ofEpochMilli(updatedAtEpochMs),
        deletedAt = deletedAtEpochMs?.let(Instant::ofEpochMilli),
        batchId = batchId?.let(UUID::fromString),
        room = room
    )
}

data class ObservationWithPersonnelRow(
    @Embedded val observation: ObservationEntity,
    @ColumnInfo(name = "personnel_display_name") val personnelDisplayName: String?,
    @ColumnInfo(name = "personnel_is_active") val personnelIsActive: Boolean?
) {
    fun toDomain(): ObservationWithPersonnel = ObservationWithPersonnel(
        observation = observation.toDomain(),
        personnelDisplayName = personnelDisplayName,
        personnelIsActive = personnelIsActive
    )
}

data class PersonnelSummaryRow(
    @Embedded val identity: PersonnelIdentityEntity,
    @ColumnInfo(name = "observation_count") val observationCount: Int,
    @ColumnInfo(name = "alias_count") val aliasCount: Int
) {
    fun toDomain(): PersonnelSummary = PersonnelSummary(
        identity = identity.toDomain(),
        observationCount = observationCount,
        aliasCount = aliasCount
    )
}

@Entity(
    tableName = "draft_evaluations",
    indices = [
        Index(value = ["observed_at_epoch_ms"]),
        Index(value = ["updated_at_epoch_ms"])
    ]
)
data class DraftEvaluationEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "personnel_id")
    val personnelId: String?,
    @ColumnInfo(name = "profession")
    val profession: String?,
    @ColumnInfo(name = "profession_detail")
    val professionDetail: String?,
    @ColumnInfo(name = "observed_name_input")
    val observedNameInput: String?,
    @ColumnInfo(name = "observed_at_epoch_ms")
    val observedAtEpochMs: Long,
    @ColumnInfo(name = "m1_method")
    val m1Method: String?,
    @ColumnInfo(name = "m2_method")
    val m2Method: String?,
    @ColumnInfo(name = "m3_method")
    val m3Method: String?,
    @ColumnInfo(name = "m3_gloves")
    val m3Gloves: String?,
    @ColumnInfo(name = "m4_method")
    val m4Method: String?,
    @ColumnInfo(name = "m5_method")
    val m5Method: String?,
    @ColumnInfo(name = "room")
    val room: String? = null,
    @ColumnInfo(name = "notes")
    val notes: String?,
    @ColumnInfo(name = "created_at_epoch_ms")
    val createdAtEpochMs: Long,
    @ColumnInfo(name = "updated_at_epoch_ms")
    val updatedAtEpochMs: Long
) {
    fun toDomain(): DraftEvaluation = DraftEvaluation(
        id = UUID.fromString(id),
        personnelId = personnelId?.let(UUID::fromString),
        profession = profession?.let { runCatching { Profession.fromCode(it) }.getOrNull() },
        professionDetail = professionDetail,
        observedNameInput = observedNameInput,
        observedAt = Instant.ofEpochMilli(observedAtEpochMs),
        m1Method = m1Method?.let { runCatching { HandHygieneMethod.fromCode(it) }.getOrNull() },
        m2Method = m2Method?.let { runCatching { HandHygieneMethod.fromCode(it) }.getOrNull() },
        m3Method = m3Method?.let { runCatching { HandHygieneMethod.fromCode(it) }.getOrNull() },
        m3Gloves = m3Gloves?.let { runCatching { GloveUsage.fromCode(it) }.getOrNull() },
        m4Method = m4Method?.let { runCatching { HandHygieneMethod.fromCode(it) }.getOrNull() },
        m5Method = m5Method?.let { runCatching { HandHygieneMethod.fromCode(it) }.getOrNull() },
        room = room,
        notes = notes,
        createdAt = Instant.ofEpochMilli(createdAtEpochMs),
        updatedAt = Instant.ofEpochMilli(updatedAtEpochMs)
    )
}
