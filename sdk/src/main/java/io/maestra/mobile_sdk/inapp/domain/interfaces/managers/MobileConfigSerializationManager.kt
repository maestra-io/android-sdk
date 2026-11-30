package io.maestra.mobile_sdk.inapp.domain.interfaces.managers

import io.maestra.mobile_sdk.models.TreeTargetingDto
import io.maestra.mobile_sdk.models.operation.response.DisplayConditionsDto
import io.maestra.mobile_sdk.models.operation.response.FormDto
import io.maestra.mobile_sdk.models.operation.response.FrequencyDto
import io.maestra.mobile_sdk.models.operation.response.InAppConfigResponseBlank
import com.google.gson.JsonElement
import com.google.gson.JsonObject

internal interface MobileConfigSerializationManager {

    fun deserializeToFrequencyDto(frequency: JsonElement?, inAppId: String): FrequencyDto?

    fun deserializeToConfigDtoBlank(inAppConfig: String): InAppConfigResponseBlank?

    fun deserializeToInAppFormDto(inAppForm: JsonObject?, inAppId: String): FormDto?

    fun deserializeToInAppTargetingDto(inAppTreeTargeting: JsonObject?, inAppId: String): TreeTargetingDto?

    fun deserializeToDisplayConditionsDto(displayConditions: JsonElement?, inAppId: String): DisplayConditionsDto?
}
