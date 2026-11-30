package io.maestra.maestra_firebase

import com.google.firebase.messaging.RemoteMessage
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.*
import org.junit.Test

class MaestraFirebaseTest {

    private val remoteMessageWithData = mockk<RemoteMessage>()
    private val remoteMessageWithoutData = mockk<RemoteMessage>()
    private val remoteMessageWithoutTitle = mockk<RemoteMessage>()

    init {
        every { remoteMessageWithData.data } returns mapOf(
            "uniqueKey" to "any-value1",
            "title" to "any-value2",
            "message" to "any-value3",
            "imageUrl" to "any-value4",
            "buttons" to "any-value5",
            "clickUrl" to "any-value6",
            "payload" to "any-value7"
        )
        every { remoteMessageWithoutData.data } returns emptyMap()
        every { remoteMessageWithoutTitle.data } returns mapOf(
            "uniqueKey" to "any-value1",
            "message" to "any-value3",
            "imageUrl" to "any-value4",
            "buttons" to "any-value5",
            "clickUrl" to "any-value6",
            "payload" to "any-value7"
        )
    }

    @Test
    fun `isMaestraPush returns true when remote message contains maestra data`() {
        val isMaestraPush = MaestraFirebase.isMaestraPush(remoteMessageWithData)
        assertTrue(isMaestraPush)
    }

    @Test
    fun `isMaestraPush returns false when remote message does not contain maestra data`() {
        val isMaestraPush = MaestraFirebase.isMaestraPush(remoteMessageWithoutData)
        assertFalse(isMaestraPush)
    }

    @Test
    fun `convertToMaestraRemoteMessage returns non-null MaestraRemoteMessage for valid data`() {
        val maestraRemoteMessage =
            MaestraFirebase.convertToMaestraRemoteMessage(remoteMessageWithData)
        assertNotNull(maestraRemoteMessage)
        assertEquals("any-value1", maestraRemoteMessage?.uniqueKey)
    }

    @Test
    fun `convertToMaestraRemoteMessage returns null for invalid or no data`() {
        val maestraRemoteMessage =
            MaestraFirebase.convertToMaestraRemoteMessage(remoteMessageWithoutData)
        assertNull(maestraRemoteMessage)
    }

    @Test
    fun `convertToMaestraRemoteMessage returns non null for remote message without title`() {
        val maestraRemoteMessage =
            MaestraFirebase.convertToMaestraRemoteMessage(remoteMessageWithoutTitle)
        assertNotNull(maestraRemoteMessage)
        assertEquals("", maestraRemoteMessage?.title)
    }
}
