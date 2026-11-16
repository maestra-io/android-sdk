package io.maestra.mobile_sdk.inapp.presentation.callbacks

import io.maestra.mobile_sdk.inapp.presentation.InAppCallback
import io.maestra.mobile_sdk.logger.maestraLogI

/**
 * Ready-to-use implementation of InAppCallback that handles logging
 **/
public open class LoggingInAppCallback : InAppCallback {

    override fun onInAppClick(id: String, redirectUrl: String, payload: String) {
        maestraLogI("Click on InApp with id = $id, redirectUrl = $redirectUrl and payload = $payload")
    }

    override fun onInAppDismissed(id: String) {
        maestraLogI("Dismiss inApp with id = $id")
    }
}
