package io.maestra.mobile_sdk.utils

import io.maestra.mobile_sdk.di.MaestraDI
import io.maestra.mobile_sdk.di.modules.AppModule
import io.maestra.mobile_sdk.models.convertToIso8601String
import io.maestra.mobile_sdk.models.toTimestamp
import io.maestra.mobile_sdk.pushes.PrefPushToken
import io.maestra.mobile_sdk.repository.MaestraPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import io.mockk.*
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test

class MigrationManagerTest {

    @Before
    fun setUp() {
        mockkObject(MaestraPreferences)
        mockkObject(MaestraDI)
        val appModule = mockk<AppModule>(relaxed = true)
        every { appModule.gson } returns Gson()
        every { MaestraDI.appModule } returns appModule
    }

    @Test
    fun `run method properly updates MaestraPreferences shownInApps`() = runTest {
        val gson: Gson = mockk()
        val oldShownInAppIds = setOf("app1", "app2")
        val oldShownInAppIdsString = Gson().toJson(oldShownInAppIds)
        val expectedNewShownInApps = mapOf("app2" to 0L, "app1" to 0L)
        val expectedNewMapString = Gson().toJson(expectedNewShownInApps)
        val expectedShownInappsWithListShown = mapOf("app2" to listOf(0L), "app1" to listOf(0L))
        val expectedShownInappsWithListShowString = Gson().toJson(expectedShownInappsWithListShown)
        every {
            MaestraPreferences.shownInAppIds
        } returns oldShownInAppIdsString
        every { MaestraPreferences.shownInApps } returns expectedNewMapString
        every { MaestraPreferences.shownInApps = any() } just runs
        every {
            gson.fromJson<String>(
                MaestraPreferences.shownInAppIds,
                object : TypeToken<HashSet<String>>() {}.type
            ) ?: emptySet<String>()
        } returns oldShownInAppIds
        every {
            gson.toJson(
                expectedNewShownInApps,
                object : TypeToken<HashMap<String, List<Long>>>() {}.type
            )
        } returns expectedNewMapString

        val mm = MigrationManager(mockk())
        every { MaestraPreferences.versionCode } returns 2
        mm.migrateAll()
        coVerify(exactly = 1) {
            MaestraPreferences.shownInApps = expectedNewMapString
        }
        coVerify(exactly = 1) {
            MaestraPreferences.shownInApps = expectedShownInappsWithListShowString
        }
    }

    @Test
    fun `version2150 saves minimum push token timestamp as first initialization time`() = runTest {
        val expectedTimestamp = 1000L
        every { MaestraPreferences.versionCode } returns 3
        every { MaestraPreferences.firstInitializationTime } returns null
        every { MaestraPreferences.pushTokens } returns mapOf(
            "FCM" to PrefPushToken("tokenFCM", expectedTimestamp),
            "SECOND" to PrefPushToken("tokenSecond", 2000L),
        )
        every { MaestraPreferences.firstInitializationTime = any() } just runs
        every { MaestraPreferences.versionCode = any() } just runs

        MigrationManager(mockk()).migrateAll()

        verify(exactly = 1) {
            MaestraPreferences.firstInitializationTime = expectedTimestamp
                .toTimestamp()
                .convertToIso8601String()
        }
    }

    @Test
    fun `version2150 does not override existing first initialization time`() = runTest {
        every { MaestraPreferences.versionCode } returns 3
        every { MaestraPreferences.firstInitializationTime } returns "2025-01-10T07:40:00Z"
        every { MaestraPreferences.versionCode = any() } just runs

        MigrationManager(mockk()).migrateAll()

        verify(exactly = 0) {
            MaestraPreferences.firstInitializationTime = any()
        }
    }

    @Test
    fun `version2150 uses current time when no push tokens available`() = runTest {
        every { MaestraPreferences.versionCode } returns 3
        every { MaestraPreferences.firstInitializationTime } returns null
        every { MaestraPreferences.pushTokens } returns emptyMap()
        every { MaestraPreferences.firstInitializationTime = any() } just runs
        every { MaestraPreferences.versionCode = any() } just runs

        MigrationManager(mockk()).migrateAll()

        verify(exactly = 1) {
            MaestraPreferences.firstInitializationTime = any()
        }
    }

    @Test
    fun `version2150 filters out zero push token timestamps`() = runTest {
        val expectedTimestamp = 5000L
        every { MaestraPreferences.versionCode } returns 3
        every { MaestraPreferences.firstInitializationTime } returns null
        every { MaestraPreferences.pushTokens } returns mapOf(
            "FCM" to PrefPushToken("tokenFCM", 0L),
            "SECOND" to PrefPushToken("tokenSecond", expectedTimestamp),
        )
        every { MaestraPreferences.firstInitializationTime = any() } just runs
        every { MaestraPreferences.versionCode = any() } just runs

        MigrationManager(mockk()).migrateAll()

        verify(exactly = 1) {
            MaestraPreferences.firstInitializationTime = expectedTimestamp
                .toTimestamp()
                .convertToIso8601String()
        }
    }
}
