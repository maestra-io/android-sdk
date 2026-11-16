package io.maestra.mobile_sdk.models.operation.response

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

internal class PromotionTypeResponseTest {

    private val gson = Gson()

    private fun parseType(type: String): PromotionTypeResponse? =
        gson.fromJson("""{"type":"$type"}""", PromotionResponse::class.java).type

    @Test
    fun `internal promotion type is read`() {
        assertEquals(PromotionTypeResponse.INTERNAL, parseType("internal"))
    }

    @Test
    fun `external promotion type is read`() {
        assertEquals(PromotionTypeResponse.EXTERNAL, parseType("external"))
    }

    @Test
    fun `the former brand-named promotion type is unknown and reads as null`() {
        assertNull(parseType("mindbox"))
    }

    @Test
    fun `any other unknown promotion type reads as null`() {
        assertNull(parseType("somethingElse"))
    }
}
