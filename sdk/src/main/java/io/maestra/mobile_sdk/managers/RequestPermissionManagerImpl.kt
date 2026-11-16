package io.maestra.mobile_sdk.managers

import io.maestra.mobile_sdk.repository.MaestraPreferences

internal class RequestPermissionManagerImpl : RequestPermissionManager {
    override fun increaseRequestCounter() {
        MaestraPreferences.requestPermissionCount += 1
    }

    override fun decreaseRequestCounter() {
        val currentRequestCount = MaestraPreferences.requestPermissionCount
        if (currentRequestCount > 0) {
            MaestraPreferences.requestPermissionCount -= 1
        }
    }

    override fun getRequestCount(): Int = MaestraPreferences.requestPermissionCount
}
