package io.maestra.mobile_sdk.pushes.handler.image

import android.content.Context
import io.maestra.mobile_sdk.pushes.MaestraRemoteMessage
import io.maestra.mobile_sdk.pushes.handler.MessageHandlingState

/**
 * Cancels the process, which means that the message will not be shown to the user
 * if the image download fails
 */
public fun MaestraImageFailureHandler.Companion.cancellationStrategy(): MaestraImageFailureHandler =
    CancellationStrategyImpl()

internal class CancellationStrategyImpl : MaestraImageFailureHandler {

    override fun onImageLoadingFailed(
        context: Context,
        message: MaestraRemoteMessage,
        state: MessageHandlingState,
        error: Throwable,
    ): ImageRetryStrategy = ImageRetryStrategy.Cancel
}
