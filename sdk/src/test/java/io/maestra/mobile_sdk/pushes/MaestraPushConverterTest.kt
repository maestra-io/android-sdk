package io.maestra.mobile_sdk.pushes

import org.junit.Assert.*
import org.junit.Test

class MaestraPushConverterTest {

    private val converter = TestMaestraPushConverter()

    @Test
    fun `isMaestraPush returns false if data is empty`() {
        val data = mapOf<String, String>()

        assertFalse(converter.isMaestraPush(TestRemoteMessage(data)))
        assertFalse(converter.isMaestraPush(data))
    }

    @Test
    fun `isMaestraPush returns false if data doesn't contain unique key`() {
        val data = mapOf(
            "key1" to "value1",
            "key2" to "value2"
        )

        assertFalse(converter.isMaestraPush(TestRemoteMessage(data)))
        assertFalse(converter.isMaestraPush(data))
    }

    @Test
    fun `isMaestraPush returns true if data contains unique key`() {
        val data = mapOf(
            "uniqueKey" to "test-unique-key",
            "key1" to "value1"
        )

        assertTrue(converter.isMaestraPush(TestRemoteMessage(data)))
        assertTrue(converter.isMaestraPush(data))
    }

    @Test
    fun `isMaestraPush returns true if data contains all required fields`() {
        val data = mapOf(
            "uniqueKey" to "test-unique-key",
            "title" to "Test Title",
            "message" to "Test Message",
            "buttons" to """[
                {
                    "uniqueKey": "00000000-0000-0000-0000-000000000000",
                    "text": "TEXT",
                    "url": "https://www.google.com"
                }
            ]""",
            "clickUrl" to "https://test.com",
            "imageUrl" to "https://test.com/image.jpg",
            "payload" to "test-payload"
        )

        assertTrue(converter.isMaestraPush(TestRemoteMessage(data)))
        assertTrue(converter.isMaestraPush(data))
    }

    @Test
    fun `isMaestraPush returns true with valid buttons JSON`() {
        val data = mapOf(
            "uniqueKey" to "test-unique-key",
            "buttons" to """[
                {
                    "uniqueKey": "00000000-0000-0000-0000-000000000000",
                    "text": "TEXT",
                    "url": "https://www.google.com"
                }
            ]"""
        )

        assertTrue(converter.isMaestraPush(TestRemoteMessage(data)))
        assertTrue(converter.isMaestraPush(data))
    }

    @Test
    fun `isMaestraPush returns false if unique key is empty`() {
        val data = mapOf(
            "uniqueKey" to "",
            "key1" to "value1"
        )

        assertFalse(converter.isMaestraPush(TestRemoteMessage(data)))
        assertFalse(converter.isMaestraPush(data))
    }

    @Test
    fun `convertToMaestraRemoteMessage returns null for null input`() {
        assertNull(converter.convertToMaestraRemoteMessage(null as TestRemoteMessage?))
    }

    @Test
    fun `convertToMaestraRemoteMessage returns null for empty data`() {
        val data = mapOf<String, String>()
        assertNull(converter.convertToMaestraRemoteMessage(TestRemoteMessage(data)))
        assertNull(converter.convertToMaestraRemoteMessage(data))
    }

    @Test
    fun `convertToMaestraRemoteMessage returns null for data without unique key`() {
        val data = mapOf(
            "key1" to "value1",
            "key2" to "value2"
        )
        assertNull(converter.convertToMaestraRemoteMessage(TestRemoteMessage(data)))
        assertNull(converter.convertToMaestraRemoteMessage(data))
    }

    @Test
    fun `convertToMaestraRemoteMessage returns null for empty unique key`() {
        val data = mapOf(
            "uniqueKey" to "",
            "key1" to "value1"
        )
        assertNull(converter.convertToMaestraRemoteMessage(TestRemoteMessage(data)))
        assertNull(converter.convertToMaestraRemoteMessage(data))
    }

    @Test
    fun `convertToMaestraRemoteMessage returns valid object with minimal data`() {
        val data = mapOf(
            "uniqueKey" to "test-unique-key"
        )

        val result = converter.convertToMaestraRemoteMessage(data)
        assertNotNull(result)
        assertEquals("test-unique-key", result?.uniqueKey)
        assertEquals("", result?.title)
        assertEquals("", result?.description)
        assertTrue(result?.pushActions?.isEmpty() ?: false)
        assertNull(result?.pushLink)
        assertNull(result?.imageUrl)
        assertNull(result?.payload)
    }

    @Test
    fun `convertToMaestraRemoteMessage returns valid object with full data`() {
        val data = mapOf(
            "uniqueKey" to "test-unique-key",
            "title" to "Test Title",
            "message" to "Test Message",
            "buttons" to """[
                {
                    "uniqueKey": "00000000-0000-0000-0000-000000000000",
                    "text": "TEXT",
                    "url": "https://www.google.com"
                }
            ]""",
            "clickUrl" to "https://test.com",
            "imageUrl" to "https://test.com/image.jpg",
            "payload" to "test-payload"
        )

        val result = converter.convertToMaestraRemoteMessage(data)
        assertNotNull(result)
        assertEquals("test-unique-key", result?.uniqueKey)
        assertEquals("Test Title", result?.title)
        assertEquals("Test Message", result?.description)
        assertEquals(1, result?.pushActions?.size)
        assertEquals("https://test.com", result?.pushLink)
        assertEquals("https://test.com/image.jpg", result?.imageUrl)
        assertEquals("test-payload", result?.payload)

        val button = result?.pushActions?.first()
        assertNotNull(button)
        assertEquals("00000000-0000-0000-0000-000000000000", button?.uniqueKey)
        assertEquals("TEXT", button?.text)
        assertEquals("https://www.google.com", button?.url)
    }

