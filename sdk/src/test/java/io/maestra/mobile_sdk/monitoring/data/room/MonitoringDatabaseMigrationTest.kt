package io.maestra.mobile_sdk.monitoring.data.room

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.maestra.mobile_sdk.di.modules.MONITORING_DATABASE_NAME
import io.maestra.mobile_sdk.monitoring.data.room.entities.MonitoringEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
internal class MonitoringDatabaseMigrationTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(MONITORING_DATABASE_NAME)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(MONITORING_DATABASE_NAME)
    }

    @Test
    fun `logs stored before the table rename survive the upgrade`() {
        createDatabaseV2(
            "2026-01-01T00:00:00" to "first log",
            "2026-01-02T00:00:00" to "second log",
        )

        // Same builder options as MonitoringModule: a missing migration would wipe the logs instead of failing.
        val database = Room.databaseBuilder(context, MonitoringDatabase::class.java, MONITORING_DATABASE_NAME)
            .fallbackToDestructiveMigration()
            .addMigrations(*MonitoringDatabase.MIGRATIONS)
            .build()
        val logs = runBlocking {
            database.monitoringDao().getLogs("2026-01-01T00:00:00", "2026-12-31T00:00:00")
        }
        database.close()

        assertEquals(listOf("first log", "second log"), logs.map(MonitoringEntity::log))
        assertEquals("maestra_monitoring", MonitoringEntity.TABLE_NAME)
    }

    private fun createDatabaseV2(vararg logs: Pair<String, String>) {
        val file = context.getDatabasePath(MONITORING_DATABASE_NAME).apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `mb_monitoring` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`timestamp` TEXT NOT NULL, `log` TEXT NOT NULL)"
            )
            db.execSQL("CREATE TABLE room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            db.execSQL("INSERT INTO room_master_table (id,identity_hash) VALUES(42, 'v2')")
            logs.forEach { (time, log) ->
                db.execSQL("INSERT INTO `mb_monitoring` (timestamp, log) VALUES (?, ?)", arrayOf(time, log))
            }
            db.version = 2
        }
    }
}
