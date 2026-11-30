package io.maestra.mobile_sdk.inapp.data.repositories

import io.maestra.mobile_sdk.inapp.data.managers.SessionStorageManager
import io.maestra.mobile_sdk.inapp.domain.extensions.getVolleyErrorDetails
import io.maestra.mobile_sdk.inapp.domain.interfaces.repositories.InAppTargetingErrorRepository
import io.maestra.mobile_sdk.inapp.domain.models.TargetingErrorKey

internal class InAppTargetingErrorRepositoryImpl(
    private val sessionStorageManager: SessionStorageManager,
) : InAppTargetingErrorRepository {
    override fun saveError(key: TargetingErrorKey, error: Throwable) {
        sessionStorageManager.state.lastTargetingErrors[key] = "${error.message}. ${error.cause?.getVolleyErrorDetails() ?: "volleyError = null"}"
    }

    override fun getError(key: TargetingErrorKey): String? {
        return sessionStorageManager.state.lastTargetingErrors[key]
    }

    override fun clearErrors() {
        sessionStorageManager.state.lastTargetingErrors.clear()
    }
}
