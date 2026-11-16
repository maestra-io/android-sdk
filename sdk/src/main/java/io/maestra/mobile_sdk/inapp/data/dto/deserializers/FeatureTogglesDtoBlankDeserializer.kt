package io.maestra.mobile_sdk.inapp.data.dto.deserializers

import io.maestra.mobile_sdk.logger.maestraLogW
import io.maestra.mobile_sdk.models.operation.response.SettingsDtoBlank
import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import java.lang.reflect.Type

private typealias FeatureTogglesDtoBlank = SettingsDtoBlank.FeatureTogglesDtoBlank

internal class FeatureTogglesDtoBlankDeserializer : JsonDeserializer<FeatureTogglesDtoBlank> {
    override fun deserialize(
        json: JsonElement,
        typeOfT: Type,
        context: JsonDeserializationContext
    ): FeatureTogglesDtoBlank {
        val jsonObject = json.asJsonObject
        val result = mutableMapOf<String, Boolean?>()
        jsonObject.entrySet().forEach { (key, value) ->
            val booleanValue = when {
                value?.isJsonPrimitive == true && value.asJsonPrimitive.isBoolean ->
                    value.asJsonPrimitive.asBoolean
                else -> {
                    maestraLogW("Feature toggle value is not boolean. key=$key, value=$value")
                    null
                }
            }

            result[key] = booleanValue
        }
        return FeatureTogglesDtoBlank(toggles = result)
    }
}
