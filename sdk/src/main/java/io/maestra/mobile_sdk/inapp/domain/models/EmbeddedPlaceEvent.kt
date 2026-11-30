package io.maestra.mobile_sdk.inapp.domain.models

import io.maestra.mobile_sdk.models.InAppEventType
import io.maestra.mobile_sdk.models.PlaceKey

internal data class EmbeddedPlaceEvent(
    val placeSystemName: PlaceKey,
    val triggerEvent: InAppEventType,
)
