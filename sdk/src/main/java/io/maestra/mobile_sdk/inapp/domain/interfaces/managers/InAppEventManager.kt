package io.maestra.mobile_sdk.inapp.domain.interfaces.managers

import io.maestra.mobile_sdk.models.InAppEventType

internal interface InAppEventManager {

    fun isValidInAppEvent(event: InAppEventType): Boolean
}
