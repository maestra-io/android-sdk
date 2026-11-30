package io.maestra.mobile_sdk.managers

import io.maestra.mobile_sdk.models.operation.response.InAppConfigResponse

internal interface InappSettingsManager {
    fun applySettings(config: InAppConfigResponse)
}
