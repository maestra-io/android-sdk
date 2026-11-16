package io.maestra.mobile_sdk.pushes

internal interface PushConverter {
    fun convertToRemoteMessage(message: Any): MaestraRemoteMessage?
}
