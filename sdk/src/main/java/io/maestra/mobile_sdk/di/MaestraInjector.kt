package io.maestra.mobile_sdk.di

import io.maestra.mobile_sdk.di.modules.AppModule
import kotlin.reflect.KProperty

internal fun <T> maestraInject(initializer: AppModule.() -> T) = MaestraInjector(initializer)

internal class MaestraInjector<T>(private val initializer: AppModule.() -> T) {
    operator fun getValue(thisRef: Any, property: KProperty<*>): T {
        return initializer.invoke(MaestraDI.appModule)
    }
}
