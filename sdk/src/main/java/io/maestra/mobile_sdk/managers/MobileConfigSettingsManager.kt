package io.maestra.mobile_sdk.managers

import io.maestra.mobile_sdk.models.operation.response.InAppConfigResponse

internal interface MobileConfigSettingsManager {
    fun saveSessionTime(config: InAppConfigResponse)

    suspend fun checkPushTokenKeepalive(config: InAppConfigResponse)
}
