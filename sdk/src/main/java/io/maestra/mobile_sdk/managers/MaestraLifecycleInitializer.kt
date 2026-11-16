package io.maestra.mobile_sdk.managers

import android.content.Context
import androidx.annotation.RestrictTo
import androidx.startup.Initializer
import io.maestra.mobile_sdk.getCurrentProcessName
import io.maestra.mobile_sdk.isMainProcess
import io.maestra.mobile_sdk.logger.maestraLogI

/**
 * Registers [LifecycleManager] at application startup via androidx.startup so that lifecycle
 * tracking begins before [io.maestra.mobile_sdk.Maestra.init] is called.
 *
 * Track-visit events are only dispatched after [io.maestra.mobile_sdk.Maestra.init] wires
 * the [LifecycleManager.onTrackVisitReady] callback.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY)
public class MaestraLifecycleInitializer : Initializer<Unit> {

    override fun create(context: Context) {
        val currentProcessName = context.getCurrentProcessName()
        if (!context.isMainProcess(currentProcessName)) return

        maestraLogI("LifecycleInitializer: Register LifecycleManager in startup initializer")
        LifecycleManager.register(context)
    }

    override fun dependencies(): List<Class<out Initializer<*>>> = emptyList()
}
