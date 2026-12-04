package io.maestra.mobile_sdk

import android.app.Application
import android.content.Context
import io.maestra.mobile_sdk.di.MaestraDI
import io.maestra.mobile_sdk.inapp.domain.interfaces.repositories.MobileConfigRepository
import io.maestra.mobile_sdk.inapp.presentation.InAppMessageManager
import io.maestra.mobile_sdk.managers.DbManager
import io.maestra.mobile_sdk.managers.DeliveryPauseManager
import io.maestra.mobile_sdk.managers.MaestraEventManager
import io.maestra.mobile_sdk.managers.TrackingIdsResolver
import io.maestra.mobile_sdk.models.AsyncEventSendResult
import io.maestra.mobile_sdk.models.EventType
import io.maestra.mobile_sdk.models.Milliseconds
import io.maestra.mobile_sdk.models.TrackingId
import io.maestra.mobile_sdk.models.InitData
import io.maestra.mobile_sdk.models.TokenData
import io.maestra.mobile_sdk.models.UpdateData
import io.maestra.mobile_sdk.pushes.PrefPushToken
import io.maestra.mobile_sdk.pushes.PushNotificationManager
import io.maestra.mobile_sdk.pushes.PushServiceHandler
import io.maestra.mobile_sdk.pushes.PushToken
import io.maestra.mobile_sdk.repository.MaestraPreferences
import io.maestra.mobile_sdk.services.BackgroundWorkManager
import io.maestra.mobile_sdk.utils.setMaestraScope
import io.mockk.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.UUID

class MaestraTest {

    private val context = mockk<Context> {
        every { applicationContext } returns mockk<Application>(relaxed = true)
    }

    private val firstProvider = mockk<PushServiceHandler> {
        every { notificationProvider } returns "FCM"
        coEvery { registerToken(any(), any()) } returns "tokenFCM"
    }

    private val secondProvider = mockk<PushServiceHandler> {
        every { notificationProvider } returns "SECOND"
        coEvery { registerToken(any(), any()) } returns "tokenSecond"
    }

    private val trackingIdsResolver = mockk<TrackingIdsResolver>()

    private val thirdProvider = mockk<PushServiceHandler> {
        every { notificationProvider } returns "THIRD"
        coEvery { registerToken(any(), any()) } returns "tokenThird"
    }

    @Before
    fun setUp() {
        mockkObject(MaestraDI)
        coEvery { trackingIdsResolver.resolve(any()) } returns emptyList()
        every { trackingIdsResolver.hasChanged(any()) } returns false
        every { trackingIdsResolver.markSent(any()) } just runs
        every { MaestraDI.appModule } returns mockk(relaxed = true) {
            every { trackingIdsResolver } returns this@MaestraTest.trackingIdsResolver
        }
        mockkObject(MaestraPreferences)
        mockkObject(PushNotificationManager)
        mockkObject(MaestraEventManager)
        every { MaestraPreferences.pushTokens } returns mapOf(
            "FCM" to PrefPushToken("tokenFCM", 1L),
            "SECOND" to PrefPushToken("tokenSecond", 2L),
            "THIRD" to PrefPushToken("tokenThird", 3L),
        )
        every { PushNotificationManager.isNotificationsEnabled(any()) } returns true
        every { MaestraPreferences.isNotificationEnabled } returns true
        every { MaestraPreferences.instanceId } returns "instanceId"
        every { MaestraPreferences.deviceUuid } returns "deviceUUID"
        every { MaestraPreferences.firstInitializationTime } returns null
        every { MaestraPreferences.firstInitializationTime = any() } just runs
        every { MaestraPreferences.infoUpdatedVersion } returns 1

        Maestra.pushServiceHandlers = listOf(firstProvider, secondProvider, thirdProvider)
    }

    @Test
    fun `updateAppInfo not call appInfoUpdate when no token`() = runTest {
        Maestra.updateAppInfo(context)

        verify(exactly = 0) { MaestraEventManager.appInfoUpdate(context, any()) }
    }

