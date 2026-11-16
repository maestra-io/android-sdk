package io.maestra.mobile_sdk.inapp.domain.interfaces.validators

import io.maestra.mobile_sdk.models.operation.response.InAppConfigResponseBlank
import io.maestra.mobile_sdk.models.operation.response.InAppDto

internal interface InAppValidator {

    fun validateInApp(inApp: InAppDto): Boolean

    fun validateInAppVersion(inAppDto: InAppConfigResponseBlank.InAppDtoBlank): Boolean
}
