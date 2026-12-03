package io.maestra.mobile_sdk.models

import io.maestra.mobile_sdk.maskAfter
import io.maestra.mobile_sdk.models.TrackingId.Companion.VISIBLE_PREFIX_LENGTH
import com.google.gson.JsonParser
import com.google.gson.annotations.SerializedName

internal data class TrackingId(
    @SerializedName("type") val type: String,
    @SerializedName("value") val value: String,
) {
    companion object {
        const val FIELD_IDS = "ids"
        const val FIELD_VALUE = "value"
        const val VISIBLE_PREFIX_LENGTH = 8
    }
}

internal fun String.withMaskedTrackingIds(): String = runCatching {
    val json = JsonParser.parseString(this).asJsonObject
    val ids = json.getAsJsonArray(TrackingId.FIELD_IDS) ?: return this
    ids.forEach { id ->
        val entry = id.asJsonObject
        entry.get(TrackingId.FIELD_VALUE)?.asString?.let { value ->
            entry.addProperty(TrackingId.FIELD_VALUE, value.maskAfter(VISIBLE_PREFIX_LENGTH))
        }
    }
    json.toString()
}.getOrDefault(this)
