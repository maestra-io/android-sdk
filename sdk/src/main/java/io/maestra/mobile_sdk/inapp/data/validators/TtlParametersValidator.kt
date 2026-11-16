package io.maestra.mobile_sdk.inapp.data.validators

import io.maestra.mobile_sdk.models.operation.response.SettingsDtoBlank
import io.maestra.mobile_sdk.parseTimeSpanToMillis
import io.maestra.mobile_sdk.utils.loggingRunCatching

internal class TtlParametersValidator : Validator<SettingsDtoBlank.TtlDtoBlank> {

    override fun isValid(item: SettingsDtoBlank.TtlDtoBlank): Boolean = loggingRunCatching(false) {
        item.inApps.parseTimeSpanToMillis() >= 0
    }
}