    @Test
    fun `convertToMaestraRemoteMessage returns same object with full data`() {
        val data = mapOf(
            "uniqueKey" to "test-unique-key",
            "title" to "Test Title",
            "message" to "Test Message",
            "buttons" to """[
                {
                    "uniqueKey": "00000000-0000-0000-0000-000000000000",
                    "text": "TEXT",
                    "url": "https://www.google.com"
                }
            ]""",
            "clickUrl" to "https://test.com",
            "imageUrl" to "https://test.com/image.jpg",
            "payload" to "test-payload"
        )

        val result1 = converter.convertToMaestraRemoteMessage(data)
        val result2 = converter.convertToMaestraRemoteMessage(TestRemoteMessage(data))
        assertEquals(result1, result2)
        assertNotNull(result1)
    }

    @Test
    fun `convertToMaestraRemoteMessage handles invalid buttons JSON`() {
        val data = mapOf(
            "uniqueKey" to "test-unique-key",
            "buttons" to "invalid json"
        )

        val result = converter.convertToMaestraRemoteMessage(data)
        assertNotNull(result)
        assertEquals("test-unique-key", result?.uniqueKey)
        assertTrue(result?.pushActions?.isEmpty() ?: false)
    }

    @Test
    fun `convertToMaestraRemoteMessage returns valid object with empty buttons array`() {
        val data = mapOf(
            "uniqueKey" to "test-unique-key",
            "buttons" to "[]"
        )

        val result = converter.convertToMaestraRemoteMessage(data)
        assertNotNull(result)
        assertEquals("test-unique-key", result?.uniqueKey)
        assertTrue(result?.pushActions?.isEmpty() ?: false)
    }

    @Test
    fun `convertToMaestraRemoteMessage returns valid object with single button`() {
        val data = mapOf(
            "uniqueKey" to "test-unique-key",
            "buttons" to """[
                {
                    "uniqueKey": "00000000-0000-0000-0000-000000000000",
                    "text": "First Button",
                    "url": "https://www.google.com"
                }
            ]"""
        )

        val result = converter.convertToMaestraRemoteMessage(data)
        assertNotNull(result)
        assertEquals("test-unique-key", result?.uniqueKey)
        assertEquals(1, result?.pushActions?.size)

        val button = result?.pushActions?.first()
        assertNotNull(button)
        assertEquals("00000000-0000-0000-0000-000000000000", button?.uniqueKey)
        assertEquals("First Button", button?.text)
        assertEquals("https://www.google.com", button?.url)
    }

    @Test
    fun `convertToMaestraRemoteMessage returns valid object with multiple buttons`() {
        val data = mapOf(
            "uniqueKey" to "test-unique-key",
            "buttons" to """[
                {
                    "uniqueKey": "00000000-0000-0000-0000-000000000000",
                    "text": "First Button",
                    "url": "https://www.google.com"
                },
                {
                    "uniqueKey": "11111111-1111-1111-1111-111111111111",
                    "text": "Second Button",
                    "url": "https://www.example.com"
                }
            ]"""
        )

        val result = converter.convertToMaestraRemoteMessage(data)
        assertNotNull(result)
        assertEquals("test-unique-key", result?.uniqueKey)
        assertEquals(2, result?.pushActions?.size)

        val firstButton = result?.pushActions?.first()
        assertNotNull(firstButton)
        assertEquals("00000000-0000-0000-0000-000000000000", firstButton?.uniqueKey)
        assertEquals("First Button", firstButton?.text)
        assertEquals("https://www.google.com", firstButton?.url)

        val secondButton = result?.pushActions?.last()
        assertNotNull(secondButton)
        assertEquals("11111111-1111-1111-1111-111111111111", secondButton?.uniqueKey)
        assertEquals("Second Button", secondButton?.text)
        assertEquals("https://www.example.com", secondButton?.url)
    }

    @Test
    fun `convertToMaestraRemoteMessage handles buttons with missing optional fields`() {
        val data = mapOf(
            "uniqueKey" to "test-unique-key",
            "buttons" to """[
                {
                    "uniqueKey": "00000000-0000-0000-0000-000000000000",
                    "text": "Button without URL"
                }
            ]"""
        )

        val result = converter.convertToMaestraRemoteMessage(data)
        assertNotNull(result)
        assertEquals("test-unique-key", result?.uniqueKey)
        assertEquals(1, result?.pushActions?.size)

        val button = result?.pushActions?.first()
        assertNotNull(button)
        assertEquals("00000000-0000-0000-0000-000000000000", button?.uniqueKey)
        assertEquals("Button without URL", button?.text)
        assertNull(button?.url)
    }

    @Test
    fun `convertToMaestraRemoteMessage handles invalid button data`() {
        val data = mapOf(
            "uniqueKey" to "test-unique-key",
            "buttons" to """[
                {
                    "text": "Button without uniqueKey"
                }
            ]"""
        )

        val result = converter.convertToMaestraRemoteMessage(data)
        assertNotNull(result)
        assertEquals("test-unique-key", result?.uniqueKey)
        assertTrue(result!!.pushActions.size == 1)
    }

    data class TestRemoteMessage(val data: Map<String, String> = mapOf())

    class TestMaestraPushConverter : MaestraPushConverter<TestRemoteMessage>() {
        override fun TestRemoteMessage.pushData(): Map<String, String> = data
    }
}
