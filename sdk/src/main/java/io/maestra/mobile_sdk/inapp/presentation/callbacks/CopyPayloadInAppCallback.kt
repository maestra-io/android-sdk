package io.maestra.mobile_sdk.inapp.presentation.callbacks

import io.maestra.mobile_sdk.di.maestraInject
import io.maestra.mobile_sdk.inapp.domain.interfaces.interactors.CallbackInteractor
import io.maestra.mobile_sdk.inapp.presentation.ClipboardManager
import io.maestra.mobile_sdk.inapp.presentation.InAppCallback

/**
 * Ready-to-use implementation of InAppCallback that handles copying non json/xml/url string
 * to clipboard
 **/
public open class CopyPayloadInAppCallback : InAppCallback {

    private val callbackInteractor: CallbackInteractor by maestraInject {
        callbackInteractor
    }

    private val clipboardManager: ClipboardManager by maestraInject {
        clipboardManager
    }

    override fun onInAppClick(id: String, redirectUrl: String, payload: String) {
        if (callbackInteractor.shouldCopyString(payload)) {
            clipboardManager.copyToClipboard(payload)
        }
    }

    override fun onInAppDismissed(id: String) {
        return
    }
}
