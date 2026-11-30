package io.maestra.mobile_sdk.pushes.handler.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import io.maestra.mobile_sdk.logger.MaestraLoggerImpl
import io.maestra.mobile_sdk.pushes.MaestraRemoteMessage
import io.maestra.mobile_sdk.pushes.handler.MessageHandlingState
import java.net.URL

/**
 * Default image loading implementation
 */
public fun MaestraImageLoader.Companion.default(): MaestraImageLoader = DefaultLoader

private val DefaultLoader: MaestraImageLoader = MaestraImageLoaderDefault()

internal class MaestraImageLoaderDefault : MaestraImageLoader {

    companion object {

        private const val IMAGE_CONNECTION_TIMEOUT = 30_000
    }

    override fun onLoadImage(
        context: Context,
        message: MaestraRemoteMessage,
        state: MessageHandlingState,
    ): Bitmap? {
        val imageUrl = message.imageUrl
        val logMessage = buildString {
            append("Image loading started, imageUrl=")
            append(imageUrl)
            if (imageUrl.isNullOrBlank()) {
                append(" (Image upload is not required)")
            }
        }
        MaestraLoggerImpl.d(this, logMessage)
        if (imageUrl.isNullOrBlank()) return null
        val connection = URL(imageUrl).openConnection().apply {
            readTimeout = IMAGE_CONNECTION_TIMEOUT
            connectTimeout = IMAGE_CONNECTION_TIMEOUT
        }
        val bitmap = BitmapFactory.decodeStream(connection.getInputStream())
        MaestraLoggerImpl.d(this, "Image successfully decoded, bitmap=$bitmap")
        return bitmap
    }

    override fun toString(): String {
        return "DefaultLoader"
    }
}