    @Test
    fun `updateAppInfo calls appInfoUpdate when only the tracking ids changed`() = runTest {
        val trackingIds = listOf(TrackingId("google", "38400000-8cf0-11bd-b23e-10b96e40000d"))
        coEvery { trackingIdsResolver.resolve(any()) } returns trackingIds
        every { trackingIdsResolver.hasChanged(trackingIds) } returns true

        Maestra.updateAppInfo(context, PushToken("FCM", "tokenFCM"))

        verify(exactly = 1) { MaestraEventManager.appInfoUpdate(context, any()) }
        verify(exactly = 1) { trackingIdsResolver.markSent(trackingIds) }
    }

    @Test
    fun `updateAppInfo does not call appInfoUpdate when the tracking ids are unchanged`() = runTest {
        val trackingIds = listOf(TrackingId("google", "38400000-8cf0-11bd-b23e-10b96e40000d"))
        coEvery { trackingIdsResolver.resolve(any()) } returns trackingIds
        every { trackingIdsResolver.hasChanged(trackingIds) } returns false

        Maestra.updateAppInfo(context, PushToken("FCM", "tokenFCM"))

        verify(exactly = 0) { MaestraEventManager.appInfoUpdate(context, any()) }
        verify(exactly = 0) { trackingIdsResolver.markSent(any()) }
    }

    @Test
    fun `updateAppInfo not call appInfoUpdate when token not changed`() = runTest {
        Maestra.updateAppInfo(context, PushToken("FCM", "tokenFCM"))

        verify(exactly = 0) { MaestraEventManager.appInfoUpdate(context, any()) }
    }

    @Test
    fun `updateAppInfo not call appInfoUpdate when tokens not provided`() = runTest {
        coEvery { firstProvider.registerToken(context, any()) } returns null
        coEvery { secondProvider.registerToken(context, any()) } returns null
        coEvery { thirdProvider.registerToken(context, any()) } returns null

        Maestra.updateAppInfo(context)

        verify(exactly = 0) { MaestraEventManager.appInfoUpdate(context, any()) }
    }

    @Test
    fun `updateAppInfo call appInfoUpdate when tokens not saved`() = runTest {
        every { MaestraPreferences.pushTokens } returns mapOf()

        Maestra.updateAppInfo(context)

        verify(exactly = 1) {
            MaestraEventManager.appInfoUpdate(
                context,
                UpdateData(
                    isNotificationsEnabled = true,
                    instanceId = "instanceId",
                    version = 1,
                    tokens = listOf(
                        TokenData(token = "tokenFCM", notificationProvider = "FCM"),
                        TokenData(token = "tokenSecond", notificationProvider = "SECOND"),
                        TokenData(token = "tokenThird", notificationProvider = "THIRD"),
                    ),
                    trackingIds = emptyList(),
                )
            )
        }
    }

    @Test
    fun `updateAppInfo call appInfoUpdate when token changed`() = runTest {
        coEvery { firstProvider.registerToken(context, any()) } returns "NEW_TOKEN"

        Maestra.updateAppInfo(context, PushToken("FCM", "NEW_TOKEN"))

        verify(exactly = 1) {
            MaestraEventManager.appInfoUpdate(
                context,
                UpdateData(
                    isNotificationsEnabled = true,
                    instanceId = "instanceId",
                    version = 1,
                    tokens = listOf(
                        TokenData(token = "NEW_TOKEN", notificationProvider = "FCM"),
                        TokenData(token = "tokenSecond", notificationProvider = "SECOND"),
                        TokenData(token = "tokenThird", notificationProvider = "THIRD"),
                    ),
                    trackingIds = emptyList(),
                )
            )
        }
    }

    @Test
    fun `updateAppInfo not call appInfoUpdate when null token provided`() = runTest {
        coEvery { thirdProvider.registerToken(any(), any()) } returns null

        Maestra.updateAppInfo(context)

        verify(exactly = 0) { MaestraEventManager.appInfoUpdate(context, any()) }
    }

