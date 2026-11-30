package io.maestra.mobile_sdk.managers

import android.content.Context
import androidx.annotation.VisibleForTesting
import io.maestra.mobile_sdk.inapp.data.managers.SessionStorageManager
import io.maestra.mobile_sdk.logger.maestraLogI
import io.maestra.mobile_sdk.models.UpdateData
import io.maestra.mobile_sdk.models.operation.response.InAppConfigResponse
import io.maestra.mobile_sdk.models.toTokenData
import io.maestra.mobile_sdk.pushes.PushNotificationManager
import io.maestra.mobile_sdk.repository.MaestraPreferences
import io.maestra.mobile_sdk.utils.TimeProvider
import io.maestra.mobile_sdk.utils.loggingRunCatchingSuspending
import java.util.Date
import kotlin.time.Duration.Companion.milliseconds

internal class MobileConfigSettingsManagerImpl(
    private val appContext: Context,
    private val sessionStorageManager: SessionStorageManager,
    private val timeProvider: TimeProvider,
    private val trackingIdsResolver: TrackingIdsResolver,
) : MobileConfigSettingsManager {

    override fun saveSessionTime(config: InAppConfigResponse) {
        config.settings?.slidingExpiration?.config?.interval
            ?.takeIf { it > 0 }
            ?.let { sessionTime ->
                sessionStorageManager.state.sessionTime = sessionTime.milliseconds
                maestraLogI("Session time set to ${sessionStorageManager.state.sessionTime.inWholeMilliseconds} ms")
            } ?: maestraLogI("SessionTime is not set")
    }

    override suspend fun checkPushTokenKeepalive(config: InAppConfigResponse): Unit = loggingRunCatchingSuspending {
        config.settings?.slidingExpiration?.pushTokenKeepalive?.interval
            ?.takeIf { it > 0 }
            ?.let { pushTokenKeepalive ->
                val lastInfoUpdateTime = MaestraPreferences.lastInfoUpdateTime
                val currentTime = timeProvider.currentTimeMillis()

                if (lastInfoUpdateTime == null) {
                    maestraLogI("LastInfoUpdateTime is not set")
                } else if (lastInfoUpdateTime + pushTokenKeepalive > currentTime) {
                    maestraLogI(
                        "Next ApplicationKeepalive = ${Date(lastInfoUpdateTime + pushTokenKeepalive)}, " +
                            "lastInfoUpdateTime = ${Date(lastInfoUpdateTime)}, " +
                            "pushTokenKeepalive = ${pushTokenKeepalive.milliseconds}"
                    )
                    return@loggingRunCatchingSuspending
                }

                sendAppKeepalive(pushTokenKeepalive)
            } ?: maestraLogI("PushTokenKeepalive is not set")
    }

    @VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
    internal suspend fun sendAppKeepalive(pushTokenKeepalive: Long) {
        val pushTokens = MaestraPreferences.pushTokens
        val savedPushTokens = pushTokens.mapValues { it.value.token }
        val isNotificationEnabled = PushNotificationManager.isNotificationsEnabled(appContext)
        val infoUpdatedVersion = MaestraPreferences.infoUpdatedVersion

        val trackingIds = trackingIdsResolver.resolve(appContext)
        val updateData = UpdateData(
            isNotificationsEnabled = isNotificationEnabled,
            instanceId = MaestraPreferences.instanceId,
            version = infoUpdatedVersion,
            tokens = savedPushTokens.toTokenData(),
            trackingIds = trackingIds,
        )
        MaestraEventManager.appKeepalive(appContext, updateData)
        trackingIdsResolver.markSent(trackingIds)

        MaestraPreferences.isNotificationEnabled = isNotificationEnabled

        val nextSendTime = Date(timeProvider.currentTimeMillis() + pushTokenKeepalive)
        maestraLogI(
            "Send ApplicationKeepalive: " +
                "next ApplicationKeepalive = $nextSendTime, " +
                "current pushTokenKeepalive = ${pushTokenKeepalive.milliseconds}"
        )
    }
}
