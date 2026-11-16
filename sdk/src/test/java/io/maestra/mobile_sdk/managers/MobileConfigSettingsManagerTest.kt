package io.maestra.mobile_sdk.managers

import io.maestra.mobile_sdk.Maestra
import io.maestra.mobile_sdk.inapp.data.managers.SessionStorageManager
import io.maestra.mobile_sdk.models.Milliseconds
import io.maestra.mobile_sdk.models.SettingsStub.Companion.getSlidingExpiration
import io.maestra.mobile_sdk.models.operation.response.InAppConfigResponse
import io.maestra.mobile_sdk.models.operation.response.SettingsDto
import io.maestra.mobile_sdk.models.toTimestamp
import io.maestra.mobile_sdk.pushes.PushNotificationManager
import io.maestra.mobile_sdk.repository.MaestraPreferences
import io.maestra.mobile_sdk.utils.TimeProvider
import io.mockk.*
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class MobileConfigSettingsManagerImplTest {

    private val mockTimeProvider = mockk<TimeProvider>()
    private val trackingIdsResolver = mockk<TrackingIdsResolver>()
    private lateinit var sessionStorageManager: SessionStorageManager
    private lateinit var mobileConfigSettingsManager: MobileConfigSettingsManagerImpl
    private val now = 100_000L

    @Before
    fun onTestStart() {
        every { mockTimeProvider.currentTimeMillis() } returns now
        every { mockTimeProvider.currentTimestamp() } returns now.toTimestamp()

        sessionStorageManager = spyk(SessionStorageManager(mockTimeProvider))
        coEvery { trackingIdsResolver.resolve(any()) } returns emptyList()
        mobileConfigSettingsManager = MobileConfigSettingsManagerImpl(
            mockk(),
            sessionStorageManager,
            mockTimeProvider,
            trackingIdsResolver,
        )
        mockkObject(Maestra)
        mockkObject(MaestraPreferences)
        mockkObject(MaestraEventManager)
        mockkObject(PushNotificationManager)
        every { MaestraEventManager.appKeepalive(any(), any()) } just runs
    }

    @After
    fun onTestEnd() {
        unmockkObject(MaestraPreferences)
        unmockkObject(MaestraEventManager)
        unmockkObject(PushNotificationManager)
    }

    @Test
    fun `saveSessionTime set sessionTime when slidingExpiration config is valid`() {
        val config = getSlidingExpiration(config = Milliseconds(100L))

        mobileConfigSettingsManager.saveSessionTime(config)

        assertEquals(100L, sessionStorageManager.state.sessionTime.inWholeMilliseconds)
    }

    @Test
    fun `saveSessionTime doesn't set sessionTime when sessionTime is zero`() {
        val config = getSlidingExpiration(config = Milliseconds(0L))

        mobileConfigSettingsManager.saveSessionTime(config)

        assertEquals(0L, sessionStorageManager.state.sessionTime.inWholeMilliseconds)
    }

    @Test
    fun `saveSessionTime doesn't set sessionTime when sessionTime is negative`() {
        val config = getSlidingExpiration(Milliseconds(-1L))

        mobileConfigSettingsManager.saveSessionTime(config)

        assertEquals(0L, sessionStorageManager.state.sessionTime.inWholeMilliseconds)
    }

    @Test
    fun `checkPushTokenKeepalive sends keepAlive when lastInfoUpdateTime is null`() = runTest {
        every { MaestraPreferences.lastInfoUpdateTime } returns null
        every { Maestra.maestraScope } returns backgroundScope

        val config = getSlidingExpiration(pushTokenKeepalive = Milliseconds(10000L))
        mobileConfigSettingsManager.checkPushTokenKeepalive(config)
        Thread.sleep(1000L)
        verify(exactly = 1) { MaestraEventManager.appKeepalive(any(), any()) }
    }

    @Test
    fun `checkPushTokenKeepalive does not send appKeepalive when not expired`() = runTest {
        every { MaestraPreferences.lastInfoUpdateTime } returns (now - 5_000L)
        val config = getSlidingExpiration(pushTokenKeepalive = Milliseconds(10000L))
        mobileConfigSettingsManager.checkPushTokenKeepalive(config)

        verify(exactly = 0) { MaestraEventManager.appKeepalive(any(), any()) }
    }

    @Test
    fun `checkPushTokenKeepalive sends keepAlive when expired`() = runTest {
        every { MaestraPreferences.lastInfoUpdateTime } returns (now - 20_000L)
        every { Maestra.maestraScope } returns backgroundScope
        val config = getSlidingExpiration(pushTokenKeepalive = Milliseconds(10000L))
        mobileConfigSettingsManager.checkPushTokenKeepalive(config)

        verify(exactly = 1) { MaestraEventManager.appKeepalive(any(), any()) }
    }

    @Test
    fun `checkPushTokenKeepalive not sends when pushTokenKeepalive is not set`() = runTest {
        val config = getSlidingExpiration(pushTokenKeepalive = null)
        every { MaestraPreferences.lastInfoUpdateTime } returns now
        mobileConfigSettingsManager.checkPushTokenKeepalive(config)

        verify(exactly = 0) { MaestraEventManager.appKeepalive(any(), any()) }
    }

    @Test
    fun `checkPushTokenKeepalive not sends when pushTokenKeepalive is less zero`() = runTest {
        every { MaestraPreferences.lastInfoUpdateTime } returns now
        val config = getSlidingExpiration(pushTokenKeepalive = Milliseconds(-5))
        mobileConfigSettingsManager.checkPushTokenKeepalive(config)

        verify(exactly = 0) { MaestraEventManager.appKeepalive(any(), any()) }
    }

    @Test
    fun `checkPushTokenKeepalive not sends when pushTokenKeepalive is zero`() = runTest {
        every { MaestraPreferences.lastInfoUpdateTime } returns now
        val config = getSlidingExpiration(pushTokenKeepalive = Milliseconds(0))
        mobileConfigSettingsManager.checkPushTokenKeepalive(config)

        verify(exactly = 0) { MaestraEventManager.appKeepalive(any(), any()) }
    }

    @Test
    fun `checkPushTokenKeepalive not sends when settings is null`() = runTest {
        every { MaestraPreferences.lastInfoUpdateTime } returns now
        val config = InAppConfigResponse(null, null, null, null)
        mobileConfigSettingsManager.checkPushTokenKeepalive(config)

        verify(exactly = 0) { MaestraEventManager.appKeepalive(any(), any()) }
    }

    @Test
    fun `checkPushTokenKeepalive not sends when SlidingExpiration is null`() = runTest {
        every { MaestraPreferences.lastInfoUpdateTime } returns now
        val config = InAppConfigResponse(null, null, SettingsDto(null, null, null, null, null, null), null)
        mobileConfigSettingsManager.checkPushTokenKeepalive(config)

        verify(exactly = 0) { MaestraEventManager.appKeepalive(any(), any()) }
    }
}
