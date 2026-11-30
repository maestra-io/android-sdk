package io.maestra.mobile_sdk.inapp.domain.interfaces.managers

import io.maestra.mobile_sdk.inapp.domain.models.InApp

internal interface InAppFrequencyManager {

    fun filterInAppsFrequency(inApps: List<InApp>): List<InApp>
}

internal fun InAppFrequencyManager.isAllowedByFrequency(inApp: InApp): Boolean =
    filterInAppsFrequency(listOf(inApp)).isNotEmpty()
