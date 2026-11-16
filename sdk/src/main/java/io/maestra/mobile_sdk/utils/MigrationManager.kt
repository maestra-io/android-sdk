package io.maestra.mobile_sdk.utils

import android.content.Context
import io.maestra.mobile_sdk.InitializeLock
import io.maestra.mobile_sdk.Maestra
import io.maestra.mobile_sdk.di.maestraInject
import io.maestra.mobile_sdk.fromJsonTyped
import io.maestra.mobile_sdk.logger.MaestraLog
import io.maestra.mobile_sdk.logger.maestraLogI
import io.maestra.mobile_sdk.managers.SharedPreferencesManager
import io.maestra.mobile_sdk.models.convertToIso8601String
import io.maestra.mobile_sdk.models.toTimestamp
import io.maestra.mobile_sdk.pushes.PrefPushToken
import io.maestra.mobile_sdk.repository.MaestraPreferences
import io.maestra.mobile_sdk.toJsonTyped
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal class MigrationManager(val context: Context) : MaestraLog {

    @Volatile
    private var isMigrating = false

    private val gson by maestraInject { gson }
    private val timeProvider by maestraInject { timeProvider }

    suspend fun migrateAll() {
        if (isMigrating) return
        maestraLogI("Check migrations needed")

        if (MaestraPreferences.isFirstInitialize) {
            MaestraPreferences.versionCode = Constants.SDK_VERSION_CODE
        }

        isMigrating = true
        listOf(
            version290(),
            version2120(),
            version2140(),
            version2150()
        ).filter { it.isNeeded }
            .onEach { migration ->
                val job = Maestra.maestraScope.launch {
                    if (migration.isNeeded) {
                        logI("Run migration '${migration.description}'")
                        migration.run()
                    }
                }
                job.join()
            }.also {
                if (MaestraPreferences.versionCode != Constants.SDK_VERSION_CODE) {
                    logE("Migrations failed, reset memory")
                    MaestraPreferences.softReset()
                    MaestraPreferences.versionCode = Constants.SDK_VERSION_CODE
                }
            }

        InitializeLock.complete(InitializeLock.State.MIGRATION)
    }

    private interface Migration {
        val description: String
        val isNeeded: Boolean

        suspend fun run()
    }

    private fun version290() = object : Migration {
        override val description: String
            get() = "Replaces set of shown inapps to map of inapp metadata"
        override val isNeeded: Boolean
            get() = MaestraPreferences.shownInAppIds != ""

        override suspend fun run() {
            val oldShownInApps = LoggingExceptionHandler.runCatching<Set<String>>(HashSet()) {
                gson.fromJson(
                    MaestraPreferences.shownInAppIds,
                    object : TypeToken<HashSet<String>>() {}.type
                ) ?: emptySet()
            }
            val newShownInApps = oldShownInApps.associateWith {
                0L
            }
            val newMapString = LoggingExceptionHandler.runCatching("") {
                gson.toJson(newShownInApps, object : TypeToken<HashMap<String, Long>>() {}.type)
            }
            MaestraPreferences.shownInApps = newMapString
            MaestraPreferences.shownInAppIds = ""
        }
    }

    private fun version2120() = object : Migration {
        val VERSION_CODE = 2

        override val description: String
            get() = "Changes the push token save format to multiple tokens with providers."
        override val isNeeded: Boolean
            get() = (MaestraPreferences.versionCode ?: 0) < VERSION_CODE

        override suspend fun run() {
            val provider = SharedPreferencesManager.getString("key_notification_provider")
            val token = SharedPreferencesManager.getString("key_firebase_token")
            val updateDate = SharedPreferencesManager.getString("key_firebase_token_save_date")

            SharedPreferencesManager.remove("key_notification_provider")
            SharedPreferencesManager.remove("key_firebase_token")
            SharedPreferencesManager.remove("key_firebase_token_save_date")
            val savedTokens = MaestraPreferences.pushTokens
            if (token != null && provider != null && savedTokens.isEmpty()) {
                val timestamp: Long? = updateDate?.let {
                    SimpleDateFormat("EEE MMM dd HH:mm:ss zzz yyyy", Locale.ENGLISH).parse(it)?.time
                }
                MaestraPreferences.pushTokens = mapOf(provider to PrefPushToken(token, timestamp ?: Date().time))
            }

            MaestraPreferences.versionCode = VERSION_CODE
        }
    }

    private fun version2140() = object : Migration {
        val VERSION_CODE = 3

        override val description: String
            get() = "Changes the format of shown in-app messages from Map<String, Long> to Map<String, List<Long>>"
        override val isNeeded: Boolean
            get() = (MaestraPreferences.versionCode ?: 0) < VERSION_CODE

        override suspend fun run() {
            val oldShownInApps = loggingRunCatching(emptyMap()) {
                gson.fromJsonTyped<Map<String, Long>>(
                    MaestraPreferences.shownInApps
                ) ?: emptyMap()
            }

            val newShownInApps = oldShownInApps.mapValues { (_, timestamp) ->
                listOf(timestamp)
            }

            val newMapString = loggingRunCatching("") {
                gson.toJsonTyped<Map<String, List<Long>>>(newShownInApps)
            }

            MaestraPreferences.shownInApps = newMapString
            SharedPreferencesManager.remove("SHOWN_IDS")
            MaestraPreferences.versionCode = VERSION_CODE
        }
    }

    private fun version2150() = object : Migration {
        val VERSION_CODE = 4

        override val description: String
            get() = "Stores the first SDK initialization time"
        override val isNeeded: Boolean
            get() = (MaestraPreferences.versionCode ?: 0) < VERSION_CODE

        override suspend fun run() {
            if (MaestraPreferences.firstInitializationTime == null) {
                val firstInitTimestamp = MaestraPreferences.pushTokens.values
                    .map { token -> token.updateDate }
                    .filter { timestamp -> timestamp > 0L }
                    .minOrNull()
                    ?: timeProvider.currentTimestamp().ms
                MaestraPreferences.firstInitializationTime =
                    firstInitTimestamp
                        .toTimestamp()
                        .convertToIso8601String()
            }
            MaestraPreferences.versionCode = VERSION_CODE
        }
    }
}
