package io.maestra.mobile_sdk.managers

import io.maestra.mobile_sdk.pushes.PushServiceHandler
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrackingIdTypesOfTest {

    private fun handler(trackingIdType: String?): PushServiceHandler =
        mockk<PushServiceHandler>().also { every { it.trackingIdType } returns trackingIdType }

    private val firebase = handler("google")
    private val otherVendor = handler("other_vendor")
    private val noTrackingIdProvider = handler(null)

    @Test
    fun `nothing passed to init yet leaves the configuration unknown`() {
        assertNull(trackingIdTypesOf(configured = emptyList(), live = emptyList()))
    }

    @Test
    fun `every passed push service with a tracking id is configured`() {
        val types = trackingIdTypesOf(configured = listOf(firebase, otherVendor, noTrackingIdProvider), live = emptyList())

        assertEquals(setOf("google", "other_vendor"), types)
    }

    @Test
    fun `an integration whose only provider has no tracking id configures no tracking id types`() {
        val types = trackingIdTypesOf(configured = listOf(noTrackingIdProvider), live = listOf(noTrackingIdProvider))

        assertEquals(emptySet<String>(), types)
    }

    @Test
    fun `a service filtered out as unavailable at startup stays configured`() {
        val types = trackingIdTypesOf(configured = listOf(firebase), live = emptyList())

        assertEquals(setOf("google"), types)
    }

    @Test
    fun `a live handler counts even if it came from another init call`() {
        // initPushServices and init passed different lists; handlers were built from the second one.
        val types = trackingIdTypesOf(configured = listOf(firebase), live = listOf(firebase, otherVendor))

        assertEquals(setOf("google", "other_vendor"), types)
    }
}
