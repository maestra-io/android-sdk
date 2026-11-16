package io.maestra.mobile_sdk.pushes

import com.google.gson.annotations.SerializedName

/**
 * A class representing Maestra push action in [MaestraRemoteMessage]
 *  * You can use it as a model to store data from maestra
 *  * with your custom push notification implementation.
 * */
public data class PushAction(
    @SerializedName("uniqueKey") val uniqueKey: String?,
    @SerializedName("text") val text: String?,
    @SerializedName("url") val url: String?,
)
