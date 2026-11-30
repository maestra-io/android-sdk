package io.maestra.mobile_sdk.inapp.domain

import io.maestra.mobile_sdk.inapp.domain.interfaces.managers.InAppEventManager
import io.maestra.mobile_sdk.managers.MaestraEventManager
import io.maestra.mobile_sdk.models.EventType
import io.maestra.mobile_sdk.models.InAppEventType

internal class InAppEventManagerImpl : InAppEventManager {

    override fun isValidInAppEvent(event: InAppEventType): Boolean {
        val isAppStartUp = event is InAppEventType.AppStartup
        val isOrdinalEvent =
            event is InAppEventType.OrdinalEvent && (event.eventType is EventType.SyncOperation || event.eventType is EventType.AsyncOperation)
        val isNotInAppEvent = (listOf(
            MaestraEventManager.IN_APP_OPERATION_VIEW_TYPE,
            MaestraEventManager.IN_APP_OPERATION_TARGETING_TYPE,
            MaestraEventManager.IN_APP_OPERATION_CLICK_TYPE,
            MaestraEventManager.IN_APP_OPERATION_SHOW_FAILURE_TYPE
        ).contains(event.name).not())
        return isAppStartUp ||
            (isOrdinalEvent &&
                isNotInAppEvent)
    }
}