    @Test
    fun `updateAppInfo call appInfoUpdate when null and new tokens provided`() = runTest {
        coEvery { thirdProvider.registerToken(any(), any()) } returns null
        coEvery { secondProvider.registerToken(any(), any()) } returns "NEW_TOKEN"

        Maestra.updateAppInfo(context)

        verify(exactly = 1) {
            MaestraEventManager.appInfoUpdate(
                context, UpdateData(
                    isNotificationsEnabled = true,
                    instanceId = "instanceId",
                    version = 1,
                    tokens = listOf(
                        TokenData(token = "tokenFCM", notificationProvider = "FCM"),
                        TokenData(token = "NEW_TOKEN", notificationProvider = "SECOND"),
                        TokenData(token = "tokenThird", notificationProvider = "THIRD"),
                    ),
                    trackingIds = emptyList(),
                )
            )
        }
    }

    @Test
    fun `updateAppInfo call appInfoUpdate when token provided`() = runTest {
        every { MaestraPreferences.pushTokens } returns mapOf()

        Maestra.updateAppInfo(context, PushToken("SECOND", "tokenSecond"))

        verify(exactly = 1) {
            MaestraEventManager.appInfoUpdate(
                context, UpdateData(
                    isNotificationsEnabled = true,
                    instanceId = "instanceId",
                    version = 1,
                    tokens = listOf(
                        TokenData(token = "tokenFCM", notificationProvider = "FCM"),
                        TokenData(token = "tokenSecond", notificationProvider = "SECOND"),
                        TokenData(token = "tokenThird", notificationProvider = "THIRD"),
                    ),
                    trackingIds = emptyList(),
                )
            )
        }
    }

    @Test
    fun `firstInitialization call appInfoUpdate`() = runTest {
        val uuid = UUID.fromString("ffffffff-ffff-ffff-ffff-ffffffffffff")
        mockkStatic(UUID::class)
        try {
            every { UUID.randomUUID() } returns uuid
            coEvery { firstProvider.getAdsIdentification(context) } returns "adsId"
            coEvery { secondProvider.getAdsIdentification(context) } returns "adsId"
            coEvery { thirdProvider.getAdsIdentification(context) } returns "adsId"
            every { MaestraPreferences.pushTokens } returns mapOf()

            Maestra.firstInitialization(context, mockk(relaxed = true))

            verify(exactly = 1) {
                MaestraEventManager.appInstalled(
                    context,
                    InitData(
                        isNotificationsEnabled = true,
                        externalDeviceUUID = "",
                        instanceId = uuid.toString(),
                        version = 0,
                        subscribe = false,
                        installationId = "",
                        ianaTimeZone = null,
                        tokens = listOf(
                            TokenData(token = "tokenFCM", notificationProvider = "FCM"),
                            TokenData(token = "tokenSecond", notificationProvider = "SECOND"),
                            TokenData(token = "tokenThird", notificationProvider = "THIRD"),
                        ),
                        trackingIds = emptyList(),
                    ),
                    any()
                )
            }
        } finally {
            unmockkStatic(UUID::class)
        }
    }

    @Test
    fun `firstInitialization does not override saved first initialization time`() = runTest {
        every { MaestraPreferences.firstInitializationTime } returns "2025-01-10T07:40:00Z"

        Maestra.firstInitialization(context, mockk(relaxed = true))

        verify(exactly = 0) {
            MaestraPreferences.firstInitializationTime = any()
        }
    }

    @Test
    fun `firstInitializationDateTime saved when first initialization time`() = runTest {
        every { MaestraPreferences.firstInitializationTime } returns null

        Maestra.firstInitialization(context, mockk(relaxed = true))

        verify(exactly = 1) {
            MaestraPreferences.firstInitializationTime = any()
        }
    }

