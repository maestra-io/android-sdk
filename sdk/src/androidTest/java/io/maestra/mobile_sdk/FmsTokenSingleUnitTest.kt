package io.maestra.mobile_sdk

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert
import org.junit.Test

class FmsTokenSingleUnitTest {

    @Test
    fun subscribe_isCorrectReturn() {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        var result: String? = ""

        Maestra.subscribePushToken { pushToken ->
            result = pushToken
        }

        val configs = MaestraConfiguration.Builder(appContext, "epi.example.com", "some").build()

        setDatabaseTestMode(true)
        Maestra.init(appContext, configs, listOf())

        Thread.sleep(10000)

        Assert.assertEquals(true, result?.isUuid() ?: true)
    }

    @Test
    fun unsubscribe_isCorrect() {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        var result: String? = ""

        val subscribeId = Maestra.subscribePushToken { pushToken ->
            result = pushToken
        }

        Maestra.disposePushTokenSubscription(subscribeId)

        Thread.sleep(3000)

        val configs = MaestraConfiguration.Builder(appContext, "example.com", "someEndpoint")
            .build()

        setDatabaseTestMode(true)
        Maestra.init(appContext, configs, listOf())

        Thread.sleep(5000)

        Assert.assertEquals("", result)
    }

    @Test
    fun wrongUnsubscribe_isCorrect() {
        Maestra.disposePushTokenSubscription("wrong_subscribe")
        Maestra.disposePushTokenSubscription("")

        setDatabaseTestMode(true)
        initCoreComponents()
    }

    @After
    fun clear() {
        clearPreferences()
    }
}
