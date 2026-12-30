package id.handhygiene.monitor.data.backup

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.room.withTransaction
import id.handhygiene.monitor.data.local.database.AppDatabase
import id.handhygiene.monitor.data.logging.ErrorLogStore
import id.handhygiene.monitor.domain.repository.DatabaseHealth
import id.handhygiene.monitor.domain.repository.SettingsRepository
import id.handhygiene.monitor.domain.time.PeriodBoundaryCalculator
import id.handhygiene.monitor.domain.time.TimeProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.time.format.DateTimeFormatter
import java.util.Locale

data class BackupSummary(
    val personnelCount: Int,
    val aliasCount: Int,
    val observationCount: Int,
    val draftCount: Int = 0
)

data class AutoBackupOutcome(
    val fileName: String,
    val folderDisplayPath: String,
    val summary: BackupSummary,
    val completedAtEpochMs: Long
)

/**
 * Full offline backup, non-destructive transactional restore, automatic periodic backup,
 * real SQLite integrity checks, and password-gated debug reset manager.
 */
class BackupManager(
    private val context: Context,
    private val database: AppDatabase,
    private val settingsRepository: SettingsRepository,
    private val errorLogStore: ErrorLogStore,
    private val timeProvider: TimeProvider
) {
    private val autoStampFmt = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.US)

    suspend fun getDatabaseHealth(): DatabaseHealth = withContext(Dispatchers.IO) {
        val db = database.openHelper.readableDatabase
        val journalMode = runCatching {
            db.query("PRAGMA journal_mode").use { c ->
                if (c.moveToFirst()) c.getString(0) else ""
            }
        }.getOrDefault("")
        val quickCheck = runCatching {
            db.query("PRAGMA quick_check").use { c ->
                if (c.moveToFirst()) c.getString(0) else ""
            }
        }.getOrDefault("")

        DatabaseHealth(
            personnelCount = database.personnelDao().countAll(),
            activeObservationCount = database.observationDao().countActiveAll(),
            draftCount = database.draftDao().countAll(),
            isWalActive = journalMode.equals("wal", ignoreCase = true),
            integrityOk = quickCheck.equals("ok", ignoreCase = true)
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

    private suspend fun buildVerifiedBackupJson(): Pair<BackupPayload, String> {
        val currentSettings = settingsRepository.settingsFlow.first()
        val payload = database.withTransaction {
            BackupPayload(
                exportedAtEpochMs = timeProvider.now().toEpochMilli(),
                personnel = database.personnelDao().getAll(),
                aliases = database.personnelDao().getAllAliases(),
                observations = database.observationDao().getAllIncludingDeleted(),
                drafts = database.draftDao().getAll(),
                settings = BackupSettingsSnapshot(
                    hospitalName = currentSettings.hospitalName,
                    unitName = currentSettings.unitName,
                    timeZoneId = currentSettings.timeZoneId
                )
            )
        }
        val json = BackupCodec.encode(payload)
        // Sanity round-trip verify before writing out to storage.
        val verified = BackupCodec.decode(json)
        if (verified.observations.size != payload.observations.size ||
            verified.personnel.size != payload.personnel.size ||
            verified.aliases.size != payload.aliases.size ||
            verified.drafts.size != payload.drafts.size
        ) {
            throw IllegalStateException("Verifikasi cadangan gagal sebelum disimpan.")
        }
        return payload to json
    }

    suspend fun exportToUri(destinationUri: Uri): BackupSummary = withContext(Dispatchers.IO) {
        try {
            val (payload, json) = buildVerifiedBackupJson()
            val out = context.contentResolver.openOutputStream(destinationUri, "wt")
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
        } catch (t: Throwable) {
            errorLogStore.record("BackupManager.exportToUri", t)
            throw t
        }
    }

    /**
     * Writes an automatic periodic backup to `Documents/Handevo/Backups/` on Android 10+
     * (via MediaStore — survives app uninstall, requires zero runtime permissions) or
     * app-external `Documents/Handevo/Backups/` on Android 8–9. Retains latest [MAX_AUTO_BACKUPS] files.
     */
    suspend fun runAutoBackup(): AutoBackupOutcome = withContext(Dispatchers.IO) {
        try {
            val currentSettings = settingsRepository.settingsFlow.first()
            val zone = PeriodBoundaryCalculator.safeZoneId(currentSettings.timeZoneId)
            val now = timeProvider.now()
            val stamp = now.atZone(zone).format(autoStampFmt)
            val fileName = "${AUTO_BACKUP_PREFIX}${stamp}.json"
            val (payload, json) = buildVerifiedBackupJson()
            val bytes = json.toByteArray(StandardCharsets.UTF_8)

            val folderDisplayPath = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                writeAutoBackupMediaStore(fileName, bytes)
                pruneOldAutoBackupsMediaStore()
                "Documents/Handevo/Backups"
            } else {
                val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS)
                    ?: File(context.filesDir, "Documents")
                val backupDir = File(baseDir, "Handevo/Backups").apply { mkdirs() }
                val targetFile = File(backupDir, fileName)
                FileOutputStream(targetFile).use { fos ->
                    fos.write(bytes)
                    fos.flush()
                    fos.fd.sync()
                }
                pruneOldAutoBackupsLegacy(backupDir)
                "Android/data/${context.packageName}/files/Documents/Handevo/Backups"
            }

            val completedMs = now.toEpochMilli()
            settingsRepository.recordAutoBackupResult(completedMs, "$folderDisplayPath/$fileName")

            AutoBackupOutcome(
                fileName = fileName,
                folderDisplayPath = folderDisplayPath,
                summary = BackupSummary(
                    personnelCount = payload.personnel.size,
                    aliasCount = payload.aliases.size,
                    observationCount = payload.observations.size,
                    draftCount = payload.drafts.size
                ),
                completedAtEpochMs = completedMs
            )
        } catch (t: Throwable) {
            errorLogStore.record("BackupManager.runAutoBackup", t)
            throw t
        }
    }

    private fun writeAutoBackupMediaStore(fileName: String, bytes: ByteArray) {
        val resolver = context.contentResolver
        val relativePath = "${Environment.DIRECTORY_DOCUMENTS}/Handevo/Backups/"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, BACKUP_MIME_TYPE)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val collection = MediaStore.Files.getContentUri("external")
        val itemUri = resolver.insert(collection, values)
            ?: throw IllegalStateException("Gagal membuat file cadangan otomatis di Documents/Handevo/Backups.")

        try {
            val out = resolver.openOutputStream(itemUri, "wt")
                ?: throw IllegalStateException("Gagal membuka stream file cadangan otomatis.")
            out.use { stream ->
                stream.write(bytes)
                stream.flush()
            }
            val doneValues = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            resolver.update(itemUri, doneValues, null, null)
        } catch (t: Throwable) {
            runCatching { resolver.delete(itemUri, null, null) }
            throw t
        }
    }

    private fun pruneOldAutoBackupsMediaStore() {
        runCatching {
            val resolver = context.contentResolver
            val collection = MediaStore.Files.getContentUri("external")
            val projection = arrayOf(
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.DATE_ADDED
            )
            val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?"
            val args = arrayOf("%Handevo/Backups%", "$AUTO_BACKUP_PREFIX%.json")
            val sortOrder = "${MediaStore.MediaColumns.DATE_ADDED} DESC"
            val ids = mutableListOf<Long>()
            resolver.query(collection, projection, selection, args, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                while (cursor.moveToNext()) {
                    ids.add(cursor.getLong(idCol))
                }
            }
            ids.drop(MAX_AUTO_BACKUPS).forEach { oldId ->
                val uri = ContentUris.withAppendedId(collection, oldId)
                resolver.delete(uri, null, null)
            }
        }
    }

    private fun pruneOldAutoBackupsLegacy(backupDir: File) {
        runCatching {
            backupDir.listFiles { f ->
                f.isFile && f.name.startsWith(AUTO_BACKUP_PREFIX) && f.name.endsWith(".json")
            }
                ?.sortedByDescending { it.lastModified() }
                ?.drop(MAX_AUTO_BACKUPS)
                ?.forEach { it.delete() }
        }
    }

    suspend fun restoreFromUri(sourceUri: Uri): BackupSummary = withContext(Dispatchers.IO) {
        try {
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

            payload.settings?.let { restored ->
                val current = settingsRepository.settingsFlow.first()
                settingsRepository.updateSettings(
                    current.copy(
                        hospitalName = restored.hospitalName.ifBlank { current.hospitalName },
                        unitName = restored.unitName.ifBlank { current.unitName },
                        timeZoneId = restored.timeZoneId.ifBlank { current.timeZoneId }
                    )
                )
            }

            BackupSummary(
                personnelCount = payload.personnel.size,
                aliasCount = payload.aliases.size,
                observationCount = payload.observations.size,
                draftCount = payload.drafts.size
            )
        } catch (t: Throwable) {
            errorLogStore.record("BackupManager.restoreFromUri", t)
            throw t
        }
    }

    companion object {
        const val BACKUP_MIME_TYPE = "application/json"
        private const val AUTO_BACKUP_PREFIX = "AutoBackup_Handevo_"
        private const val MAX_AUTO_BACKUPS = 8
    }
}
