package io.maestra.mobile_sdk.inapp.domain.interfaces.managers

import io.maestra.mobile_sdk.models.operation.response.InAppConfigResponse

internal interface FeatureToggleManager {

    fun applyToggles(config: InAppConfigResponse?)

    fun isEnabled(key: String): Boolean
}
