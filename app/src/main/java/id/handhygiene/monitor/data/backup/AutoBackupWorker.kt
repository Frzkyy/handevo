package id.handhygiene.monitor.data.backup

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import id.handhygiene.monitor.HandHygieneApp
import id.handhygiene.monitor.domain.model.AppSettings
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class AutoBackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? HandHygieneApp ?: return Result.failure()
        val container = app.container
        return runCatching {
            val settings = container.settingsRepository.settingsFlow.first()
            if (!settings.autoBackupEnabled) return Result.success()
            container.backupManager.runAutoBackup()
            Result.success()
        }.getOrElse { err ->
            container.errorLogStore.record("AutoBackupWorker", err)
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}

object AutoBackupScheduler {
    private const val UNIQUE_WORK_NAME = "handevo_periodic_auto_backup"
    private const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L

    fun syncSchedule(context: Context, enabled: Boolean, intervalDays: Int) {
        val workManager = WorkManager.getInstance(context.applicationContext)
        if (!enabled) {
            workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
            return
        }
        val safeDays = intervalDays.coerceIn(
            AppSettings.MIN_AUTO_BACKUP_INTERVAL_DAYS,
            AppSettings.MAX_AUTO_BACKUP_INTERVAL_DAYS
        ).toLong()

        val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(safeDays, TimeUnit.DAYS)
            .build()

        workManager.enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    suspend fun runIfOverdue(
        settings: AppSettings,
        backupManager: BackupManager,
        nowEpochMs: Long
    ) {
        if (!settings.autoBackupEnabled) return
        val intervalMs = settings.autoBackupIntervalDays.coerceIn(
            AppSettings.MIN_AUTO_BACKUP_INTERVAL_DAYS,
            AppSettings.MAX_AUTO_BACKUP_INTERVAL_DAYS
        ).toLong() * MILLIS_PER_DAY
        val lastMs = settings.lastAutoBackupEpochMs
        if (lastMs == null || (nowEpochMs - lastMs) >= intervalMs) {
            runCatching { backupManager.runAutoBackup() }
        }
    }
}
