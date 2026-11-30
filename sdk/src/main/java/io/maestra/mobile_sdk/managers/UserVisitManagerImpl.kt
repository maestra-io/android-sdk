package io.maestra.mobile_sdk.managers

import io.maestra.mobile_sdk.logger.maestraLogI
import io.maestra.mobile_sdk.repository.MaestraPreferences

internal class UserVisitManagerImpl : UserVisitManager {
    override fun saveUserVisit() {
        var userVisitCount = MaestraPreferences.userVisitCount
        when {
            userVisitCount > 0 -> {
                MaestraPreferences.userVisitCount = userVisitCount + 1
            }
            !MaestraPreferences.isFirstInitialize -> {
                MaestraPreferences.userVisitCount = ++userVisitCount + 1
            }
            else -> {
                MaestraPreferences.userVisitCount = userVisitCount + 1
            }
        }
        maestraLogI("Previous user visit count is $userVisitCount. New user visit count after increment is ${MaestraPreferences.userVisitCount}")
    }
}
