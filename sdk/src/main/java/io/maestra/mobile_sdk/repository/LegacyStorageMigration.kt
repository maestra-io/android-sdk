package io.maestra.mobile_sdk.repository

import android.content.Context
import android.content.pm.PackageManager
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkQuery
import io.maestra.mobile_sdk.Maestra
import io.maestra.mobile_sdk.getApplicationInfoCompat
import io.maestra.mobile_sdk.logger.maestraLogI
import io.maestra.mobile_sdk.services.BackgroundWorkManager
import io.maestra.mobile_sdk.utils.loggingRunCatching
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

/**
 * One-time move of the on-device state an app kept under the storage names of the SDK it used
 * before the rename, so that an in-place upgrade keeps queued events and the stored configuration.
 *
 * The SDK knows none of those names: the host app opts in by declaring the old database file name
 * in its manifest ([LEGACY_DATABASE_NAME_META_DATA_KEY]). Without it nothing legacy is looked up.
 */
internal object LegacyStorageMigration {

    /** `<meta-data>` of the host app's `<application>` holding the database file name used before the rename. */
    const val LEGACY_DATABASE_NAME_META_DATA_KEY: String = "io.maestra.sdk.LEGACY_DATABASE_NAME"

    // The pre-rename SDK named its tables and work tags "<brand>_events_table", "<brand>BackgroundWorkManager-<app>"
    // and so on: only the brand part differs from the current names, so these suffixes identify them.
    const val EVENTS_TABLE_SUFFIX: String = "_events_table"
    const val CONFIGURATION_TABLE_SUFFIX: String = "_configuration_table"
    private const val BACKGROUND_WORK_TAG_SUFFIX = "BackgroundWorkManager-"
    private const val NOTIFICATION_WORK_TAG_SUFFIX = "NotificationWorkManager-"

    // Companion files first: the main file is moved last, so an interrupted move leaves the legacy
    // database usable by the next attempt.
    private val DATABASE_FILE_SUFFIXES = listOf("-journal", "-wal", "-shm", "")

    /**
     * Moves the database named in the host app's manifest to [newName]; on the launch that moved it,
     * also retires the WorkManager work enqueued by the pre-rename SDK (see [migrateWork]).
     */
    fun migrateDatabase(context: Context, newName: String) {
        val legacyName = legacyDatabaseName(context) ?: return
        if (migrateDatabaseFile(context, legacyName, newName)) {
            Maestra.maestraScope.launch(Dispatchers.IO) {
                migrateWork(context, MaestraPreferences.hostAppName)
            }
        }
    }

    fun legacyDatabaseName(context: Context): String? = loggingRunCatching(defaultValue = null) {
        context.packageManager.getApplicationInfoCompat(context, PackageManager.GET_META_DATA).metaData
            ?.getString(LEGACY_DATABASE_NAME_META_DATA_KEY)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }

    /**
     * Renames the database file (with its journal/WAL companions) from [legacyName] to [newName]
     * unless a database under [newName] already exists. Must run before Room opens [newName].
     */
    fun migrateDatabaseFile(context: Context, legacyName: String, newName: String): Boolean =
        loggingRunCatching(defaultValue = false) {
            if (legacyName == newName) return@loggingRunCatching false
            val legacy = context.getDatabasePath(legacyName)
            val target = context.getDatabasePath(newName)
            if (!legacy.exists() || target.exists()) return@loggingRunCatching false
            DATABASE_FILE_SUFFIXES.forEach { suffix ->
                val from = File(legacy.path + suffix)
                if (from.exists()) {
                    check(from.renameTo(File(target.path + suffix))) { "Cannot move database file ${from.name}" }
                }
            }
            maestraLogI("Moved database $legacyName to $newName")
            true
        }

    /**
     * Name of the pre-rename table ending with [suffix] in a database still on the pre-rename schema
     * (Room versions 1–4). Only the SDK writes to its database file, so exactly one such table exists;
     * anything else is a corrupt store and fails the migration, as a missing table always did.
     */
    fun legacyTableName(db: SupportSQLiteDatabase, suffix: String, currentName: String): String {
        val tables = db.query("SELECT name FROM sqlite_master WHERE type = 'table'").use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
        }
        return tables.singleOrNull { it.endsWith(suffix) && it != currentName }
            ?: error("Expected one pre-rename table ending with $suffix, found tables $tables")
    }

    /**
     * Cancels unfinished WorkManager work tagged by the pre-rename SDK (its worker classes no longer
     * exist, so it can only fail) and, if event sending was still pending, schedules it again under
     * the current name. Queued events themselves stay in the database.
     */
    fun migrateWork(context: Context, hostAppName: String): Boolean = loggingRunCatching(defaultValue = false) {
        val workManager = WorkManager.getInstance(context)
        val unfinished = WorkQuery.Builder
            .fromStates(listOf(WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING, WorkInfo.State.BLOCKED))
            .build()
        val tags = workManager.getWorkInfos(unfinished).get().flatMap { it.tags }.toSet()
        val eventTags = tags.filter { isLegacyTag(it, BACKGROUND_WORK_TAG_SUFFIX + hostAppName, BackgroundWorkManager.WORKER_TAG) }
        val notificationTags = tags.filter {
            isLegacyTag(it, NOTIFICATION_WORK_TAG_SUFFIX + hostAppName, BackgroundWorkManager.NOTIFICATION_WORKER_TAG)
        }
        if (eventTags.isEmpty() && notificationTags.isEmpty()) return@loggingRunCatching false
        (eventTags + notificationTags).forEach { workManager.cancelAllWorkByTag(it) }
        val hadPendingEventWork = eventTags.isNotEmpty()
        if (hadPendingEventWork) BackgroundWorkManager.startOneTimeService(context)
        maestraLogI("Cancelled work enqueued under pre-rename tags, rescheduled event sending: $hadPendingEventWork")
        true
    }

    private fun isLegacyTag(tag: String, suffix: String, currentTag: String): Boolean =
        tag != currentTag && tag.endsWith(suffix)
}
