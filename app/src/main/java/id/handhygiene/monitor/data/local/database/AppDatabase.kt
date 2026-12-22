package id.handhygiene.monitor.data.local.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import id.handhygiene.monitor.data.local.dao.ObservationDao
import id.handhygiene.monitor.data.local.dao.PersonnelDao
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
        ObservationEntity::class
    ],
    version = 2,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun personnelDao(): PersonnelDao
    abstract fun observationDao(): ObservationDao

    companion object {
        const val DATABASE_NAME = "hand_hygiene_monitor.db"

        /** Adds optional `batch_id` column to link multi-moment checklist submissions atomically. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE observations ADD COLUMN batch_id TEXT")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_observations_batch_id ON observations(batch_id)")
            }
        }

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                DATABASE_NAME
            )
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
