package io.maestra.mobile_sdk.models.operation.response

import io.maestra.mobile_sdk.WireProtocol
import com.google.gson.annotations.SerializedName

public enum class PromotionTypeResponse {

    @SerializedName(WireProtocol.PROMOTION_TYPE_INTERNAL)
    INTERNAL,

    @SerializedName("external")
    EXTERNAL
}
