package io.maestra.mobile_sdk.inapp.domain

import io.maestra.mobile_sdk.inapp.domain.interfaces.interactors.CallbackInteractor
import io.maestra.mobile_sdk.inapp.domain.interfaces.repositories.CallbackRepository

internal class CallbackInteractorImpl(private val callbackRepository: CallbackRepository) :
    CallbackInteractor {

    override fun shouldCopyString(userString: String): Boolean {
        return callbackRepository.validateUserString(userString)
    }

    override fun isValidUrl(url: String): Boolean {
        return callbackRepository.isValidUrl(url)
    }
}
