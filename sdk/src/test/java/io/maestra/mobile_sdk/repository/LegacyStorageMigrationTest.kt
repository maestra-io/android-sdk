package io.maestra.mobile_sdk.repository

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.core.os.bundleOf
import androidx.test.core.app.ApplicationProvider
import androidx.work.Operation
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkQuery
import io.maestra.mobile_sdk.converters.MaestraRoomConverter
import io.maestra.mobile_sdk.managers.DbManager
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
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.io.File
import java.util.concurrent.Executors

@RunWith(RobolectricTestRunner::class)
internal class LegacyStorageMigrationTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        MaestraDatabase.isTestMode = false
        listOf(LEGACY_DATABASE_NAME, NEW_DATABASE_NAME).forEach { context.deleteDatabase(it) }
        setLegacyDatabaseMetaData(null)
    }

    @After
    fun tearDown() {
        MaestraDatabase.isTestMode = false
        unmockkAll()
    }

    @Test
    fun `legacyDatabaseName reads the host app manifest`() {
        setLegacyDatabaseMetaData(" $LEGACY_DATABASE_NAME ")

        assertEquals(LEGACY_DATABASE_NAME, LegacyStorageMigration.legacyDatabaseName(context))
    }

    @Test
    fun `legacyDatabaseName is absent without the manifest key`() {
        assertNull(LegacyStorageMigration.legacyDatabaseName(context))
    }

    @Test
    fun `migrateDatabaseFile moves the legacy database with its companion files`() {
        val legacy = context.getDatabasePath(LEGACY_DATABASE_NAME).apply { parentFile?.mkdirs() }
        legacy.writeText("main")
        File(legacy.path + "-wal").writeText("wal")

        val moved = LegacyStorageMigration.migrateDatabaseFile(context, LEGACY_DATABASE_NAME, NEW_DATABASE_NAME)

        val target = context.getDatabasePath(NEW_DATABASE_NAME)
        assertTrue(moved)
        assertEquals("main", target.readText())
        assertEquals("wal", File(target.path + "-wal").readText())
        assertFalse(legacy.exists())
        assertFalse(File(legacy.path + "-wal").exists())
    }

    @Test
    fun `migrateDatabaseFile keeps an existing database under the new name`() {
        val legacy = context.getDatabasePath(LEGACY_DATABASE_NAME).apply { parentFile?.mkdirs() }
        legacy.writeText("legacy")
        context.getDatabasePath(NEW_DATABASE_NAME).writeText("current")

        val moved = LegacyStorageMigration.migrateDatabaseFile(context, LEGACY_DATABASE_NAME, NEW_DATABASE_NAME)

        assertFalse(moved)
        assertEquals("current", context.getDatabasePath(NEW_DATABASE_NAME).readText())
        assertTrue(legacy.exists())
    }

    @Test
    fun `migrateDatabaseFile does nothing without a legacy database`() {
        assertFalse(LegacyStorageMigration.migrateDatabaseFile(context, LEGACY_DATABASE_NAME, NEW_DATABASE_NAME))
        assertFalse(context.getDatabasePath(NEW_DATABASE_NAME).exists())
    }

    @Test
    fun `database opens the pre-rename store named in the manifest and keeps queued events and configuration`() {
        setLegacyDatabaseMetaData(LEGACY_DATABASE_NAME)
        createLegacyDatabaseV4(
            eventType = EventType.AsyncOperation("viewProduct"),
            transactionId = "queued-transaction",
            body = """{"product":"1"}""",
            endpointId = "legacy-endpoint",
        )

        val (events, configuration) = withDatabase { it.eventsDao().getAll() to it.configurationDao().get() }

        assertEquals(1, events.size)
        assertEquals("queued-transaction", events.single().transactionId)
        assertEquals("viewProduct", events.single().eventType.operation)
        assertEquals("""{"product":"1"}""", events.single().body)
        assertEquals("legacy-endpoint", configuration.endpointId)
        assertFalse(context.getDatabasePath(LEGACY_DATABASE_NAME).exists())
        assertTrue(context.getDatabasePath(NEW_DATABASE_NAME).exists())
    }

    @Test
    fun `database ignores a pre-rename store the manifest does not name`() {
        createLegacyDatabaseV4(
            eventType = EventType.AsyncOperation("viewProduct"),
            transactionId = "queued-transaction",
            body = """{"product":"1"}""",
            endpointId = "legacy-endpoint",
        )

        val events = withDatabase { it.eventsDao().getAll() }

        assertTrue(events.isEmpty())
        assertTrue(context.getDatabasePath(LEGACY_DATABASE_NAME).exists())
    }

    @Test
    fun `migrateWork cancels legacy work and reschedules pending event sending`() {
        val workManager = mockWorkManager(
            LEGACY_BACKGROUND_TAG,
            LEGACY_NOTIFICATION_TAG,
            CURRENT_BACKGROUND_TAG,
            "HostAppSyncWorker",
        )
        mockBackgroundWorkManager()

        val migrated = LegacyStorageMigration.migrateWork(context, HOST_APP_NAME)

        assertTrue(migrated)
        verify { workManager.cancelAllWorkByTag(LEGACY_BACKGROUND_TAG) }
        verify { workManager.cancelAllWorkByTag(LEGACY_NOTIFICATION_TAG) }
        verify(exactly = 2) { workManager.cancelAllWorkByTag(any()) }
        verify(exactly = 1) { BackgroundWorkManager.startOneTimeService(context) }
    }

    @Test
    fun `migrateWork does not reschedule event sending when only notification work was pending`() {
        val workManager = mockWorkManager(LEGACY_NOTIFICATION_TAG)
        mockBackgroundWorkManager()

        val migrated = LegacyStorageMigration.migrateWork(context, HOST_APP_NAME)

        assertTrue(migrated)
        verify(exactly = 1) { workManager.cancelAllWorkByTag(LEGACY_NOTIFICATION_TAG) }
        verify(exactly = 0) { BackgroundWorkManager.startOneTimeService(any()) }
    }

    @Test
    fun `migrateWork leaves current and host app work alone`() {
        val workManager = mockWorkManager(CURRENT_BACKGROUND_TAG, CURRENT_NOTIFICATION_TAG, "HostAppSyncWorker")
        mockBackgroundWorkManager()

        val migrated = LegacyStorageMigration.migrateWork(context, HOST_APP_NAME)

        assertFalse(migrated)
        verify(exactly = 0) { workManager.cancelAllWorkByTag(any()) }
        verify(exactly = 0) { BackgroundWorkManager.startOneTimeService(any()) }
    }

    // Room refuses main-thread queries; read the store the way the SDK does, off the main thread.
    private fun <T> withDatabase(read: (MaestraDatabase) -> T): T = Executors.newSingleThreadExecutor().submit<T> {
        val database = MaestraDatabase.getInstance(context)
        read(database).also { database.close() }
    }.get()

    private fun setLegacyDatabaseMetaData(value: String?) {
        shadowOf(context.packageManager).getInternalMutablePackageInfo(context.packageName).applicationInfo
            ?.metaData = value?.let { bundleOf(LegacyStorageMigration.LEGACY_DATABASE_NAME_META_DATA_KEY to it) }
    }

    private fun mockBackgroundWorkManager() {
        mockkObject(BackgroundWorkManager)
        every { BackgroundWorkManager.WORKER_TAG } returns CURRENT_BACKGROUND_TAG
        every { BackgroundWorkManager.NOTIFICATION_WORKER_TAG } returns CURRENT_NOTIFICATION_TAG
        every { BackgroundWorkManager.startOneTimeService(any()) } just runs
    }

    private fun mockWorkManager(vararg unfinishedWorkTags: String): WorkManager {
        val workManager = mockk<WorkManager>()
        mockkStatic(WorkManager::class)
        every { WorkManager.getInstance(any()) } returns workManager
        val workInfos = unfinishedWorkTags.map { tag -> mockk<WorkInfo> { every { tags } returns setOf(tag) } }
        every { workManager.getWorkInfos(any<WorkQuery>()) } returns mockk<ListenableFuture<List<WorkInfo>>> {
            every { get() } returns workInfos
        }
        every { workManager.cancelAllWorkByTag(any()) } returns mockk<Operation>()
        return workManager
    }

    private fun createLegacyDatabaseV4(
        eventType: EventType,
        transactionId: String,
        body: String,
        endpointId: String,
    ) {
        val file = context.getDatabasePath(LEGACY_DATABASE_NAME).apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL(
                "CREATE TABLE `${LEGACY_CONFIGURATION_TABLE_NAME}` (`configurationId` INTEGER NOT NULL, " +
                    "`previousInstallationId` TEXT NOT NULL, `previousDeviceUUID` TEXT NOT NULL, " +
                    "`endpointId` TEXT NOT NULL, `domain` TEXT NOT NULL, `packageName` TEXT NOT NULL, " +
                    "`versionName` TEXT NOT NULL, `versionCode` TEXT NOT NULL, " +
                    "`subscribeCustomerIfCreated` INTEGER NOT NULL, `shouldCreateCustomer` INTEGER NOT NULL, " +
                    "`operationsDomain` TEXT, `shouldIncludeVersionCode` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`configurationId`))"
            )
            db.execSQL(
                "CREATE TABLE `${LEGACY_EVENTS_TABLE_NAME}` (`uid` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`eventType` TEXT NOT NULL, `transactionId` TEXT NOT NULL, `enqueueTimestamp` INTEGER NOT NULL, " +
                    "`additionalFields` TEXT, `body` TEXT)"
            )
            db.execSQL("CREATE TABLE room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            db.execSQL(
                "INSERT INTO room_master_table (id,identity_hash) VALUES(42, '$LEGACY_V4_IDENTITY_HASH')"
            )
            db.execSQL(
                "INSERT INTO `${LEGACY_CONFIGURATION_TABLE_NAME}` VALUES " +
                    "(0, '', '', ?, 'api.example.com', 'com.example.app', '1.0', '1', 1, 1, NULL, 1)",
                arrayOf(endpointId)
            )
            db.execSQL(
                "INSERT INTO `${LEGACY_EVENTS_TABLE_NAME}` " +
                    "(eventType, transactionId, enqueueTimestamp, additionalFields, body) VALUES (?, ?, 1, '', ?)",
                arrayOf(MaestraRoomConverter.eventTypeToString(eventType), transactionId, body)
            )
            db.version = 4
        }
    }

    private companion object {
        const val NEW_DATABASE_NAME = DbManager.DATABASE_NAME
        const val HOST_APP_NAME = "com.example.app"
        const val LEGACY_DATABASE_NAME = "legacy_db"
        const val LEGACY_EVENTS_TABLE_NAME = "legacy_events_table"
        const val LEGACY_CONFIGURATION_TABLE_NAME = "legacy_configuration_table"
        const val LEGACY_BACKGROUND_TAG = "LegacyBackgroundWorkManager-$HOST_APP_NAME"
        const val LEGACY_NOTIFICATION_TAG = "LegacyNotificationWorkManager-$HOST_APP_NAME"
        const val CURRENT_BACKGROUND_TAG = "MaestraBackgroundWorkManager-$HOST_APP_NAME"
        const val CURRENT_NOTIFICATION_TAG = "MaestraNotificationWorkManager-$HOST_APP_NAME"
        const val LEGACY_V4_IDENTITY_HASH = "820b0e84b0c763e84ecba794455b957c"
    }
}
