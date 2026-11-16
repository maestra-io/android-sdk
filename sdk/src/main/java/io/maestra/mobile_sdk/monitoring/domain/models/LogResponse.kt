package io.maestra.mobile_sdk.monitoring.domain.models

import org.threeten.bp.ZonedDateTime

internal data class LogResponse(
    val zonedDateTime: ZonedDateTime,
    val log: String,
)
