package io.maestra.mobile_sdk.pushes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.maestra.mobile_sdk.Maestra
import io.maestra.mobile_sdk.di.MaestraDI
import io.maestra.mobile_sdk.managers.MaestraEventManager
import io.maestra.mobile_sdk.managers.SharedPreferencesManager
import io.maestra.mobile_sdk.managers.TrackingIdsResolver
import io.maestra.mobile_sdk.models.TokenData
import io.maestra.mobile_sdk.models.UpdateData
import io.maestra.mobile_sdk.repository.MaestraPreferences
import io.mockk.coEvery
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.runs
import io.mockk.slot
import io.mockk.unmockkAll
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Tokens stored by an SDK build with other push providers are dropped as soon as the handlers of
 * this build are registered, so a device upgraded in place stops reporting them.
 */
@RunWith(RobolectricTestRunner::class)
internal class UnregisteredProviderPushTokensTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private val storedTokens: PrefPushTokenMap = mapOf(
        "REGISTERED" to PrefPushToken("registeredToken", 1L),
        "STALE" to PrefPushToken("staleToken", 2L),
    )

    private fun handlerOf(provider: String, token: String): PushServiceHandler =
        mockk {
            every { notificationProvider } returns provider
            coEvery { registerToken(any(), any()) } returns token
        }

    @Before
    fun setUp() {
        context.getSharedPreferences("preferences", Context.MODE_PRIVATE).edit().clear().apply()
        SharedPreferencesManager.with(context)
        MaestraPreferences.pushTokens = storedTokens
    }

    @After
    fun tearDown() {
        Maestra.pushServiceHandlers = emptyList()
        unmockkAll()
    }

    @Test
    fun `the token of a provider without a registered handler is dropped`() {
        Maestra.pushServiceHandlers = listOf(handlerOf("REGISTERED", "registeredToken"))

        Maestra.dropPushTokensOfUnregisteredProviders()

        assertEquals(
            mapOf("REGISTERED" to PrefPushToken("registeredToken", 1L)),
            MaestraPreferences.pushTokens,
        )
    }

    @Test
    fun `the tokens of registered providers are kept as stored`() {
        Maestra.pushServiceHandlers = listOf(
            handlerOf("REGISTERED", "registeredToken"),
            handlerOf("STALE", "staleToken"),
        )

        Maestra.dropPushTokensOfUnregisteredProviders()

        assertEquals(storedTokens, MaestraPreferences.pushTokens)
    }

    @Test
    fun `an empty handler list leaves the stored tokens untouched`() {
        Maestra.pushServiceHandlers = emptyList()

        Maestra.dropPushTokensOfUnregisteredProviders()

        assertEquals(storedTokens, MaestraPreferences.pushTokens)
    }

    @Test
    fun `dropping twice gives the same result as once`() {
        Maestra.pushServiceHandlers = listOf(handlerOf("REGISTERED", "registeredToken"))

        Maestra.dropPushTokensOfUnregisteredProviders()
        Maestra.dropPushTokensOfUnregisteredProviders()

        assertEquals(
            mapOf("REGISTERED" to PrefPushToken("registeredToken", 1L)),
            MaestraPreferences.pushTokens,
        )
    }

    @Test
    fun `ApplicationInfoUpdated no longer carries the dropped token`() = runTest {
        val trackingIdsResolver = mockk<TrackingIdsResolver> {
            coEvery { resolve(any()) } returns emptyList()
            every { hasChanged(any()) } returns false
            every { markSent(any()) } just runs
        }
        mockkObject(MaestraDI, MaestraEventManager, PushNotificationManager)
        every { MaestraDI.appModule } returns mockk(relaxed = true) {
            every { this@mockk.trackingIdsResolver } returns trackingIdsResolver
        }
        every { PushNotificationManager.isNotificationsEnabled(any()) } returns true
        every { MaestraEventManager.appInfoUpdate(any(), any()) } just runs
        Maestra.pushServiceHandlers = listOf(handlerOf("REGISTERED", "rotatedToken"))

        Maestra.dropPushTokensOfUnregisteredProviders()
        Maestra.updateAppInfo(context)

        val sent = slot<UpdateData>()
        verify(exactly = 1) { MaestraEventManager.appInfoUpdate(context, capture(sent)) }
        assertEquals(
            listOf(TokenData(token = "rotatedToken", notificationProvider = "REGISTERED")),
            sent.captured.tokens,
        )
    }
}
