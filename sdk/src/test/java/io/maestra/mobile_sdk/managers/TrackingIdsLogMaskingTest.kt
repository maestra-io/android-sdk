package io.maestra.mobile_sdk.managers

import android.content.Context
import io.maestra.mobile_sdk.logger.MaestraLoggerImpl
import io.maestra.mobile_sdk.models.Event
import io.maestra.mobile_sdk.models.EventType
import io.maestra.mobile_sdk.models.MaestraRequest
import io.maestra.mobile_sdk.models.withMaskedTrackingIds
import io.maestra.mobile_sdk.network.MaestraServiceGenerator
import io.maestra.mobile_sdk.repository.MaestraDatabase
import io.maestra.mobile_sdk.services.BackgroundWorkManager
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.runs
import io.mockk.unmockkAll
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val GOOGLE_VALUE = "38400000-8cf0-11bd-b23e-10b96e40000d"
private const val MASKED_GOOGLE_VALUE = "38400000-****-****-****-************"
private const val IDS_BODY = """{"instanceId":"i","ids":[{"type":"google","value":"$GOOGLE_VALUE"}]}"""
private const val REQUEST_URL = "https://api.example.com/v3/operations/async"

class TrackingIdsLogMaskingTest {

    private val logged = mutableListOf<String>()

    @Before
    fun setUp() {
        mockkObject(MaestraLoggerImpl)
        every { MaestraLoggerImpl.d(any(), capture(logged)) } just runs
        every { MaestraLoggerImpl.i(any(), capture(logged)) } just runs
        every { MaestraLoggerImpl.e(any(), capture(logged)) } just runs
        every { MaestraLoggerImpl.e(any(), capture(logged), any()) } just runs
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    private fun assertOnlyMaskedValueIsLogged() {
        assertTrue(logged.joinToString("\n"), logged.any { MASKED_GOOGLE_VALUE in it })
        assertFalse(logged.joinToString("\n"), logged.any { GOOGLE_VALUE in it })
    }

    @Test
    fun `withMaskedTrackingIds keeps only the first group of each identifier readable`() {
        val body = """{"instanceId":"i","ids":[""" +
            """{"type":"google","value":"38400000-8cf0-11bd-b23e-10b96e40000d"},""" +
            """{"type":"huawei","value":"1a2b3c4d-5e6f-7081-92a3-b4c5d6e7f809"}]}"""

        assertEquals(
            """{"instanceId":"i","ids":[""" +
                """{"type":"google","value":"38400000-****-****-****-************"},""" +
                """{"type":"huawei","value":"1a2b3c4d-****-****-****-************"}]}""",
            body.withMaskedTrackingIds(),
        )
    }

    @Test
    fun `withMaskedTrackingIds leaves a body without identifiers untouched`() {
        assertEquals("""{"instanceId":"i"}""", """{"instanceId":"i"}""".withMaskedTrackingIds())
        assertEquals("""{"ids":[]}""", """{"ids":[]}""".withMaskedTrackingIds())
        assertEquals("""{"ids":{"website":"1"}}""", """{"ids":{"website":"1"}}""".withMaskedTrackingIds())
        assertEquals("not json", "not json".withMaskedTrackingIds())
    }

    @Test
    fun `the logged request body has the tracking ids masked`() {
        val body = mockk<JSONObject>()
        every { body.toString() } returns IDS_BODY
        val request = MaestraRequest(
            fullUrl = REQUEST_URL,
            configuration = mockk(relaxed = true),
            jsonRequest = body,
        )

        MaestraServiceGenerator(mockk(relaxed = true)).addToRequestQueue(request)

        assertOnlyMaskedValueIsLogged()
    }

    @Test
    fun `the request as Volley prints it carries neither the body nor the listeners`() {
        val body = mockk<JSONObject>()
        every { body.toString() } returns IDS_BODY
        val request = MaestraRequest(
            fullUrl = REQUEST_URL,
            configuration = mockk(relaxed = true),
            jsonRequest = body,
            listener = {},
            errorsListener = {},
        )

        assertEquals("MaestraRequest(methodType=1, fullUrl=$REQUEST_URL)", request.toString())
    }

    @Test
    fun `the event that failed to be written to the database is logged with the tracking ids masked`() {
        val database = mockk<MaestraDatabase>()
        every { database.eventsDao().insert(any()) } throws IllegalStateException("database is closed")
        mockkObject(BackgroundWorkManager)
        every { BackgroundWorkManager.startOneTimeService(any()) } just runs
        val databaseField = DbManager::class.java.getDeclaredField("maestraDb").apply { isAccessible = true }
        val originalDatabase = databaseField.get(DbManager)
        databaseField.set(DbManager, database)

        try {
            DbManager.addEventToQueue(mockk<Context>(), Event(eventType = EventType.AppInstalled, body = IDS_BODY))
        } finally {
            databaseField.set(DbManager, originalDatabase)
        }

        assertOnlyMaskedValueIsLogged()
    }
}
