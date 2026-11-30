package io.maestra.mobile_sdk.managers

import io.maestra.mobile_sdk.Maestra.logI
import io.maestra.mobile_sdk.inapp.data.managers.SessionStorageManager
import io.maestra.mobile_sdk.inapp.domain.models.InAppShowLimitsSettings
import io.maestra.mobile_sdk.models.operation.response.InAppConfigResponse

internal class InappSettingsManagerImpl(val sessionStorageManager: SessionStorageManager) : InappSettingsManager {
    override fun applySettings(config: InAppConfigResponse) {
        logI("""
            Settings for inapp from config:
            maxInappsPerSession = ${config.settings?.inapp?.maxInappsPerSession}
            maxInappsPerDay = ${config.settings?.inapp?.maxInappsPerDay}
            minIntervalBetweenShows = ${config.settings?.inapp?.minIntervalBetweenShows?.interval} ms
        """.trimIndent())

        sessionStorageManager.state.inAppShowLimitsSettings = InAppShowLimitsSettings(
            maxInappsPerSession = config.settings?.inapp?.maxInappsPerSession,
            maxInappsPerDay = config.settings?.inapp?.maxInappsPerDay,
            minIntervalBetweenShows = config.settings?.inapp?.minIntervalBetweenShows
        )
    }
}
