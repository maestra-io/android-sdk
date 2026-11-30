package io.maestra.mobile_sdk.repository

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.work.Operation
import androidx.work.WorkInfo
import androidx.work.WorkManager
import io.maestra.mobile_sdk.converters.MaestraRoomConverter
import io.maestra.mobile_sdk.inapp.presentation.view.WebViewLocalStateStore
import io.maestra.mobile_sdk.managers.DbManager
import io.maestra.mobile_sdk.managers.SharedPreferencesManager
import io.maestra.mobile_sdk.models.Configuration
import io.maestra.mobile_sdk.models.Event
import io.maestra.mobile_sdk.models.EventType
import io.maestra.mobile_sdk.services.BackgroundWorkManager
import com.google.common.util.concurrent.ListenableFuture
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.runs
import io.mockk.unmockkAll
import io.mockk.verify
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.util.concurrent.Executors

@RunWith(RobolectricTestRunner::class)
internal class LegacyStorageMigrationTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        MaestraDatabase.isTestMode = false
        listOf(LegacyKeys.DATABASE_NAME, NEW_DATABASE_NAME).forEach { context.deleteDatabase(it) }
    }

    @After
    fun tearDown() {
        MaestraDatabase.isTestMode = false
        unmockkAll()
    }

    @Test
    fun `migrateDatabaseFile moves the legacy database with its companion files`() {
        val legacy = context.getDatabasePath(LegacyKeys.DATABASE_NAME).apply { parentFile?.mkdirs() }
        legacy.writeText("main")
        File(legacy.path + "-wal").writeText("wal")

        val moved = LegacyStorageMigration.migrateDatabaseFile(context, LegacyKeys.DATABASE_NAME, NEW_DATABASE_NAME)

        val target = context.getDatabasePath(NEW_DATABASE_NAME)
        assertTrue(moved)
        assertEquals("main", target.readText())
        assertEquals("wal", File(target.path + "-wal").readText())
        assertFalse(legacy.exists())
        assertFalse(File(legacy.path + "-wal").exists())
    }

    @Test
    fun `migrateDatabaseFile keeps an existing database under the new name`() {
        val legacy = context.getDatabasePath(LegacyKeys.DATABASE_NAME).apply { parentFile?.mkdirs() }
        legacy.writeText("legacy")
        context.getDatabasePath(NEW_DATABASE_NAME).writeText("current")

        val moved = LegacyStorageMigration.migrateDatabaseFile(context, LegacyKeys.DATABASE_NAME, NEW_DATABASE_NAME)

        assertFalse(moved)
        assertEquals("current", context.getDatabasePath(NEW_DATABASE_NAME).readText())
        assertTrue(legacy.exists())
    }

    @Test
    fun `migrateDatabaseFile does nothing without a legacy database`() {
        assertFalse(LegacyStorageMigration.migrateDatabaseFile(context, LegacyKeys.DATABASE_NAME, NEW_DATABASE_NAME))
        assertFalse(context.getDatabasePath(NEW_DATABASE_NAME).exists())
    }

    @Test
    fun `database opens the pre-rename store and keeps queued events and configuration`() {
        createLegacyDatabaseV4(
            eventType = EventType.AsyncOperation("viewProduct"),
            transactionId = "queued-transaction",
            body = """{"product":"1"}""",
            endpointId = "legacy-endpoint",
        )

        // Room refuses main-thread queries; read the migrated store the way the SDK does, off the main thread.
        val (events, configuration) = Executors.newSingleThreadExecutor().submit<Pair<List<Event>, Configuration>> {
            val database = MaestraDatabase.getInstance(context)
            (database.eventsDao().getAll() to database.configurationDao().get()).also { database.close() }
        }.get()

        assertEquals(1, events.size)
        assertEquals("queued-transaction", events.single().transactionId)
        assertEquals("viewProduct", events.single().eventType.operation)
        assertEquals("""{"product":"1"}""", events.single().body)
        assertEquals("legacy-endpoint", configuration.endpointId)
        assertFalse(context.getDatabasePath(LegacyKeys.DATABASE_NAME).exists())
        assertTrue(context.getDatabasePath(NEW_DATABASE_NAME).exists())
    }

    @Test
    fun `migrateSharedPreferences copies entries and empties the legacy file`() {
        context.getSharedPreferences(LegacyKeys.WEBVIEW_LOCAL_STATE_FILE_NAME, Context.MODE_PRIVATE).edit()
            .putString("seen", "true")
            .putInt("count", 3)
            .commit()

        val moved = LegacyStorageMigration.migrateSharedPreferences(
            context,
            LegacyKeys.WEBVIEW_LOCAL_STATE_FILE_NAME,
            NEW_PREFERENCES_NAME
        )

        val target = context.getSharedPreferences(NEW_PREFERENCES_NAME, Context.MODE_PRIVATE)
        assertTrue(moved)
        assertEquals("true", target.getString("seen", null))
        assertEquals(3, target.getInt("count", 0))
        assertTrue(
            context.getSharedPreferences(LegacyKeys.WEBVIEW_LOCAL_STATE_FILE_NAME, Context.MODE_PRIVATE).all.isEmpty()
        )
    }

    @Test
    fun `migrateSharedPreferences does not overwrite entries already in the new file`() {
        context.getSharedPreferences(LegacyKeys.WEBVIEW_LOCAL_STATE_FILE_NAME, Context.MODE_PRIVATE).edit()
            .putString("seen", "legacy")
            .commit()
        context.getSharedPreferences(NEW_PREFERENCES_NAME, Context.MODE_PRIVATE).edit()
            .putString("seen", "current")
            .commit()

        LegacyStorageMigration.migrateSharedPreferences(context, LegacyKeys.WEBVIEW_LOCAL_STATE_FILE_NAME, NEW_PREFERENCES_NAME)

        assertEquals("current", context.getSharedPreferences(NEW_PREFERENCES_NAME, Context.MODE_PRIVATE).getString("seen", null))
    }

    @Test
    fun `migrateSharedPreferences does nothing without legacy entries`() {
        assertFalse(
            LegacyStorageMigration.migrateSharedPreferences(context, LegacyKeys.WEBVIEW_LOCAL_STATE_FILE_NAME, NEW_PREFERENCES_NAME)
        )
    }

    @Test
    fun `webview local state written before the rename is still readable`() {
        context.getSharedPreferences(LegacyKeys.WEBVIEW_LOCAL_STATE_FILE_NAME, Context.MODE_PRIVATE).edit()
            .putString("legacyKey", "legacyValue")
            .commit()
        context.getSharedPreferences("preferences", Context.MODE_PRIVATE).edit().clear().commit()
        SharedPreferencesManager.with(context)

        val state = JSONObject(WebViewLocalStateStore(context).getState("""{"data":["legacyKey"]}"""))

        assertEquals("legacyValue", state.getJSONObject("data").getString("legacyKey"))
    }

    @Test
    fun `migrateWork cancels legacy work and reschedules pending event sending`() {
        val workManager = mockWorkManager(
            backgroundStates = listOf(WorkInfo.State.ENQUEUED),
            notificationStates = listOf(WorkInfo.State.SUCCEEDED),
        )
        mockkObject(BackgroundWorkManager)
        every { BackgroundWorkManager.startOneTimeService(any()) } just runs

        val migrated = LegacyStorageMigration.migrateWork(context, HOST_APP_NAME)

        assertTrue(migrated)
        verify { workManager.cancelAllWorkByTag(LegacyKeys.BACKGROUND_WORK_TAG_PREFIX + HOST_APP_NAME) }
        verify { workManager.cancelAllWorkByTag(LegacyKeys.NOTIFICATION_WORK_TAG_PREFIX + HOST_APP_NAME) }
        verify(exactly = 1) { BackgroundWorkManager.startOneTimeService(context) }
    }

    @Test
    fun `migrateWork leaves work alone when nothing was enqueued under legacy tags`() {
        val workManager = mockWorkManager(backgroundStates = emptyList(), notificationStates = emptyList())
        mockkObject(BackgroundWorkManager)

        val migrated = LegacyStorageMigration.migrateWork(context, HOST_APP_NAME)

        assertFalse(migrated)
        verify(exactly = 0) { workManager.cancelAllWorkByTag(any()) }
        verify(exactly = 0) { BackgroundWorkManager.startOneTimeService(any()) }
    }

    private fun mockWorkManager(
        backgroundStates: List<WorkInfo.State>,
        notificationStates: List<WorkInfo.State>,
    ): WorkManager {
        val workManager = mockk<WorkManager>()
        mockkStatic(WorkManager::class)
        every { WorkManager.getInstance(any()) } returns workManager
        every { workManager.getWorkInfosByTag(LegacyKeys.BACKGROUND_WORK_TAG_PREFIX + HOST_APP_NAME) } returns
            future(backgroundStates)
        every { workManager.getWorkInfosByTag(LegacyKeys.NOTIFICATION_WORK_TAG_PREFIX + HOST_APP_NAME) } returns
            future(notificationStates)
        every { workManager.cancelAllWorkByTag(any()) } returns mockk<Operation>()
        return workManager
    }

    private fun future(states: List<WorkInfo.State>): ListenableFuture<List<WorkInfo>> = mockk {
        every { get() } returns states.map { state -> mockk<WorkInfo> { every { this@mockk.state } returns state } }
    }

    private fun createLegacyDatabaseV4(
        eventType: EventType,
        transactionId: String,
        body: String,
        endpointId: String,
    ) {
        val file = context.getDatabasePath(LegacyKeys.DATABASE_NAME).apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL(
                "CREATE TABLE `${LegacyKeys.CONFIGURATION_TABLE_NAME}` (`configurationId` INTEGER NOT NULL, " +
                    "`previousInstallationId` TEXT NOT NULL, `previousDeviceUUID` TEXT NOT NULL, " +
                    "`endpointId` TEXT NOT NULL, `domain` TEXT NOT NULL, `packageName` TEXT NOT NULL, " +
                    "`versionName` TEXT NOT NULL, `versionCode` TEXT NOT NULL, " +
                    "`subscribeCustomerIfCreated` INTEGER NOT NULL, `shouldCreateCustomer` INTEGER NOT NULL, " +
                    "`operationsDomain` TEXT, `shouldIncludeVersionCode` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`configurationId`))"
            )
            db.execSQL(
                "CREATE TABLE `${LegacyKeys.EVENTS_TABLE_NAME}` (`uid` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`eventType` TEXT NOT NULL, `transactionId` TEXT NOT NULL, `enqueueTimestamp` INTEGER NOT NULL, " +
                    "`additionalFields` TEXT, `body` TEXT)"
            )
            db.execSQL("CREATE TABLE room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            db.execSQL(
                "INSERT INTO room_master_table (id,identity_hash) VALUES(42, '$LEGACY_V4_IDENTITY_HASH')"
            )
            db.execSQL(
                "INSERT INTO `${LegacyKeys.CONFIGURATION_TABLE_NAME}` VALUES " +
                    "(0, '', '', ?, 'api.example.com', 'com.example.app', '1.0', '1', 1, 1, NULL, 1)",
                arrayOf(endpointId)
            )
            db.execSQL(
                "INSERT INTO `${LegacyKeys.EVENTS_TABLE_NAME}` " +
                    "(eventType, transactionId, enqueueTimestamp, additionalFields, body) VALUES (?, ?, 1, '', ?)",
                arrayOf(MaestraRoomConverter.eventTypeToString(eventType), transactionId, body)
            )
            db.version = 4
        }
    }

    private companion object {
        const val NEW_DATABASE_NAME = DbManager.DATABASE_NAME
        const val NEW_PREFERENCES_NAME = "migration_test_preferences"
        const val HOST_APP_NAME = "com.example.app"
        const val LEGACY_V4_IDENTITY_HASH = "820b0e84b0c763e84ecba794455b957c"
    }
}
