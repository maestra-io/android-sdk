package io.maestra.maestra_firebase

import io.maestra.mobile_sdk.logger.MaestraLogger
import io.maestra.mobile_sdk.pushes.MaestraPushConverter
import io.maestra.mobile_sdk.pushes.MaestraPushService
import io.maestra.mobile_sdk.pushes.PushServiceHandler
import io.maestra.mobile_sdk.utils.ExceptionHandler
import com.google.firebase.messaging.RemoteMessage

/**
 * An object to use when choosing push provider in Maestra.initPushServices or Maestra.init.
 * Represents FCM
 * */
public object MaestraFirebase : MaestraPushService, MaestraPushConverter<RemoteMessage>() {

    override val tag: String = "FCM"

    override val trackingIdType: String = "google"

    override fun getServiceHandler(
        logger: MaestraLogger,
        exceptionHandler: ExceptionHandler,
    ): PushServiceHandler = FirebaseServiceHandler(logger, exceptionHandler)

    override fun toString(): String = tag

    override fun RemoteMessage.pushData(): Map<String, String> = data
}
