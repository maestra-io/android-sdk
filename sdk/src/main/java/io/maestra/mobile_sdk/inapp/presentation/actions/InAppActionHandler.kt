package io.maestra.mobile_sdk.inapp.presentation.actions

import io.maestra.mobile_sdk.inapp.domain.models.Layer
import io.maestra.mobile_sdk.inapp.presentation.MaestraView
import io.maestra.mobile_sdk.utils.LoggingExceptionHandler

internal class InAppActionHandler {

    var maestraView: MaestraView? = null

    fun handle(
        actionLayer: Layer.ImageLayer.Action,
        maestraView: MaestraView?
    ): InAppActionResult =
        LoggingExceptionHandler.runCatching(InAppActionResult("", "", true)) {
            val action = createAction(layerAction = actionLayer)
            action.execute(maestraView = maestraView)
        }

    private fun createAction(
        layerAction: Layer.ImageLayer.Action,
    ): InAppAction =
        when (layerAction) {
            is Layer.ImageLayer.Action.RedirectUrlAction ->
                RedirectUrlInAppAction(url = layerAction.url, payload = layerAction.payload)

            is Layer.ImageLayer.Action.PushPermissionAction -> {
                PushPermissionInAppAction(
                    payload = layerAction.payload
                )
            }
        }
}
