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
                fullStack = "at add (app.html:3:5)",
            ),
            error,
        )
    }

    @Test
    fun parsePageError_keepsTheFullStack_withEachPlaceAsALineInAppHtml() {
        val error =
            parsePageError(
                """{"message":"Uncaught Error: boom","firstLine":10,"stack":"Error: boom\n    at inner (https://a1.apps.any.stungeye.com/:14:9)\n    at https://a1.apps.any.stungeye.com/:20:3\n    at outer (https://a1.apps.any.stungeye.com/:30:1)"}"""
            )

        assertEquals(
            "at inner (app.html:5:9)\nat app.html:11:3\nat outer (app.html:21:1)",
            error?.fullStack,
        )
    }

    @Test
    fun parsePageError_marksPlacesInAnysShell_inTheFullStack() {
        val error =
            parsePageError(
                """{"message":"Uncaught (in promise) Error: no-model","firstLine":10,"stack":"Error: no-model\n    at failure (https://a1.apps.any.stungeye.com/:4:20)\n    at https://a1.apps.any.stungeye.com/:6:2\n    at ask (https://a1.apps.any.stungeye.com/:12:7)"}"""
            )

        assertEquals(
            "at failure (Any's shell)\nat Any's shell\nat ask (app.html:3:7)",
            error?.fullStack,
        )
    }

    @Test
    fun parsePageError_keepsFramesWithNoPlace_inTheFullStack() {
        val error =
            parsePageError(
                """{"message":"Uncaught TypeError: x","firstLine":10,"stack":"TypeError: x\n    at Array.map (<anonymous>)\n    at f (https://a1.apps.any.stungeye.com/:11:1)"}"""
            )

        assertEquals("at Array.map (<anonymous>)\nat f (app.html:2:1)", error?.fullStack)
    }

    @Test
    fun parsePageError_cutsAVeryLongMessageAndStack() {
        val long = "x".repeat(5_000)
        val error = parsePageError("""{"message":"$long","stack":"at f\n$long"}""")

        assertEquals(2_000, error?.message?.length)
        assertEquals(2_000, error?.fullStack?.length)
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
    fun parsePageError_withALineInAnysShell_isInTheShell() {
        val error = parsePageError("""{"message":"m","line":4,"column":2,"firstLine":10}""")

        assertEquals(PageError("m", null, null, null, inShell = true), error)
    }

    @Test
    fun parsePageError_withLineZero_hasNoPlace_andIsNotInTheShell() {
        val error =
            parsePageError("""{"message":"Script error.","line":0,"column":0,"firstLine":10}""")

        assertEquals(PageError("Script error.", null, null, null), error)
    }

    @Test
    fun parsePageError_withNoLine_isNotInTheShell() {
        val error = parsePageError("""{"message":"Uncaught (in promise) nope","firstLine":10}""")

        assertEquals(false, error?.inShell)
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
