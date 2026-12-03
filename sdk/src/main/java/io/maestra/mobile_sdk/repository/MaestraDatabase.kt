package io.maestra.mobile_sdk.repository

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import io.maestra.mobile_sdk.converters.MaestraRoomConverter
import io.maestra.mobile_sdk.data.ConfigurationsDao
import io.maestra.mobile_sdk.data.EventsDao
import io.maestra.mobile_sdk.logger.maestraLogI
import io.maestra.mobile_sdk.managers.DbManager.CONFIGURATION_TABLE_NAME
import io.maestra.mobile_sdk.managers.DbManager.DATABASE_NAME
import io.maestra.mobile_sdk.managers.DbManager.EVENTS_TABLE_NAME
import io.maestra.mobile_sdk.models.Configuration
import io.maestra.mobile_sdk.models.Event

@Database(entities = [Configuration::class, Event::class], exportSchema = false, version = 5)
@TypeConverters(MaestraRoomConverter::class)
internal abstract class MaestraDatabase : RoomDatabase() {

    companion object {

        private val MIGRATION_1_2 = object : Migration(1, 2) {

            override fun migrate(db: SupportSQLiteDatabase) {
                val query = "ALTER TABLE ${legacyConfigurationTable(db)} " +
                    "ADD COLUMN shouldCreateCustomer INTEGER NOT NULL DEFAULT 1"
                db.execSQL(query)
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {

            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE ${legacyConfigurationTable(db)} ADD COLUMN operationsDomain TEXT"
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {

            override fun migrate(db: SupportSQLiteDatabase) {
                maestraLogI("DB migration 3->4 started")
                db.execSQL(
                    "ALTER TABLE ${legacyConfigurationTable(db)} " +
                        "ADD COLUMN shouldIncludeVersionCode INTEGER NOT NULL DEFAULT 1"
                )
                maestraLogI("DB migration 3->4 finished")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {

            override fun migrate(db: SupportSQLiteDatabase) {
                val eventsTable = LegacyStorageMigration.legacyTableName(
                    db,
                    LegacyStorageMigration.EVENTS_TABLE_SUFFIX,
                    EVENTS_TABLE_NAME
                )
                db.execSQL("ALTER TABLE $eventsTable RENAME TO $EVENTS_TABLE_NAME")
                db.execSQL("ALTER TABLE ${legacyConfigurationTable(db)} RENAME TO $CONFIGURATION_TABLE_NAME")
            }
        }

        // Versions 1–4 exist only in a database moved from its pre-rename file (see LegacyStorageMigration),
        // so these migrations run on the pre-rename table names.
        private fun legacyConfigurationTable(db: SupportSQLiteDatabase): String =
            LegacyStorageMigration.legacyTableName(
                db,
                LegacyStorageMigration.CONFIGURATION_TABLE_SUFFIX,
                CONFIGURATION_TABLE_NAME
            )

        internal var isTestMode = false

        internal fun getInstance(context: Context) = if (!isTestMode) {
            LegacyStorageMigration.migrateDatabase(context, DATABASE_NAME)
            Room
                .databaseBuilder(
                    context.applicationContext,
                    MaestraDatabase::class.java,
                    DATABASE_NAME,
                ).addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_5
                )
                .build()
        } else {
            Room
                .inMemoryDatabaseBuilder(context.applicationContext, MaestraDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        }
    }

    abstract fun configurationDao(): ConfigurationsDao

    abstract fun eventsDao(): EventsDao
}
