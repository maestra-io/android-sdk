package io.maestra.mobile_sdk.inapp.data.repositories

import io.maestra.mobile_sdk.inapp.data.validators.JsonValidator
import io.maestra.mobile_sdk.inapp.data.validators.UrlValidator
import io.maestra.mobile_sdk.inapp.data.validators.XmlValidator
import io.maestra.mobile_sdk.inapp.domain.interfaces.repositories.CallbackRepository

internal class CallbackRepositoryImpl(
    private val xmlValidator: XmlValidator,
    private val jsonValidator: JsonValidator,
    private val urlValidator: UrlValidator
) : CallbackRepository {

    override fun validateUserString(userString: String): Boolean = !(xmlValidator.isValid(userString) ||
        jsonValidator.isValid(userString) ||
        urlValidator.isValid(
            userString
        ) ||
        userString.isBlank())

    override fun isValidUrl(url: String): Boolean {
        return urlValidator.isValid(url)
    }
}
