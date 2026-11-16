package io.maestra.mobile_sdk.pushes.handler

import io.maestra.mobile_sdk.pushes.handler.image.MaestraImageFailureHandler
import io.maestra.mobile_sdk.pushes.handler.image.MaestraImageLoader
import io.maestra.mobile_sdk.pushes.handler.image.default

internal data class MaestraMessageHandler(
    val imageFailureHandler: MaestraImageFailureHandler = MaestraImageFailureHandler.default(),
    val imageLoader: MaestraImageLoader = MaestraImageLoader.default(),
)
