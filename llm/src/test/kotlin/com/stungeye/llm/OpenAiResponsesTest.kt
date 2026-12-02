package com.stungeye.llm

import com.stungeye.llm.LlmEvent.Done
import com.stungeye.llm.LlmEvent.Failed
import com.stungeye.llm.LlmEvent.Text
import com.stungeye.llm.OpenAiResponsesFixture.created
import com.stungeye.llm.OpenAiResponsesFixture.end
import com.stungeye.llm.OpenAiResponsesFixture.event
import com.stungeye.llm.OpenAiResponsesFixture.failed
import com.stungeye.llm.OpenAiResponsesFixture.textEvent
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OpenAiResponsesTest {

    @get:Rule val temp = TemporaryFolder()

    private val format = OpenAiResponses

    @Test
    fun `the body asks for an unstored stream within the token limit`() {
        val body = bodyOf(testModel(providerModelId = "gpt-5-mini", tokenLimit = 900))

        assertEquals(
            Json.parseToJsonElement(
                """
                {
                  "model": "gpt-5-mini",
                  "instructions": "Be brief.",
                  "input": [
                    {"role": "user", "content": "Hi"},
                    {"role": "assistant", "content": "Hello"}
                  ],
                  "stream": true,
                  "store": false,
                  "max_output_tokens": 900
                }
                """
            ),
            body,
        )
    }

    @Test
    fun `empty system text sends no instructions`() {
        val request = LlmRequest(SavedModelId("m1"), "", listOf(LlmMessage(LlmRole.USER, "Hi")))

        val body = Json.parseToJsonElement(format.requestBody(testModel(), request)).jsonObject

        assertFalse(body.containsKey("instructions"))
    }

    @Test
    fun `the effort goes in reasoning`() {
        val body = bodyOf(testModel(effort = Effort.MINIMAL))

        assertEquals("""{"effort":"minimal"}""", body["reasoning"].toString())
    }

    @Test
    fun `model default sends no reasoning`() {
        val body = bodyOf(testModel(effort = Effort.MODEL_DEFAULT))

        assertFalse(body.containsKey("reasoning"))
    }

    @Test
    fun `posts to responses with the key as a bearer token`() {
        ClientHarness(temp.newFolder(), ProviderType.OPENAI).use {
            val model = it.saveModel()
            it.enqueue(OpenAiResponsesFixture.reply(listOf("Hi"), 1, 1))

            it.events(model)

            val request = it.takeRequest()
            assertEquals("POST", request.method)
            assertEquals("/v1/responses", request.url.encodedPath)
            assertEquals("Bearer ${ClientHarness.KEY}", request.headers["Authorization"])
        }
    }

    @Test
    fun `events are read by the type in their data, with or without an event line`() {
        val events =
            read(
                created() +
                    textEvent("Hel").removePrefix("event: response.output_text.delta\n") +
                    textEvent("lo") +
                    end("response.completed", 5, 7).substringAfter("\n")
            )

        assertEquals(listOf(Text("Hel"), Text("lo"), Done(StopReason.END, 5, 7)), events)
    }

    @Test
    fun `thinking and other event types are not shown`() {
        val summary = buildJsonObject {
            put("item_id", "rs_1")
            put("output_index", 0)
            put("summary_index", 0)
            put("delta", "Let me think.")
        }
        val events =
            read(
                created() +
                    event("response.reasoning_summary_text.delta", summary) +
                    event("response.reasoning_text.delta", summary) +
                    event("response.something_new", buildJsonObject {}) +
                    textEvent("Hi") +
                    end("response.completed", 1, 2)
            )

        assertEquals(listOf(Text("Hi"), Done(StopReason.END, 1, 2)), events)
    }

    @Test
    fun `an unknown event that is not JSON is ignored`() {
        val events =
            read(
                created() +
                    "event: response.something_new\ndata: not json\n\n" +
                    textEvent("Hi") +
                    end("response.completed", 1, 2)
            )

        assertEquals(listOf(Text("Hi"), Done(StopReason.END, 1, 2)), events)
    }

    @Test
    fun `a refusal is shown, and ends the reply like a content filter`() {
        val refusal = buildJsonObject {
            put("item_id", "msg_1")
            put("output_index", 0)
            put("content_index", 0)
            put("delta", "I can't help with that.")
        }

        val events =
            read(
                created() +
                    event("response.refusal.delta", refusal) +
                    end("response.completed", 1, 2)
            )

        assertEquals(
            listOf(Text("I can't help with that."), Done(StopReason.CONTENT_FILTER, 1, 2)),
            events,
        )
    }

    @Test
    fun `a reply stopped by the content filter ends like one`() {
        assertEquals(
            listOf(Text("Hi"), Done(StopReason.CONTENT_FILTER, 1, 2)),
            read(created() + textEvent("Hi") + end("response.incomplete", 1, 2, "content_filter")),
        )
    }

    @Test
    fun `an incomplete reply for another reason ends as other`() {
        assertEquals(
            listOf(Done(StopReason.OTHER, 1, 2)),
            read(created() + end("response.incomplete", 1, 2, "max_messages")),
        )
    }

    @Test
    fun `each error code in a failed response maps to its error type`() {
        val expected =
            mapOf(
                "rate_limit_exceeded" to LlmError.RATE_LIMIT,
                "invalid_prompt" to LlmError.REJECTED,
                "server_error" to LlmError.OTHER,
                "a_new_code" to LlmError.OTHER,
                null to LlmError.OTHER,
            )

        val actual =
            expected.keys.associateWith { code ->
                (read(created() + failed(code, "Oops")).single() as Failed).error
            }

        assertEquals(expected, actual)
    }

    @Test
    fun `an error event ends the call, with its words, and nothing after it is read`() {
        val error = buildJsonObject {
            put("code", "rate_limit_exceeded")
            put("message", "Slow down.")
            put("param", null as String?)
        }

        val events = read(created() + textEvent("Hel") + event("error", error) + textEvent("lo"))

        assertEquals(listOf(Text("Hel"), Failed(LlmError.RATE_LIMIT, "Slow down.")), events)
    }

    @Test
    fun `an error event with its error inside an error object is read too`() {
        val error = buildJsonObject {
            putJsonObject("error") {
                put("type", "rate_limit_error")
                put("code", "rate_limit_exceeded")
                put("message", "Slow down.")
            }
        }

        val events = read(created() + event("error", error))

        assertEquals(listOf(Failed(LlmError.RATE_LIMIT, "Slow down.")), events)
    }

    @Test
    fun `an end event with no type in its data is read by its event line`() {
        val events =
            read(
                created() +
                    textEvent("Hi") +
                    "event: response.completed\ndata: {\"response\":{\"status\":\"completed\"}}\n\n"
            )

        assertEquals(listOf(Text("Hi"), Done(StopReason.END, null, null)), events)
    }

    @Test
    fun `a done line before an end event fails`() {
        assertEquals(
            listOf(Text("Hi"), Failed(LlmError.OTHER)),
            read(created() + textEvent("Hi") + "data: [DONE]\n\n"),
        )
    }

    @Test
    fun `an error message is found in the error body`() {
        val body =
            """{"error":{"message":"Unsupported value.","type":"invalid_request_error","param":"reasoning.effort","code":"unsupported_value"}}"""

        assertEquals("Unsupported value.", format.errorMessage(body))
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
