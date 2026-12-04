package com.stungeye.any.runtime

import com.stungeye.llm.LlmMessage
import com.stungeye.llm.LlmRole
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Calls are written here as the shell's script writes them. Answers are read as it reads them. */
class BridgeMessagesTest {

    @Test
    fun readBridgeCall_llm_readsTheIdSystemAndMessages() {
        val call =
            readBridgeCall(
                """{"id":7,"kind":"llm","system":"Be brief.","messages":[""" +
                    """{"role":"user","text":"Hi"},{"role":"assistant","text":"Hello"}]}"""
            )

        assertEquals(
            BridgeCall.Llm(
                id = 7,
                system = "Be brief.",
                messages =
                    listOf(
                        LlmMessage(LlmRole.USER, "Hi"),
                        LlmMessage(LlmRole.ASSISTANT, "Hello"),
                    ),
            ),
            call,
        )
    }

    // JSON.stringify leaves out a property that is undefined.
    @Test
    fun readBridgeCall_llm_withNoSystem_hasAnEmptyOne() {
        val call =
            readBridgeCall("""{"id":1,"kind":"llm","messages":[{"role":"user","text":"Hi"}]}""")

        assertEquals("", (call as BridgeCall.Llm).system)
    }

    @Test
    fun readBridgeCall_llm_withANullSystem_hasAnEmptyOne() {
        val call =
            readBridgeCall(
                """{"id":1,"kind":"llm","system":null,"messages":[{"role":"user","text":"Hi"}]}"""
            )

        assertEquals("", (call as BridgeCall.Llm).system)
    }

    @Test
    fun readBridgeCall_llm_ignoresFieldsItDoesNotKnow() {
        val call =
            readBridgeCall(
                """{"id":1,"kind":"llm","extra":true,"messages":[""" +
                    """{"role":"user","text":"Hi","when":3}]}"""
            )

        assertEquals(
            BridgeCall.Llm(1, "", listOf(LlmMessage(LlmRole.USER, "Hi"))),
            call,
        )
    }

    @Test
    fun readBridgeCall_notJson_isBadWithNoId() {
        assertBad(null, readBridgeCall("{not json"))
    }

    @Test
    fun readBridgeCall_jsonThatIsNotAnObject_isBadWithNoId() {
        assertBad(null, readBridgeCall("[1, 2]"))
        assertBad(null, readBridgeCall("\"llm\""))
    }

    @Test
    fun readBridgeCall_withAnIdThatIsNotANumber_isBadWithNoId() {
        assertBad(null, readBridgeCall("""{"id":"one","kind":"llm","messages":[]}"""))
    }

    @Test
    fun readBridgeCall_withAnUnknownKind_isBadWithItsId() {
        assertBad(3, readBridgeCall("""{"id":3,"kind":"teleport"}"""))
    }

    @Test
    fun readBridgeCall_withNoKind_isBadWithItsId() {
        assertBad(3, readBridgeCall("""{"id":3}"""))
    }

    @Test
    fun readBridgeCall_llm_withNoMessages_isBad() {
        assertBad(4, readBridgeCall("""{"id":4,"kind":"llm","messages":[]}"""))
        assertBad(4, readBridgeCall("""{"id":4,"kind":"llm"}"""))
        assertBad(4, readBridgeCall("""{"id":4,"kind":"llm","messages":"Hi"}"""))
    }

    @Test
    fun readBridgeCall_llm_withAnUnknownRole_isBad() {
        assertBad(
            5,
            readBridgeCall("""{"id":5,"kind":"llm","messages":[{"role":"system","text":"Hi"}]}"""),
        )
    }

    @Test
    fun readBridgeCall_llm_withAMessageThatIsNotTextOrHasNone_isBad() {
        assertBad(6, readBridgeCall("""{"id":6,"kind":"llm","messages":[{"role":"user"}]}"""))
        assertBad(
            6,
            readBridgeCall("""{"id":6,"kind":"llm","messages":[{"role":"user","text":5}]}"""),
        )
        assertBad(6, readBridgeCall("""{"id":6,"kind":"llm","messages":["Hi"]}"""))
    }

    @Test
    fun readBridgeCall_llm_withASystemThatIsNotText_isBad() {
        assertBad(
            8,
            readBridgeCall(
                """{"id":8,"kind":"llm","system":{},"messages":[{"role":"user","text":"Hi"}]}"""
            ),
        )
    }

    @Test
    fun readBridgeCall_fetch_readsTheUrlMethodHeadersAndBody() {
        val call =
            readBridgeCall(
                """{"id":9,"kind":"fetch","url":"https://example.com/a","method":"POST",""" +
                    """"headers":{"Content-Type":"text/plain"},"body":"Hi"}"""
            )

        assertEquals(
            BridgeCall.Fetch(
                9,
                FetchRequest(
                    url = "https://example.com/a",
                    method = "POST",
                    headers = mapOf("Content-Type" to "text/plain"),
                    body = "Hi",
                ),
            ),
            call,
        )
    }

