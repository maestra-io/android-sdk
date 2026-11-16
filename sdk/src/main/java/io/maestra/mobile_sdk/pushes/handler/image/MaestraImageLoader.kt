package io.maestra.mobile_sdk.pushes.handler.image

import android.content.Context
import android.graphics.Bitmap
import io.maestra.mobile_sdk.pushes.MaestraRemoteMessage
import io.maestra.mobile_sdk.pushes.handler.MessageHandlingState

/**
 * Interface for loading an image from a message
 *
 * @see MaestraImageLoader.Companion.default
 */
public interface MaestraImageLoader {

    /**
     * Loading an image from a message
     *
     * @param context Android context
     * @param message Notification message
     * @param state Current state of message handling
     *
     * @return Bitmap or null.
     * If the bitmap is null, then the message will be displayed without image
     *
     * @throws Throwable If an exception is thrown, it will be passed to [MaestraImageFailureHandler]
     */
    public fun onLoadImage(
        context: Context,
        message: MaestraRemoteMessage,
        state: MessageHandlingState,
    ): Bitmap?

    public companion object
}
