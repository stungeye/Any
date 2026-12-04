package com.stungeye.any.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageErrorTest {

    @Test
    fun parsePageError_readsTheMessageLineColumnAndStack() {
        val error =
            parsePageError(
                """{"message":"Uncaught TypeError: x is undefined","line":3,"column":5,"stack":"TypeError: x is undefined\n    at add"}"""
            )

        assertEquals(
            PageError(
                message = "Uncaught TypeError: x is undefined",
                line = 3,
                column = 5,
                stack = "TypeError: x is undefined\n    at add",
            ),
            error,
        )
    }

    @Test
    fun parsePageError_withOnlyAMessage_hasNoPlaceOrStack() {
        val error = parsePageError("""{"message":"Uncaught (in promise) nope"}""")

        assertEquals(PageError("Uncaught (in promise) nope", null, null, null), error)
    }

    @Test
    fun parsePageError_withALineOutsideTheApp_hasNoPlace() {
        val error = parsePageError("""{"message":"m","line":-4,"column":2}""")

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