    // `any.fetch(url)` leaves out the options, so JSON.stringify leaves out each one.
    @Test
    fun readBridgeCall_fetch_withNoOptions_isAGetWithNoHeadersOrBody() {
        val call = readBridgeCall("""{"id":9,"kind":"fetch","url":"https://example.com/"}""")

        assertEquals(
            BridgeCall.Fetch(9, FetchRequest("https://example.com/", "GET", emptyMap(), null)),
            call,
        )
    }

    @Test
    fun readBridgeCall_fetch_withNullOptions_isAGetWithNoHeadersOrBody() {
        val call =
            readBridgeCall(
                """{"id":9,"kind":"fetch","url":"https://example.com/","method":null,""" +
                    """"headers":null,"body":null}"""
            )

        assertEquals(
            BridgeCall.Fetch(9, FetchRequest("https://example.com/", "GET", emptyMap(), null)),
            call,
        )
    }

    @Test
    fun readBridgeCall_fetch_withNoUrlOrOneThatIsNotText_isBad() {
        assertBad(9, readBridgeCall("""{"id":9,"kind":"fetch"}"""))
        assertBad(9, readBridgeCall("""{"id":9,"kind":"fetch","url":5}"""))
    }

    @Test
    fun readBridgeCall_fetch_withAMethodThatIsNotText_isBad() {
        assertBad(9, readBridgeCall("""{"id":9,"kind":"fetch","url":"https://a.com","method":1}"""))
    }

    @Test
    fun readBridgeCall_fetch_withHeadersThatAreNotTextByName_isBad() {
        assertBad(
            9,
            readBridgeCall("""{"id":9,"kind":"fetch","url":"https://a.com","headers":["A"]}"""),
        )
        assertBad(
            9,
            readBridgeCall("""{"id":9,"kind":"fetch","url":"https://a.com","headers":{"A":1}}"""),
        )
    }

    @Test
    fun readBridgeCall_fetch_withABodyThatIsNotText_isBad() {
        assertBad(
            9,
            readBridgeCall("""{"id":9,"kind":"fetch","url":"https://a.com","body":{"a":1}}"""),
        )
    }

    @Test
    fun readBridgeCall_fetch_withNoId_isBadWithNoId() {
        assertBad(null, readBridgeCall("""{"kind":"fetch","url":"https://a.com"}"""))
    }

    @Test
    fun fetchDone_isSentWithTheStatusHeadersAndTextAsItsValue() {
        assertEquals(
            buildJsonObject {
                put("id", 2)
                put("type", "done")
                put(
                    "value",
                    buildJsonObject {
                        put("status", 200)
                        put("headers", buildJsonObject { put("content-type", "text/plain") })
                        put("text", "Hello")
                    },
                )
            },
            parse(
                BridgeAnswer.FetchDone(2, 200, mapOf("content-type" to "text/plain"), "Hello")
                    .toJson()
            ),
        )
    }

    @Test
    fun text_isSentWithItsIdAndPart() {
        assertEquals(
            buildJsonObject {
                put("id", 2)
                put("type", "text")
                put("text", "Hel")
            },
            parse(BridgeAnswer.Text(2, "Hel").toJson()),
        )
    }

    @Test
    fun llmDone_isSentWithTheFullTextAsItsValue() {
        assertEquals(
            buildJsonObject {
                put("id", 2)
                put("type", "done")
                put("value", "Hello")
            },
            parse(BridgeAnswer.LlmDone(2, "Hello").toJson()),
        )
    }

    @Test
    fun failed_isSentWithItsCodeAndMessage() {
        assertEquals(
            buildJsonObject {
                put("id", 2)
                put("type", "error")
                put("code", "rate-limit")
                put("message", "Too many calls.")
            },
            parse(BridgeAnswer.Failed(2, BridgeError.RATE_LIMIT, "Too many calls.").toJson()),
        )
    }

    @Test
    fun failed_withNoId_isSentWithANullId() {
        val answer = parse(BridgeAnswer.Failed(null, BridgeError.BAD_REQUEST, "Bad.").toJson())

        assertEquals(JsonNull, answer["id"])
    }

    @Test
    fun errorCodes_areTheOnesTheSpecNames() {
        assertEquals(
            listOf(
                "no-model",
                "denied",
                "private-address",
                "offline",
                "timeout",
                "rate-limit",
                "too-big",
                "bad-request",
                "failed",
            ),
            BridgeError.entries.map { it.code },
        )
    }

    private fun assertBad(id: Int?, call: BridgeCall) {
        assertTrue(call.toString(), call is BridgeCall.Bad)
        assertEquals(id, (call as BridgeCall.Bad).id)
        assertTrue(call.message, call.message.isNotBlank())
    }

    private fun parse(json: String) = Json.parseToJsonElement(json) as JsonObject
}
