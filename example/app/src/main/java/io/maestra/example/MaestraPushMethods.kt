package io.maestra.example

import io.maestra.mobile_sdk.Maestra
import io.maestra.mobile_sdk.pushes.handler.image.MaestraImageFailureHandler
import io.maestra.mobile_sdk.pushes.handler.image.retryOrDefaultStrategy

//https://developers.maestra.io/docs/android-sdk-methods#setmessagehandling-since-261
fun chooseNotificationImageHandler(selectedImageHandler: NotificationImageHandler) {
    when (selectedImageHandler) {
        //By default apply "applyDefaultStrategy" and default loader
        NotificationImageHandler.DEFAULT -> {}
        NotificationImageHandler.CUSTOM_LOADER -> {
            Maestra.setMessageHandling(
                imageLoader = CustomImageLoader()
            )
        }

        NotificationImageHandler.CUSTOM_STRATEGY -> {
            Maestra.setMessageHandling(
                imageFailureHandler = CustomImageFailureStrategy(
                    maxAttempts = 3, delay = 5
                )
            )
        }

        NotificationImageHandler.CHOOSE_MAESTRA_STRATEGY -> {
            Maestra.setMessageHandling(
                imageFailureHandler = MaestraImageFailureHandler.retryOrDefaultStrategy(
                    maxAttempts = 3,
                    delay = 5,
                    defaultImage = Utils.defaultImage
                )
            )
        }
    }
}