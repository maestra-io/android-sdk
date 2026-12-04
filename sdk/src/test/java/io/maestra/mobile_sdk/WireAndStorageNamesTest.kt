package io.maestra.mobile_sdk

import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import io.maestra.mobile_sdk.managers.DbManager
import io.maestra.mobile_sdk.managers.SharedPreferencesManager
import io.maestra.mobile_sdk.models.Timestamp
import io.maestra.mobile_sdk.repository.LegacyStorageMigration
import io.maestra.mobile_sdk.repository.MaestraPreferences
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Pins the names that released SDK versions depend on: what goes over the wire (backend contract),
 * where the SDK keeps its state on the device, and the manifest key host apps declare. Renaming any
 * of them silently drops that state (in-app show history and frequency, device id, queued events)
 * on upgrade, so a change here needs a migration.
 */
@RunWith(RobolectricTestRunner::class)
internal class WireAndStorageNamesTest {

    private lateinit var preferences: SharedPreferences

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        preferences = context.getSharedPreferences("preferences", Context.MODE_PRIVATE)
        preferences.edit().clear().commit()
        // The manager is a process-wide singleton that may still hold a previous test's Application file.
        SharedPreferencesManager::class.java.getDeclaredField("preferences").apply {
            isAccessible = true
            set(null, preferences)
        }
    }

    @Test
    fun `wire protocol names match the backend contract`() {
        assertEquals("customerId", WireProtocol.IDS_CUSTOMER_ID_KEY)
    }

    @Test
    fun `database names match what released SDK versions created`() {
        assertEquals("maestra_db", DbManager.DATABASE_NAME)
        assertEquals("maestra_events_table", DbManager.EVENTS_TABLE_NAME)
        assertEquals("maestra_configuration_table", DbManager.CONFIGURATION_TABLE_NAME)
    }

    @Test
    fun `legacy database manifest key matches the documented one`() {
        assertEquals("io.maestra.sdk.LEGACY_DATABASE_NAME", LegacyStorageMigration.LEGACY_DATABASE_NAME_META_DATA_KEY)
    }

    @Test
    fun `in-app show history, frequency, visit count and device ids written by released versions are read back`() {
        preferences.edit()
            .putString("SHOWN_IDS", "[\"inapp-1\"]")
            .putString("key_inapp_metadata", """{"inapp-1":[1700000000000]}""")
            .putLong("key_last_inapp_change_state_time", 1_700_000_000_000L)
            .putInt("key_user_visit_count", 7)
            .putString("key_device_uuid", "device-uuid")
            .putString("key_instance_id", "instance-id")
            .commit()

        assertEquals("[\"inapp-1\"]", MaestraPreferences.shownInAppIds)
        assertEquals("""{"inapp-1":[1700000000000]}""", MaestraPreferences.shownInApps)
        assertEquals(Timestamp(1_700_000_000_000L), MaestraPreferences.lastInappChangeStateTime)
        assertEquals(7, MaestraPreferences.userVisitCount)
        assertEquals("device-uuid", MaestraPreferences.deviceUuid)
        assertEquals("instance-id", MaestraPreferences.instanceId)
    }
}
