package io.maestra.mobile_sdk.utils

import io.maestra.mobile_sdk.Maestra
import io.maestra.mobile_sdk.logger.MaestraLoggerImpl
import io.maestra.mobile_sdk.repository.MaestraPreferences
import io.mockk.every
import io.mockk.just
import io.mockk.mockkObject
import io.mockk.runs
import kotlinx.coroutines.CoroutineScope

internal fun mockPreferencesConfigSetter() {
    mockkObject(MaestraPreferences)
    every {
        MaestraPreferences setProperty "inAppConfig" value any<String>()
    } just runs
}

internal fun mockLogger() {
    mockkObject(MaestraLoggerImpl)
    every { MaestraLoggerImpl.w(any(), any()) } just runs
    every { MaestraLoggerImpl.w(any(), any(), any()) } just runs
    every { MaestraLoggerImpl.e(any(), any()) } just runs
    every { MaestraLoggerImpl.e(any(), any(), any()) } just runs
    every { MaestraLoggerImpl.d(any(), any()) } just runs
    every { MaestraLoggerImpl.i(any(), any()) } just runs
}

internal fun setMaestraScope(scope: CoroutineScope) {
    Maestra::class.java.getDeclaredField("maestraScope")
        .apply { isAccessible = true }
        .set(Maestra, scope)
}