    @Test
    fun `getPushTokensSaveDate returns correctly map`() {
        val tokensDate = Maestra.getPushTokensSaveDate()
        assertEquals(
            mapOf(
                "FCM" to 1L,
                "SECOND" to 2L,
                "THIRD" to 3L,
            ), tokensDate
        )
    }

    @Test
    @Suppress("DEPRECATION_ERROR")
    fun `getPushTokenSaveDate returns correctly map`() {
        every { MaestraPreferences.pushTokens } returns mapOf(
            "TEST" to PrefPushToken("tokenThird", 1736502001L)
        )

        val timestamp: Long? = SimpleDateFormat(
            "EEE MMM dd HH:mm:ss zzz yyyy",
            Locale.ENGLISH
        ).parse(Maestra.getPushTokenSaveDate())?.time

        assertEquals(1736502000L, timestamp)
    }

    @Test
    fun `a soft re-init that abandons the awaited config download requests the config once`() {
        val repository = mockk<MobileConfigRepository> { every { abandonAwaitedDownload() } returns true }
        val inAppManager = mockk<InAppMessageManager>(relaxed = true)

        Maestra.restartAwaitedConfigDownload(repository) { inAppManager }

        verify(exactly = 1) { inAppManager.requestConfig() }
    }

    @Test
    fun `a soft re-init requests no config when no download is awaited`() {
        val repository = mockk<MobileConfigRepository> { every { abandonAwaitedDownload() } returns false }

        Maestra.restartAwaitedConfigDownload(repository) { error("resolved without an abandoned download") }
    }

    @Test
    fun `a soft re-init before the config repository exists requests no config`() {
        Maestra.restartAwaitedConfigDownload(null) { error("resolved without an abandoned download") }
    }

    @Test
    fun `a soft re-init requests the abandoned config once after the repository listens again`() {
        val repository = mockk<MobileConfigRepository>(relaxed = true) { every { abandonAwaitedDownload() } returns true }
        val inAppManager = mockk<InAppMessageManager>(relaxed = true)
        val appModule = MaestraDI.appModule
        every { appModule.mobileConfigRepositoryIfCreated } returns repository
        every { appModule.inAppMessageManager } returns inAppManager
        every { MaestraPreferences.resetAppInfoUpdated() } just runs
        mockkObject(DbManager, BackgroundWorkManager)
        val originalScope = Maestra.maestraScope
        try {
            every { DbManager.removeAllEventsFromQueue() } just runs
            every { BackgroundWorkManager.cancelAllWork(any()) } returns mockk()
            setMaestraScope(CoroutineScope(Dispatchers.Unconfined))

            Maestra.softReinitialization(context)

            verify(exactly = 1) { inAppManager.requestConfig() }
            verifyOrder {
                repository.startListening()
                inAppManager.requestConfig()
            }
        } finally {
            setMaestraScope(originalScope)
            unmockkObject(DbManager, BackgroundWorkManager)
        }
    }

    @Test
    fun `a soft re-init lifts delivery pauses`() {
        val deliveryPauseManager = DeliveryPauseManager { Milliseconds(0L) }
        deliveryPauseManager.register(EventType.TrackVisit, AsyncEventSendResult.THROTTLED, deliveryPauseManager.generation)
        val appModule = MaestraDI.appModule
        every { appModule.deliveryPauseManager } returns deliveryPauseManager
        every { MaestraPreferences.resetAppInfoUpdated() } just runs
        mockkObject(DbManager, BackgroundWorkManager)
        val originalScope = Maestra.maestraScope
        try {
            every { DbManager.removeAllEventsFromQueue() } just runs
            every { BackgroundWorkManager.cancelAllWork(any()) } returns mockk()
            setMaestraScope(CoroutineScope(Dispatchers.Unconfined))

            Maestra.softReinitialization(context)

            assertNull(deliveryPauseManager.remainingPause(EventType.TrackVisit))
        } finally {
            setMaestraScope(originalScope)
            unmockkObject(DbManager, BackgroundWorkManager)
        }
    }
}
