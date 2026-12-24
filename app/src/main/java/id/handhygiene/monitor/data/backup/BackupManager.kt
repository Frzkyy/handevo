package id.handhygiene.monitor.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import id.handhygiene.monitor.data.local.database.AppDatabase
import id.handhygiene.monitor.domain.repository.DatabaseHealth
import id.handhygiene.monitor.domain.time.PeriodBoundaryCalculator
import id.handhygiene.monitor.domain.time.TimeProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets

data class BackupSummary(
    val personnelCount: Int,
    val aliasCount: Int,
    val observationCount: Int,
    val draftCount: Int = 0
)

/**
 * Full offline backup, non-destructive transactional restore, and password-gated
 * debug reset manager.
 */
class BackupManager(
    private val context: Context,
    private val database: AppDatabase,
    private val timeProvider: TimeProvider
) {
    suspend fun getDatabaseHealth(): DatabaseHealth = withContext(Dispatchers.IO) {
        DatabaseHealth(
            personnelCount = database.personnelDao().countAll(),
            activeObservationCount = database.observationDao().countActiveAll(),
            draftCount = database.draftDao().countAll()
        )
    }

    /**
     * Debug reset: permanently wipes ALL local tables inside a single transaction.
     * Caller must gate this behind explicit debug password & confirmation dialog.
     */
    suspend fun resetAllData() = withContext(Dispatchers.IO) {
        database.withTransaction {
            database.draftDao().deleteAll()
            database.observationDao().deleteAllObservations()
            database.personnelDao().deleteAllAliases()
            database.personnelDao().deleteAllPersonnel()
        }
    }

    fun suggestedFileName(timeZoneId: String): String {
        val zone = PeriodBoundaryCalculator.safeZoneId(timeZoneId)
        val stamp = timeProvider.now().atZone(zone).format(PeriodBoundaryCalculator.FILE_TIMESTAMP_FORMATTER)
        return "Backup_HandHygiene_${stamp}.json"
    }

    suspend fun exportToUri(destinationUri: Uri): BackupSummary = withContext(Dispatchers.IO) {
        val payload = database.withTransaction {
            BackupPayload(
                exportedAtEpochMs = timeProvider.now().toEpochMilli(),
                personnel = database.personnelDao().getAll(),
                aliases = database.personnelDao().getAllAliases(),
                observations = database.observationDao().getAllIncludingDeleted(),
                drafts = database.draftDao().getAll()
            )
        }
        val json = BackupCodec.encode(payload)
        // Sanity round-trip verify before writing out to storage.
        val verified = BackupCodec.decode(json)
        if (verified.observations.size != payload.observations.size ||
            verified.personnel.size != payload.personnel.size
        ) {
            throw IllegalStateException("Verifikasi cadangan gagal sebelum disimpan.")
        }

        val out = context.contentResolver.openOutputStream(destinationUri, "w")
            ?: throw IllegalStateException("Tidak dapat membuka lokasi penyimpanan backup.")
        out.use { stream ->
            stream.write(json.toByteArray(StandardCharsets.UTF_8))
            stream.flush()
        }

        BackupSummary(
            personnelCount = payload.personnel.size,
            aliasCount = payload.aliases.size,
            observationCount = payload.observations.size,
            draftCount = payload.drafts.size
        )
    }

    suspend fun restoreFromUri(sourceUri: Uri): BackupSummary = withContext(Dispatchers.IO) {
        val input = context.contentResolver.openInputStream(sourceUri)
            ?: throw IllegalStateException("Tidak dapat membuka file backup yang dipilih.")
        val raw = input.use { stream ->
            stream.bufferedReader(StandardCharsets.UTF_8).readText()
        }
        val payload = BackupCodec.decode(raw)

        // Atomic non-destructive restore: upserts records by UUID so existing records
        // that aren't in the backup remain safe and intact.
        database.withTransaction {
            if (payload.personnel.isNotEmpty()) {
                database.personnelDao().upsertAll(payload.personnel)
            }
            if (payload.aliases.isNotEmpty()) {
                database.personnelDao().upsertAliases(payload.aliases)
            }
            if (payload.observations.isNotEmpty()) {
                database.observationDao().upsertAll(payload.observations)
            }
            if (payload.drafts.isNotEmpty()) {
                database.draftDao().upsertAll(payload.drafts)
            }
        }

        BackupSummary(
            personnelCount = payload.personnel.size,
            aliasCount = payload.aliases.size,
            observationCount = payload.observations.size,
            draftCount = payload.drafts.size
        )
    }

    companion object {
        const val BACKUP_MIME_TYPE = "application/json"
    }
}
