package io.maestra.mobile_sdk

import io.maestra.mobile_sdk.repository.LegacyKeys
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Pins the names that must survive the SDK rename: what goes over the wire (backend contract) and where pre-rename SDK versions stored data on the device.
 */
internal class WireAndLegacyNamesTest {

    @Test
    fun `wire protocol names match the backend contract`() {
        assertEquals("customerId", WireProtocol.IDS_CUSTOMER_ID_KEY)
        assertEquals("internal", WireProtocol.PROMOTION_TYPE_INTERNAL)
    }

    @Test
    fun `legacy storage names match what released SDK versions wrote`() {
        assertEquals("mindbox_db", LegacyKeys.DATABASE_NAME)
        assertEquals("mindbox_events_table", LegacyKeys.EVENTS_TABLE_NAME)
        assertEquals("mindbox_configuration_table", LegacyKeys.CONFIGURATION_TABLE_NAME)
        assertEquals("mindbox_webview_local_state", LegacyKeys.WEBVIEW_LOCAL_STATE_FILE_NAME)
        assertEquals("MindboxBackgroundWorkManager-", LegacyKeys.BACKGROUND_WORK_TAG_PREFIX)
        assertEquals("MindboxNotificationWorkManager-", LegacyKeys.NOTIFICATION_WORK_TAG_PREFIX)
    }
}
