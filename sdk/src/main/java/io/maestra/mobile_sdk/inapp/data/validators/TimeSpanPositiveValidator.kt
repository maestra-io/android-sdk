package io.maestra.mobile_sdk.inapp.data.validators

import io.maestra.mobile_sdk.models.TimeSpan
import io.maestra.mobile_sdk.utils.loggingRunCatching

internal class TimeSpanPositiveValidator : Validator<TimeSpan?> {
    override fun isValid(item: TimeSpan?): Boolean =
        loggingRunCatching(false) {
            item?.toMillis()?.let { it > 0 } ?: false
        }
}
