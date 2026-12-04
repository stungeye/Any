package com.stungeye.any.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageErrorTest {

    @Test
    fun parsePageError_readsTheMessagePlaceAndStack_inAppHtmlLines() {
        val error =
            parsePageError(
                """{"message":"Uncaught TypeError: x is undefined","line":12,"column":5,"firstLine":10,"stack":"TypeError: x is undefined\n    at add (https://a1.apps.any.stungeye.com/:12:5)"}"""
            )

        assertEquals(
            PageError(
                message = "Uncaught TypeError: x is undefined",
                line = 3,
                column = 5,
                stack = "at add (app.html:3:5)",
            ),
            error,
        )
    }

    @Test
    fun parsePageError_mapsEveryFrameInTheStack() {
        val error =
            parsePageError(
                """{"message":"Uncaught Error: boom","firstLine":10,"stack":"Error: boom\n    at inner (https://a1.apps.any.stungeye.com/:14:9)\n    at https://a1.apps.any.stungeye.com/:20:3"}"""
            )

        assertEquals("at inner (app.html:5:9)\nat app.html:11:3", error?.stack)
    }

    @Test
    fun parsePageError_keepsAStackHeaderThatDoesNotRepeatTheMessage() {
        val error =
            parsePageError(
                """{"message":"Uncaught (in promise) nope","firstLine":10,"stack":"Error: other\n    at f (https://a1.apps.any.stungeye.com/:11:1)"}"""
            )

        assertEquals("Error: other\nat f (app.html:2:1)", error?.stack)
    }

    @Test
    fun parsePageError_withAStackThatOnlyRepeatsTheMessage_hasNoStack() {
        val error = parsePageError("""{"message":"Uncaught Error: boom","stack":"Error: boom"}""")

        assertNull(error?.stack)
    }

    @Test
    fun parsePageError_leavesAFrameInAnysShellAsItIs() {
        val error =
            parsePageError(
                """{"message":"m","firstLine":10,"stack":"at hook (https://a1.apps.any.stungeye.com/:4:2)"}"""
            )

        assertEquals("at hook (https://a1.apps.any.stungeye.com/:4:2)", error?.stack)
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
