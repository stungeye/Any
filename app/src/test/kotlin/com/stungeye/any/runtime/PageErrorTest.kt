package com.stungeye.any.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageErrorTest {

    @Test
    fun parsePageError_readsTheMessagePlaceInAppHtml_andStack() {
        val error =
            parsePageError(
                """{"message":"Uncaught TypeError: x is undefined","line":12,"column":5,"firstLine":10,"stack":"TypeError: x is undefined\n    at add (https://a1.apps.any.stungeye.com/:12:5)"}"""
            )

        assertEquals(
            PageError(
                message = "Uncaught TypeError: x is undefined",
                line = 3,
                column = 5,
                stack = "at add",
            ),
            error,
        )
    }

    @Test
    fun parsePageError_keepsTheStacksNamedFrames_withoutTheirPlaces() {
        val error =
            parsePageError(
                """{"message":"Uncaught Error: boom","firstLine":10,"stack":"Error: boom\n    at inner (https://a1.apps.any.stungeye.com/:14:9)\n    at https://a1.apps.any.stungeye.com/:20:3\n    at outer (https://a1.apps.any.stungeye.com/:30:1)"}"""
            )

        assertEquals("at inner\nat outer", error?.stack)
    }

    @Test
    fun parsePageError_withOnlyUnnamedFrames_hasNoStack() {
        val error =
            parsePageError(
                """{"message":"Uncaught Error: boom","stack":"Error: boom\n    at https://a1.apps.any.stungeye.com/:4:46"}"""
            )

        assertNull(error?.stack)
    }

    @Test
    fun parsePageError_keepsAStackHeaderThatDoesNotRepeatTheMessage() {
        val error =
            parsePageError(
                """{"message":"Uncaught (in promise) nope","firstLine":10,"stack":"Error: other\n    at f (https://a1.apps.any.stungeye.com/:11:1)"}"""
            )

        assertEquals("Error: other\nat f", error?.stack)
    }

    @Test
    fun parsePageError_withAStackThatOnlyRepeatsTheMessage_hasNoStack() {
        val error = parsePageError("""{"message":"Uncaught Error: boom","stack":"Error: boom"}""")

        assertNull(error?.stack)
    }

    @Test
    fun parsePageError_withoutTheFirstLine_countsFromOne() {
        val error = parsePageError("""{"message":"m","line":3,"column":5}""")

        assertEquals(PageError("m", 3, 5, null), error)
    }

    @Test
    fun parsePageError_withOnlyAMessage_hasNoPlaceOrStack() {
        val error = parsePageError("""{"message":"Uncaught (in promise) nope"}""")

        assertEquals(PageError("Uncaught (in promise) nope", null, null, null), error)
    }

    @Test
    fun parsePageError_withALineInAnysShell_hasNoPlace() {
        val error = parsePageError("""{"message":"m","line":4,"column":2,"firstLine":10}""")

        assertEquals(PageError("m", null, null, null), error)
    }

    @Test
    fun parsePageError_ignoresFieldsItDoesNotKnow() {
        val error = parsePageError("""{"message":"m","extra":true}""")

        assertEquals(PageError("m", null, null, null), error)
    }

    @Test
    fun parsePageError_withoutAMessage_isNull() {
        assertNull(parsePageError("""{"line":3}"""))
    }

    @Test
    fun parsePageError_ofSomethingNotJson_isNull() {
        assertNull(parsePageError("not json"))
    }

    @Test
    fun parsePageError_withFieldsOfTheWrongType_isNull() {
        assertNull(parsePageError("""{"message":"m","line":"three"}"""))
    }
}
