package io.maestra.mobile_sdk.inapp.data.managers

import io.maestra.mobile_sdk.managers.RequestPermissionManagerImpl
import io.maestra.mobile_sdk.repository.MaestraPreferences
import io.mockk.*
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class RequestPermissionManagerTest {

    @Before
    fun setUp() {
        mockkObject(MaestraPreferences)
    }

    private val requestPermissionManager = RequestPermissionManagerImpl()

    @Test
    fun `increaseRequestCounter increments the counter by 1`() {
        val previousRequestCount = 0
        val newRequestCount = 1

        every {
            MaestraPreferences.requestPermissionCount = any()
        } just runs
        every {
            MaestraPreferences.requestPermissionCount
        } returns previousRequestCount

        requestPermissionManager.increaseRequestCounter()

        verify(exactly = 1) {
            MaestraPreferences.requestPermissionCount = newRequestCount
        }
    }

    @Test
    fun `decreaseRequestCounter decrements the counter by 1 when it is greater than 0`() {
        val previousRequestCount = 1
        val newRequestCount = 0

        every {
            MaestraPreferences.requestPermissionCount = any()
        } just runs
        every {
            MaestraPreferences.requestPermissionCount
        } returns previousRequestCount

        requestPermissionManager.decreaseRequestCounter()

        verify(exactly = 1) {
            MaestraPreferences.requestPermissionCount = newRequestCount
        }
    }

    @Test
    fun `decreaseRequestCounter does nothing when the counter is 0`() {
        val previousRequestCount = 0

        every {
            MaestraPreferences.requestPermissionCount = any()
        } just runs
        every {
            MaestraPreferences.requestPermissionCount
        } returns previousRequestCount

        requestPermissionManager.decreaseRequestCounter()

        verify(exactly = 0) {
            MaestraPreferences.requestPermissionCount = any()
        }
    }

    @Test
    fun `getCounterValue returns the current value of the counter`() {
        every { MaestraPreferences.requestPermissionCount } returns 5

        val result = requestPermissionManager.getRequestCount()

        assertEquals(5, result)
    }
}
