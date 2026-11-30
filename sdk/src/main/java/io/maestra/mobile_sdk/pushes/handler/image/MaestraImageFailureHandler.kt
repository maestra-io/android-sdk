package io.maestra.mobile_sdk.pushes.handler.image

import android.content.Context
import io.maestra.mobile_sdk.pushes.MaestraRemoteMessage
import io.maestra.mobile_sdk.pushes.handler.MessageHandlingState

/**
 * Interface for handling errors when loading an image
 *
 * @see MaestraImageFailureHandler.Companion.applyDefaultStrategy
 * @see MaestraImageFailureHandler.Companion.cancellationStrategy
 * @see MaestraImageFailureHandler.Companion.retryOrCancelStrategy
 * @see MaestraImageFailureHandler.Companion.retryOrDefaultStrategy
 * @see MaestraImageFailureHandler.Companion.applyDefaultAndRetryStrategy
 */
public interface MaestraImageFailureHandler {

    /**
     * Called when an image loading error occurs.
     *
     * @param context Android context
     * @param message Notification message
     * @param state Current state of message handling
     * @param error Image loading error
     *
     * @return Strategy for error handling
     *
     */
    public fun onImageLoadingFailed(
        context: Context,
        message: MaestraRemoteMessage,
        state: MessageHandlingState,
        error: Throwable,
    ): ImageRetryStrategy

    public companion object
}
