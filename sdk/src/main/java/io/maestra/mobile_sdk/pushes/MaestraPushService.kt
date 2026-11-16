package io.maestra.mobile_sdk.pushes

import androidx.annotation.RestrictTo
import io.maestra.mobile_sdk.logger.MaestraLogger
import io.maestra.mobile_sdk.utils.ExceptionHandler

/**
 * An interface for internal sdk work only. Do not implement it
 * */
public interface MaestraPushService {

    @get:RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    public val tag: String

    @get:RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
    public val trackingIdType: String?
        get() = null

    public fun getServiceHandler(
        logger: MaestraLogger,
        exceptionHandler: ExceptionHandler,
    ): PushServiceHandler
}
