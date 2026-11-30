package io.maestra.mobile_sdk.inapp.domain.interfaces.managers

import io.maestra.mobile_sdk.inapp.domain.models.GeoTargeting

internal interface GeoSerializationManager {

    fun deserializeToGeoTargeting(inAppGeo: String): GeoTargeting

    fun serializeToGeoString(inAppGeo: GeoTargeting): String
}
