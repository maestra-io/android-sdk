package io.maestra.mobile_sdk

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert
import org.junit.Test

class DeviceUuidSingleUnitTest {

    @Test
    fun subscribe_isCorrectReturn() {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        var result = ""

        Maestra.subscribeDeviceUuid { deviceUuid ->
            result = deviceUuid
            println(deviceUuid)
        }

        val configs = MaestraConfiguration.Builder(appContext, "epi.example.com", "some").build()

        setDatabaseTestMode(true)
        Maestra.init(appContext, configs, listOf())

        Thread.sleep(10000)

        Assert.assertEquals(true, result.isUuid())
    }

    @Test
    fun unsubscribe_isCorrect() {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        var result = ""

        val subscribeId = Maestra.subscribeDeviceUuid { deviceUuid -> result = deviceUuid }

        Maestra.disposeDeviceUuidSubscription(subscribeId)

        Thread.sleep(3000)

        val configs = MaestraConfiguration.Builder(appContext, "example.com", "someEndpoint").build()

        setDatabaseTestMode(true)
        Maestra.init(appContext, configs, listOf())

        Thread.sleep(5000)

        Assert.assertEquals("", result)
    }

    @Test
    fun wrongUnsubscribe_isCorrect() {
        Maestra.disposeDeviceUuidSubscription("wrong_subscribe")
        Maestra.disposeDeviceUuidSubscription("")

        setDatabaseTestMode(true)
        initCoreComponents()
    }

    @After
    fun clear() {
        clearPreferences()
    }
}
