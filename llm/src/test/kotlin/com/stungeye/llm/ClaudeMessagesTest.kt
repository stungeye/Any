package com.stungeye.llm

import com.stungeye.llm.ClaudeMessagesFixture.end
import com.stungeye.llm.ClaudeMessagesFixture.error
import com.stungeye.llm.ClaudeMessagesFixture.event
import com.stungeye.llm.ClaudeMessagesFixture.messageDelta
import com.stungeye.llm.ClaudeMessagesFixture.start
import com.stungeye.llm.ClaudeMessagesFixture.textEvent
import com.stungeye.llm.LlmEvent.Done
import com.stungeye.llm.LlmEvent.Failed
import com.stungeye.llm.LlmEvent.Text
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ClaudeMessagesTest {

    @get:Rule val temp = TemporaryFolder()

    private val format = ClaudeMessages

    @Test
    fun `the body asks for a stream within the token limit, with the system text on its own`() {
        val body = bodyOf(testModel(providerModelId = "claude-sonnet", tokenLimit = 900))

        assertEquals(
            Json.parseToJsonElement(
                """
                {
                  "model": "claude-sonnet",
                  "max_tokens": 900,
                  "system": "Be brief.",
                  "messages": [
                    {"role": "user", "content": "Hi"},
                    {"role": "assistant", "content": "Hello"}
                  ],
                  "stream": true
                }
                """
            ),
            body,
        )
    }

    @Test
    fun `empty system text sends no system field`() {
        val request = LlmRequest(SavedModelId("m1"), "", listOf(LlmMessage(LlmRole.USER, "Hi")))

        val body = Json.parseToJsonElement(format.requestBody(testModel(), request)).jsonObject

        assertFalse(body.containsKey("system"))
    }

    @Test
    fun `the effort goes in output config`() {
        val body = bodyOf(testModel(effort = Effort.XHIGH))

        assertEquals("""{"effort":"xhigh"}""", body["output_config"].toString())
    }

    @Test
    fun `model default sends no output config`() {
        val body = bodyOf(testModel(effort = Effort.MODEL_DEFAULT))

        assertFalse(body.containsKey("output_config"))
    }

    @Test
    fun `posts to messages with the key and the API version, and no bearer header`() {
        ClientHarness(temp.newFolder(), ProviderType.CLAUDE).use {
            val model = it.saveModel()
            it.enqueue(ClaudeMessagesFixture.reply(listOf("Hi"), 1, 1))

            it.events(model)

            val request = it.takeRequest()
            assertEquals("POST", request.method)
            assertEquals("/v1/messages", request.url.encodedPath)
            assertEquals(ClientHarness.KEY, request.headers["x-api-key"])
            assertEquals("2026-10-21", request.headers["anthropic-version"])
            assertNull(request.headers["Authorization"])
        }
    }

    @Test
    fun `ping and unknown events are ignored`() {
        val events =
            read(
                start(5) +
                    event("ping", buildJsonObject { put("type", "ping") }) +
                    textEvent("Hel") +
                    event("something_new", buildJsonObject { put("type", "something_new") }) +
                    textEvent("lo") +
                    end("end_turn", 7)
            )

        assertEquals(listOf(Text("Hel"), Text("lo"), Done(StopReason.END, 5, 7)), events)
    }

    @Test
    fun `an unknown event that is not JSON is ignored`() {
        val events =
            read(
                start(1) +
                    "event: something_new\ndata: not json\n\n" +
                    textEvent("Hi") +
                    end("end_turn", 2)
            )

        assertEquals(listOf(Text("Hi"), Done(StopReason.END, 1, 2)), events)
    }

    @Test
    fun `thinking is not shown as text`() {
        val thinking = buildJsonObject {
            put("type", "content_block_delta")
            put("index", 0)
            putJsonObject("delta") {
                put("type", "thinking_delta")
                put("thinking", "Let me think.")
            }
        }

        val events =
            read(
                start(1) +
                    event("content_block_delta", thinking) +
                    textEvent("Hi") +
                    end("end_turn", 2)
            )

        assertEquals(listOf(Text("Hi"), Done(StopReason.END, 1, 2)), events)
    }

    @Test
    fun `an error in the stream ends the call, and nothing after it is read`() {
        val events =
            read(
                start(1) +
                    textEvent("Hel") +
                    error("overloaded_error", "Overloaded") +
                    textEvent("lo")
            )

        assertEquals(listOf(Text("Hel"), Failed(LlmError.OTHER, "Overloaded")), events)
    }

    @Test
    fun `each error type in the stream maps as its status would`() {
        val expected =
            mapOf(
                "authentication_error" to LlmError.BAD_KEY,
                "rate_limit_error" to LlmError.RATE_LIMIT,
                "timeout_error" to LlmError.TIMEOUT,
                "invalid_request_error" to LlmError.REJECTED,
                "permission_error" to LlmError.REJECTED,
                "billing_error" to LlmError.REJECTED,
                "not_found_error" to LlmError.REJECTED,
                "request_too_large" to LlmError.REJECTED,
                "api_error" to LlmError.OTHER,
                "overloaded_error" to LlmError.OTHER,
                "a_new_error" to LlmError.OTHER,
            )

        val actual =
            expected.keys.associateWith { type ->
                (read(error(type, "Oops")).single() as Failed).error
            }

        assertEquals(expected, actual)
    }

    @Test
    fun `a stop for the context window is out of tokens`() {
        assertEquals(
            listOf(Text("Hi"), Failed(LlmError.OUT_OF_TOKENS)),
            read(start(1) + textEvent("Hi") + end("model_context_window_exceeded", 2)),
        )
    }

    @Test
    fun `a refusal ends the reply like a content filter`() {
        assertEquals(
            listOf(Done(StopReason.CONTENT_FILTER, 1, 2)),
            read(start(1) + end("refusal", 2)),
        )
    }

    @Test
    fun `a stop sequence is a normal end`() {
        assertEquals(listOf(Done(StopReason.END, 1, 2)), read(start(1) + end("stop_sequence", 2)))
    }

    @Test
    fun `an unknown stop reason ends the reply as other`() {
        assertEquals(listOf(Done(StopReason.OTHER, 1, 2)), read(start(1) + end("tool_use", 2)))
    }

    @Test
    fun `a message stop with no stop reason fails`() {
        assertEquals(listOf(Failed(LlmError.OTHER)), read(start(1) + end(null, 2)))
    }

    @Test
    fun `the last output count wins, and a later input count replaces the first`() {
        val laterInput = buildJsonObject {
            put("type", "message_delta")
            putJsonObject("delta") { put("stop_reason", "end_turn") }
            putJsonObject("usage") {
                put("input_tokens", 40)
                put("output_tokens", 9)
            }
        }

        val events =
            read(
                start(5) +
                    messageDelta(null, 3) +
                    event("message_delta", laterInput) +
                    event("message_stop", buildJsonObject { put("type", "message_stop") })
            )

        assertEquals(listOf(Done(StopReason.END, 40, 9)), events)
    }

    @Test
    fun `an error message is found in the error body`() {
        val body =
            """{"type":"error","error":{"type":"invalid_request_error","message":"Bad effort."},"request_id":"req_1"}"""

        assertEquals("Bad effort.", format.errorMessage(body))
    }

    private fun bodyOf(model: SavedModel): JsonObject {
        val messages =
            listOf(LlmMessage(LlmRole.USER, "Hi"), LlmMessage(LlmRole.ASSISTANT, "Hello"))
        val request = LlmRequest(model.id, "Be brief.", messages)
        return Json.parseToJsonElement(format.requestBody(model, request)).jsonObject
    }

    /** Every event in [stream], read as the client reads it, up to the one that ends it. */
    private fun read(stream: String): List<LlmEvent> {
        val events = ServerSentEventReader(okio.Buffer().writeUtf8(stream))
        val reader = format.replyReader()
        val read = mutableListOf<LlmEvent>()
        while (true) {
            val event = events.next() ?: return read + reader.streamEnded()
            for (item in reader.read(event)) {
                read += item
                if (item !is Text) return read
            }
        }
    }
}
