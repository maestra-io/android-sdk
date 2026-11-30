package io.maestra.mobile_sdk.inapp.data.validators

import io.maestra.mobile_sdk.inapp.domain.models.InAppTtlData
import io.maestra.mobile_sdk.logger.maestraLogI
import io.maestra.mobile_sdk.parseTimeSpanToMillis
import io.maestra.mobile_sdk.repository.MaestraPreferences
import io.maestra.mobile_sdk.utils.LoggingExceptionHandler
import java.util.Date

internal class InAppConfigTtlValidator : Validator<InAppTtlData> {
    override fun isValid(item: InAppTtlData): Boolean {
        if (!item.shouldCheckInAppTtl) {
            maestraLogI("Config was received from backend. Skip checking TTL")
            return true
        }

        return if (isConfigValid(ttl = item.ttl?.inApps)) {
            maestraLogI("Ttl has not expired or ttl config is empty. Use inapps from cached config")
            true
        } else {
            maestraLogI("In-Apps ttl was expired. Clean inApps list")
            false
        }
    }

    private fun isConfigValid(ttl: String?): Boolean {
        return LoggingExceptionHandler.runCatching(true) {
            ttl?.let {
                val configUpdatedTime = MaestraPreferences.inAppConfigUpdatedTime.toULong()
                val currentTime = System.currentTimeMillis().toULong()
                val ttlTime = ttl.parseTimeSpanToMillis().toULong()
                val safeTtlTime = minOf(Long.MAX_VALUE.toULong(), configUpdatedTime + ttlTime)
                maestraLogI("Check In-Apps ttl. Current time $currentTime , config updated time $configUpdatedTime , ttl settings $ttlTime")
                maestraLogI("Cached config valid to ${Date(safeTtlTime.toLong())}")
                val result = currentTime <= configUpdatedTime + ttlTime
                maestraLogI("Cached config is active $result")
                result
            } ?: run {
                maestraLogI("In-Apps ttl settings is empty")
                true
            }
        }
    }
}
