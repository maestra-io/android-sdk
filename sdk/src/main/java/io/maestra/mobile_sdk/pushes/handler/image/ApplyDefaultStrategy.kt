package io.maestra.mobile_sdk.pushes.handler.image

import android.content.Context
import android.graphics.Bitmap
import io.maestra.mobile_sdk.pushes.MaestraRemoteMessage
import io.maestra.mobile_sdk.pushes.handler.MessageHandlingState

/**
 * The strategy applies the passed [defaultImage] if loading failed
 *
 * @param defaultImage Optional image
 */
public fun MaestraImageFailureHandler.Companion.applyDefaultStrategy(
    defaultImage: Bitmap? = null,
): MaestraImageFailureHandler = ApplyDefaultStrategyImpl(defaultImage = defaultImage)

internal class ApplyDefaultStrategyImpl(
    private val defaultImage: Bitmap? = null,
) : MaestraImageFailureHandler {

    override fun onImageLoadingFailed(
        context: Context,
        message: MaestraRemoteMessage,
        state: MessageHandlingState,
        error: Throwable,
    ): ImageRetryStrategy = ImageRetryStrategy.ApplyDefault(defaultImage = defaultImage)
}
