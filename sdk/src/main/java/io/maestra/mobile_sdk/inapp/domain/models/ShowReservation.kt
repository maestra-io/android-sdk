package io.maestra.mobile_sdk.inapp.domain.models

import io.maestra.mobile_sdk.models.Timestamp

internal data class ShowReservation(
    val inAppId: String,
    val reservedAt: Timestamp,
)
