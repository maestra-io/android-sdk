package io.maestra.mobile_sdk

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.AfterClass
import org.junit.Assert
import org.junit.BeforeClass
import org.junit.Test

class FmsTokenRepeatedUnitTest {

    companion object {
        @BeforeClass
        @JvmStatic
        fun init() {
            val appContext = InstrumentationRegistry.getInstrumentation().targetContext
            val configs = MaestraConfiguration.Builder(appContext, "epi.example.com", "some").build()
            setDatabaseTestMode(true)
            Maestra.init(appContext, configs, listOf())
        }

        @AfterClass
        @JvmStatic
        fun clear() {
            clearPreferences()
        }
    }

    @Test
    fun secondaryGetting_isCorrect() {
        var result: String? = ""

        Thread.sleep(5000)

        Maestra.subscribePushToken { pushToken ->
            result = pushToken
        }

        Thread.sleep(3000)

        Assert.assertEquals(true, result?.isUuid() ?: true)
    }
}
