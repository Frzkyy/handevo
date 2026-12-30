package id.handhygiene.monitor

import android.app.Application
import id.handhygiene.monitor.data.backup.AutoBackupScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class HandHygieneApp : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.errorLogStore.installUncaughtExceptionHandler()

        appScope.launch {
            runCatching {
                val settings = container.settingsRepository.settingsFlow.first()
                AutoBackupScheduler.syncSchedule(
                    context = this@HandHygieneApp,
                    enabled = settings.autoBackupEnabled,
                    intervalDays = settings.autoBackupIntervalDays
                )
                AutoBackupScheduler.runIfOverdue(
                    settings = settings,
                    backupManager = container.backupManager,
                    nowEpochMs = container.timeProvider.now().toEpochMilli()
                )
            }.onFailure { err ->
                container.errorLogStore.record("HandHygieneApp.startup", err)
            }
        }
    }
}
