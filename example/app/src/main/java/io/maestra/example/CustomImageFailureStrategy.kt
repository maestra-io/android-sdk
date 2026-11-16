package io.maestra.example

import android.content.Context
import android.util.Log
import io.maestra.mobile_sdk.pushes.MaestraRemoteMessage
import io.maestra.mobile_sdk.pushes.handler.MessageHandlingState
import io.maestra.mobile_sdk.pushes.handler.image.ImageRetryStrategy
import io.maestra.mobile_sdk.pushes.handler.image.MaestraImageFailureHandler

class CustomImageFailureStrategy(
    private val maxAttempts: Int,
    private val delay: Long = 0L
) : MaestraImageFailureHandler {
    override fun onImageLoadingFailed(
        context: Context,
        message: MaestraRemoteMessage,
        state: MessageHandlingState,
        error: Throwable
    ): ImageRetryStrategy = if (state.attemptNumber >= maxAttempts) {
        Log.d(Utils.TAG, "Attempts are over. Download image canceled")
        ImageRetryStrategy.Cancel

    } else {
        Log.d(Utils.TAG, "Current attempt ${state.attemptNumber}")
        Log.d(Utils.TAG, "Max attempts $maxAttempts")
        ImageRetryStrategy.Retry(delay = delay)
    }
}