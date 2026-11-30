package io.maestra.mobile_sdk.inapp.presentation.view

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import io.maestra.mobile_sdk.repository.LegacyKeys
import io.maestra.mobile_sdk.repository.LegacyStorageMigration
import io.maestra.mobile_sdk.repository.MaestraPreferences
import org.json.JSONArray
import org.json.JSONObject

internal class WebViewLocalStateStore(
    context: Context
) {
    companion object {
        private const val LOCAL_STATE_FILE_NAME: String = "maestra_webview_local_state"
        private const val FIELD_DATA: String = "data"
        private const val FIELD_VERSION: String = "version"
    }

    private val localStatePreferences: SharedPreferences = run {
        LegacyStorageMigration.migrateSharedPreferences(
            context,
            LegacyKeys.WEBVIEW_LOCAL_STATE_FILE_NAME,
            LOCAL_STATE_FILE_NAME
        )
        context.getSharedPreferences(LOCAL_STATE_FILE_NAME, Context.MODE_PRIVATE)
    }

    fun getState(payload: String): String {
        val requestedKeys: JSONArray = readBridgePayload { JSONObject(payload).optJSONArray(FIELD_DATA) } ?: JSONArray()
        val keys: List<String> = (0..<requestedKeys.length()).map { i -> requestedKeys.getString(i) }
        val savedData: Map<String, String?> = localStatePreferences.all.mapValues { it.value?.toString() }

        return buildResponse(
            data = savedData
                .takeIf { keys.isEmpty() }
                ?: keys.associateWith { key -> savedData[key] }
        )
    }

    fun setState(payload: String): String {
        val jsonData: JSONObject = readBridgePayload { JSONObject(payload).getJSONObject(FIELD_DATA) }
        val dataToSet = jsonData.toMap()

        localStatePreferences.edit {
            dataToSet.forEach { (key, value) ->
                value?.let { putString(key, value) }
                    ?: remove(key)
            }
        }

        return buildResponse(data = dataToSet)
    }

    fun initState(payload: String): String {
        val version: Int = readBridgePayload { JSONObject(payload).getInt(FIELD_VERSION) }
        if (version <= 0) throw BridgeRefusalException(BridgeErrorCode.INVALID_PAYLOAD, "Version must be greater than 0")

        MaestraPreferences.localStateVersion = version

        return setState(payload = payload)
    }

    private fun JSONObject.toMap(): Map<String, String?> {
        return buildMap(capacity = this.length()) {
            keys().forEach { key ->
                val value: Any? = opt(key)
                put(key, if (value == null || value == JSONObject.NULL) null else value.toString())
            }
        }
    }

    private fun buildResponse(data: Map<String, String?>): String {
        val responseObject: JSONObject = JSONObject()
            .put(FIELD_DATA, JSONObject(data))
            .put(FIELD_VERSION, MaestraPreferences.localStateVersion)
        return responseObject.toString()
    }
}
