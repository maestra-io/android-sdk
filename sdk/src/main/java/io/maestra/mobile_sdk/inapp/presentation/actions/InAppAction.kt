package io.maestra.mobile_sdk.inapp.presentation.actions

import io.maestra.mobile_sdk.inapp.presentation.MaestraView
import io.maestra.mobile_sdk.logger.maestraLogI

internal interface InAppAction {
    fun execute(maestraView: MaestraView?): InAppActionResult
}

internal class RedirectUrlInAppAction(val url: String, val payload: String) : InAppAction {
    override fun execute(maestraView: MaestraView?): InAppActionResult {
        return InAppActionResult(
            redirectUrl = url,
            payload = payload,
            shouldDismiss = shouldDismiss()
        )
    }

    private fun shouldDismiss(): Boolean {
        return url.isNotBlank() || payload.isNotBlank()
    }
}

internal class PushPermissionInAppAction(
    val payload: String
) : InAppAction {

    override fun execute(maestraView: MaestraView?): InAppActionResult {
        maestraLogI("In-app for push activation was clicked")
        return InAppActionResult(
            redirectUrl = "",
            payload = payload,
            shouldDismiss = shouldDismiss(),
            onCompleted = { maestraView?.requestPermission() }
        )
    }

    private fun shouldDismiss(): Boolean {
        return true
    }
}
