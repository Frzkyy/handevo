package id.handhygiene.monitor

import android.content.Context
import id.handhygiene.monitor.data.backup.BackupManager
import id.handhygiene.monitor.data.exporter.ReportExporter
import id.handhygiene.monitor.data.local.database.AppDatabase
import id.handhygiene.monitor.data.logging.ErrorLogStore
import id.handhygiene.monitor.data.repository.DataStoreSettingsRepository
import id.handhygiene.monitor.data.repository.RoomDraftRepository
import id.handhygiene.monitor.data.repository.RoomObservationRepository
import id.handhygiene.monitor.data.repository.RoomPersonnelRepository
import id.handhygiene.monitor.domain.identity.DefaultNameNormalizer
import id.handhygiene.monitor.domain.identity.NameMatcher
import id.handhygiene.monitor.domain.identity.NameNormalizer
import id.handhygiene.monitor.domain.identity.PureKotlinNameMatcher
import id.handhygiene.monitor.domain.repository.DraftRepository
import id.handhygiene.monitor.domain.repository.ObservationRepository
import id.handhygiene.monitor.domain.repository.PersonnelRepository
import id.handhygiene.monitor.domain.repository.SettingsRepository
import id.handhygiene.monitor.domain.time.SystemTimeProvider
import id.handhygiene.monitor.domain.time.TimeProvider

/**
 * Lightweight manual dependency container. Keeps dependencies minimal and testing straightforward.
 */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext

    val timeProvider: TimeProvider = SystemTimeProvider
    val errorLogStore: ErrorLogStore = ErrorLogStore(appContext)
    val nameNormalizer: NameNormalizer = DefaultNameNormalizer()
    val database: AppDatabase = AppDatabase.create(appContext)

    val personnelRepository: PersonnelRepository = RoomPersonnelRepository(
        dao = database.personnelDao(),
        normalizer = nameNormalizer,
        timeProvider = timeProvider
    )

    val observationRepository: ObservationRepository = RoomObservationRepository(
        database = database,
        observationDao = database.observationDao(),
        personnelDao = database.personnelDao(),
        normalizer = nameNormalizer,
        timeProvider = timeProvider
    )

    val draftRepository: DraftRepository = RoomDraftRepository(
        database = database,
        draftDao = database.draftDao(),
        observationDao = database.observationDao(),
        personnelDao = database.personnelDao(),
        normalizer = nameNormalizer,
        timeProvider = timeProvider
    )

    val settingsRepository: SettingsRepository = DataStoreSettingsRepository(appContext)

    val nameMatcher: NameMatcher = PureKotlinNameMatcher(
        normalizer = nameNormalizer,
        loadByProfession = { profession ->
            personnelRepository.getActiveWithAliasesByProfession(profession)
        }
    )

    val reportExporter: ReportExporter = ReportExporter(
        context = appContext,
        observationRepository = observationRepository,
        timeProvider = timeProvider
    )

    val backupManager: BackupManager = BackupManager(
        context = appContext,
        database = database,
        settingsRepository = settingsRepository,
        errorLogStore = errorLogStore,
        timeProvider = timeProvider
    )
}
