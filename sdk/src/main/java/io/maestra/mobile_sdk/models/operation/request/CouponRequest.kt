package io.maestra.mobile_sdk.models.operation.request

import io.maestra.mobile_sdk.models.operation.Ids
import com.google.gson.annotations.SerializedName

public open class CouponRequest(
    @SerializedName("ids") public val ids: Ids? = null,
    @SerializedName("pool") public val pool: PoolRequest? = null
)
