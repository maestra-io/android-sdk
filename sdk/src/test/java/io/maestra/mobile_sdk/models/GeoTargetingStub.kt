package io.maestra.mobile_sdk.models

import io.maestra.mobile_sdk.inapp.data.dto.GeoTargetingDto
import io.maestra.mobile_sdk.inapp.domain.models.GeoTargeting

internal class GeoTargetingStub {
    companion object {
        fun getGeoTargeting() = GeoTargeting(cityId = "", regionId = "", countryId = "")

        fun getGeoTargetingDto() = GeoTargetingDto(cityId = "", regionId = "", countryId = "")
    }
}
