package io.maestra.mobile_sdk.repository

import android.content.Context
import android.content.SharedPreferences
import androidx.work.WorkManager
import io.maestra.mobile_sdk.Maestra
import io.maestra.mobile_sdk.logger.maestraLogI
import io.maestra.mobile_sdk.services.BackgroundWorkManager
import io.maestra.mobile_sdk.utils.loggingRunCatching
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

/**
 * One-time moves of on-device state from the storage names used before the rename
 * ([LegacyKeys]) to the current ones, so that an in-place SDK upgrade keeps queued events,
 * the stored configuration and the in-app WebView state.
 */
internal object LegacyStorageMigration {

    // Companion files first: the main file is moved last, so an interrupted move leaves the legacy
    // database usable by the next attempt.
    private val DATABASE_FILE_SUFFIXES = listOf("-journal", "-wal", "-shm", "")

    /**
     * Moves the pre-rename database to [newName]; on the launch that moved it, also retires the
     * WorkManager work enqueued under the pre-rename names (see [migrateWork]).
     */
    fun migrateDatabase(context: Context, legacyName: String, newName: String) {
        if (migrateDatabaseFile(context, legacyName, newName)) {
            Maestra.maestraScope.launch(Dispatchers.IO) {
                migrateWork(context, MaestraPreferences.hostAppName)
            }
        }
    }

    /**
     * Renames the database file (with its journal/WAL companions) from [legacyName] to [newName]
     * unless a database under [newName] already exists. Must run before Room opens [newName].
     */
    fun migrateDatabaseFile(context: Context, legacyName: String, newName: String): Boolean =
        loggingRunCatching(defaultValue = false) {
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
     * Copies every entry of the [legacyName] preferences file into [newName] (entries already
     * present there win) and empties the legacy file.
     */
    fun migrateSharedPreferences(context: Context, legacyName: String, newName: String): Boolean =
        loggingRunCatching(defaultValue = false) {
            val legacy = context.getSharedPreferences(legacyName, Context.MODE_PRIVATE)
            val entries = legacy.all
            if (entries.isEmpty()) return@loggingRunCatching false
            val target = context.getSharedPreferences(newName, Context.MODE_PRIVATE)
            val editor = target.edit()
            entries.forEach { (key, value) ->
                if (!target.contains(key)) editor.putValue(key, value)
            }
            check(editor.commit()) { "Cannot write preferences $newName" }
            legacy.edit().clear().commit()
            maestraLogI("Moved ${entries.size} entries from preferences $legacyName to $newName")
            true
        }

    /**
     * Cancels WorkManager work enqueued under the pre-rename tags (its worker classes no longer
     * exist, so it can only fail) and, if event sending was still pending, schedules it again
     * under the current name. Queued events themselves stay in the database.
     */
    fun migrateWork(context: Context, hostAppName: String): Boolean = loggingRunCatching(defaultValue = false) {
        val workManager = WorkManager.getInstance(context)
        val backgroundTag = LegacyKeys.BACKGROUND_WORK_TAG_PREFIX + hostAppName
        val notificationTag = LegacyKeys.NOTIFICATION_WORK_TAG_PREFIX + hostAppName
        val hadPendingEventWork = workManager.getWorkInfosByTag(backgroundTag).get().any { !it.state.isFinished }
        val hadPendingNotificationWork = workManager.getWorkInfosByTag(notificationTag).get().any { !it.state.isFinished }
        if (!hadPendingEventWork && !hadPendingNotificationWork) return@loggingRunCatching false
        workManager.cancelAllWorkByTag(backgroundTag)
        workManager.cancelAllWorkByTag(notificationTag)
        if (hadPendingEventWork) BackgroundWorkManager.startOneTimeService(context)
        maestraLogI("Cancelled work enqueued under legacy tags, rescheduled event sending: $hadPendingEventWork")
        true
    }

    @Suppress("UNCHECKED_CAST")
    private fun SharedPreferences.Editor.putValue(key: String, value: Any?) {
        when (value) {
            is String -> putString(key, value)
            is Int -> putInt(key, value)
            is Long -> putLong(key, value)
            is Float -> putFloat(key, value)
            is Boolean -> putBoolean(key, value)
            is Set<*> -> putStringSet(key, value as Set<String>)
        }
    }
}
