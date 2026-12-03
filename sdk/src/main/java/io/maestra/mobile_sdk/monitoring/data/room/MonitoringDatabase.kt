package io.maestra.mobile_sdk.monitoring.data.room

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import io.maestra.mobile_sdk.monitoring.data.room.dao.MonitoringDao
import io.maestra.mobile_sdk.monitoring.data.room.entities.MonitoringEntity

@Database(entities = [MonitoringEntity::class], exportSchema = false, version = 3)
internal abstract class MonitoringDatabase : RoomDatabase() {

    companion object {
        // Pre-rename table names appear only here, as the source of the renames.
        private const val TABLE_NAME_V2 = "mb_monitoring"

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DELETE FROM monitoring")
                db.execSQL("ALTER TABLE monitoring RENAME TO $TABLE_NAME_V2")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE $TABLE_NAME_V2 RENAME TO ${MonitoringEntity.TABLE_NAME}")
            }
        }

        val MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3)
    }

    abstract fun monitoringDao(): MonitoringDao
}
