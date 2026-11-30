package io.maestra.mobile_sdk.managers

import io.maestra.mobile_sdk.repository.MaestraPreferences
import io.mockk.*
import io.mockk.junit4.MockKRule
import org.junit.Before
import org.junit.Rule

import org.junit.Test

internal class UserVisitManagerTest {

    @get:Rule
    val rule = MockKRule(this)

    @Before
    fun onTestStart() {
        mockkObject(MaestraPreferences)
    }

    private val userVisitManager = UserVisitManagerImpl()

    @Test
    fun `save user visit count when visit count more than 0`() {
        val previousUserCount = 1
        val newUserCount = 2
        every {
            MaestraPreferences.userVisitCount = any()
        } just runs
        every {
            MaestraPreferences.userVisitCount
        } returns previousUserCount
        userVisitManager.saveUserVisit()
        verify(exactly = 1) {
            MaestraPreferences.userVisitCount = newUserCount
        }
    }

    @Test
    fun `save user visit count when visit count equals 0 and initialization is first`() {
        val previousUserCount = 0
        val newUserCount = 1
        every {
            MaestraPreferences.userVisitCount = any()
        } just runs
        every {
            MaestraPreferences.isFirstInitialize
        } returns true
        every {
            MaestraPreferences.userVisitCount
        } returns previousUserCount
        userVisitManager.saveUserVisit()
        verify(exactly = 1) {
            MaestraPreferences.userVisitCount = newUserCount
        }
    }

    @Test
    fun `save user visit count when visit count equals 0 and initialization is not first`() {
        val previousUserCount = 0
        val newUserCount = 2
        every {
            MaestraPreferences.userVisitCount = any()
        } just runs
        every {
            MaestraPreferences.isFirstInitialize
        } returns false
        every {
            MaestraPreferences.userVisitCount
        } returns previousUserCount
        userVisitManager.saveUserVisit()
        verify(exactly = 1) {
            MaestraPreferences.userVisitCount = newUserCount
        }
    }
}
