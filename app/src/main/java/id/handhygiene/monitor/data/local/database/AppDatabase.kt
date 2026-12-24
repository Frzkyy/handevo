package id.handhygiene.monitor.data.local.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import id.handhygiene.monitor.data.local.dao.DraftDao
import id.handhygiene.monitor.data.local.dao.ObservationDao
import id.handhygiene.monitor.data.local.dao.PersonnelDao
import id.handhygiene.monitor.data.local.entity.DraftEvaluationEntity
import id.handhygiene.monitor.data.local.entity.ObservationEntity
import id.handhygiene.monitor.data.local.entity.PersonnelIdentityEntity
import id.handhygiene.monitor.data.local.entity.PersonnelNameAliasEntity

/**
 * Local offline-first SQLite database.
 * - `exportSchema = true` records schema history under `app/schemas`.
 * - Write-Ahead Logging (WAL) is explicitly enabled for maximum durability/availability.
 * - Never call `fallbackToDestructiveMigration()` in production.
 */
@Database(
    entities = [
        PersonnelIdentityEntity::class,
        PersonnelNameAliasEntity::class,
        ObservationEntity::class,
        DraftEvaluationEntity::class
    ],
    version = 4,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun personnelDao(): PersonnelDao
    abstract fun observationDao(): ObservationDao
    abstract fun draftDao(): DraftDao

    companion object {
        const val DATABASE_NAME = "hand_hygiene_monitor.db"

        /** Adds optional `batch_id` column to link multi-moment checklist submissions atomically. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE observations ADD COLUMN batch_id TEXT")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_observations_batch_id ON observations(batch_id)")
            }
        }

        /** Adds dedicated `draft_evaluations` table for unsubmitted in-progress evaluations. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `draft_evaluations` (
                        `id` TEXT NOT NULL,
                        `personnel_id` TEXT,
                        `profession` TEXT,
                        `profession_detail` TEXT,
                        `observed_name_input` TEXT,
                        `observed_at_epoch_ms` INTEGER NOT NULL,
                        `m1_method` TEXT,
                        `m2_method` TEXT,
                        `m3_method` TEXT,
                        `m3_gloves` TEXT,
                        `m4_method` TEXT,
                        `m5_method` TEXT,
                        `notes` TEXT,
                        `created_at_epoch_ms` INTEGER NOT NULL,
                        `updated_at_epoch_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_draft_evaluations_observed_at_epoch_ms` ON `draft_evaluations` (`observed_at_epoch_ms`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_draft_evaluations_updated_at_epoch_ms` ON `draft_evaluations` (`updated_at_epoch_ms`)")
            }
        }

        /** Adds optional `room` column to observations and draft_evaluations for per-ward tracking. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE observations ADD COLUMN room TEXT")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_observations_room ON observations(room)")
                db.execSQL("ALTER TABLE draft_evaluations ADD COLUMN room TEXT")
            }
        }

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                DATABASE_NAME
            )
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .build()
    }
}
