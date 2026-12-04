package io.maestra.mobile_sdk.managers

import android.content.Context
import io.maestra.mobile_sdk.InitializeLock
import io.maestra.mobile_sdk.Maestra
import io.maestra.mobile_sdk.di.MaestraDI
import io.maestra.mobile_sdk.models.AsyncEventSendResult
import io.maestra.mobile_sdk.models.Configuration
import io.maestra.mobile_sdk.models.Event
import io.maestra.mobile_sdk.models.EventType
import io.maestra.mobile_sdk.models.InitData
import io.maestra.mobile_sdk.models.Milliseconds
import io.maestra.mobile_sdk.repository.MaestraPreferences
import io.maestra.mobile_sdk.services.BackgroundWorkManager
import io.maestra.mobile_sdk.utils.SystemTimeProvider
import io.maestra.mobile_sdk.utils.mockLogger
import io.maestra.mobile_sdk.utils.setMaestraScope
import io.mockk.coEvery
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.runs
import io.mockk.unmockkAll
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class MaestraEventManagerTest {

    private val context: Context = mockk(relaxed = true)
    private val gatewayManager: GatewayManager = mockk()
    private val deliveryPauseManager = DeliveryPauseManager { Milliseconds(0L) }
    private val originalMaestraScope = Maestra.maestraScope
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val sentEvents = CopyOnWriteArrayList<Event>()
    private val queuedEvents = CopyOnWriteArrayList<Event>()
    private val firstInitializeWrites = CountDownLatch(2)

    @Volatile
    private var isFirstInitialize = true

    private val configuration = Configuration(
        configurationId = 1L,
        previousInstallationId = "",
        previousDeviceUUID = "",
        endpointId = "test-endpoint-id",
        domain = "api.maestra.ru",
        packageName = "com.test.app",
        versionName = "1.0.0",
        versionCode = "1",
        subscribeCustomerIfCreated = true,
        shouldCreateCustomer = true,
    )

    private val initData = InitData(
        installationId = "",
        externalDeviceUUID = "",
        isNotificationsEnabled = true,
        subscribe = true,
        instanceId = "instance-id",
        ianaTimeZone = null,
        tokens = emptyList(),
        trackingIds = emptyList(),
    )

    @Before
    fun setUp() {
        mockLogger()
        setMaestraScope(scope)
        mockkObject(Maestra)
        mockkObject(InitializeLock)
        coEvery { InitializeLock.await(any()) } just runs
        mockkObject(MaestraDI)
        every { MaestraDI.appModule } returns mockk {
            every { gatewayManager } returns this@MaestraEventManagerTest.gatewayManager
            every { deliveryPauseManager } returns this@MaestraEventManagerTest.deliveryPauseManager
            every { timeProvider } returns SystemTimeProvider()
        }
        mockkObject(MaestraPreferences)
        every { MaestraPreferences.isFirstInitialize } answers { isFirstInitialize }
        every { MaestraPreferences.isFirstInitialize = any() } answers {
            isFirstInitialize = firstArg()
            firstInitializeWrites.countDown()
        }
        every { MaestraPreferences.deviceUuid } returns "device-uuid"
        every { MaestraPreferences.lastInfoUpdateTime = any() } just runs
        mockkObject(DbManager)
        every { DbManager.getConfigurations() } returns configuration
        every { DbManager.addEventToQueue(any(), any()) } answers {
            queuedEvents.add(secondArg())
            Unit
        }
        every { DbManager.removeEventFromQueue(any()) } answers {
            queuedEvents.remove(firstArg<Event>())
            Unit
        }
        mockkObject(BackgroundWorkManager)
        every { BackgroundWorkManager.startOneTimeService(any()) } just runs
        every { gatewayManager.sendAsyncEvent(any(), any(), any(), any(), any()) } answers {
            sentEvents.add(thirdArg())
            lastArg<(AsyncEventSendResult) -> Unit>().invoke(AsyncEventSendResult.THROTTLED)
        }
    }

    @After
    fun tearDown() {
        MaestraEventManager.resetEventFlowCache()
        scope.cancel()
        setMaestraScope(originalMaestraScope)
        unmockkAll()
    }

    @Test
    fun `second install event held by the pause stays in the queue and first initialization is still completed`() {
        MaestraEventManager.appInstalled(context, initData, shouldCreateCustomer = true)
        MaestraEventManager.appInstalled(context, initData, shouldCreateCustomer = true)

        assertTrue(firstInitializeWrites.await(10, TimeUnit.SECONDS))
        assertEquals(listOf(EventType.AppInstalled), sentEvents.map { it.eventType })
        assertEquals(2, queuedEvents.size)
        assertFalse(isFirstInitialize)
        verify(exactly = 2) { BackgroundWorkManager.startOneTimeService(context) }
    }
}
