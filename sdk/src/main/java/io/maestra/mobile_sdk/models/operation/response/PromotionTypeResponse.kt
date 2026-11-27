package io.maestra.mobile_sdk.models.operation.response

import io.maestra.mobile_sdk.WireProtocol
import com.google.gson.annotations.SerializedName

public enum class PromotionTypeResponse {

    @SerializedName(
        value = WireProtocol.PROMOTION_TYPE_INTERNAL,
        alternate = [WireProtocol.PROMOTION_TYPE_INTERNAL_LEGACY, WireProtocol.PROMOTION_TYPE_INTERNAL_ALIAS],
    )
    INTERNAL,

    @SerializedName("external")
    EXTERNAL
}
