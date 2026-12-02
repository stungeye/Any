package com.stungeye.llm

import com.stungeye.llm.GeminiInteractionsFixture.completed
import com.stungeye.llm.GeminiInteractionsFixture.created
import com.stungeye.llm.GeminiInteractionsFixture.error
import com.stungeye.llm.GeminiInteractionsFixture.event
import com.stungeye.llm.GeminiInteractionsFixture.textEvent
import com.stungeye.llm.LlmEvent.Done
import com.stungeye.llm.LlmEvent.Failed
import com.stungeye.llm.LlmEvent.Text
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class GeminiInteractionsTest {

    @get:Rule val temp = TemporaryFolder()

    private val format = GeminiInteractions

    @Test
    fun `the body asks for an unstored stream within the token limit`() {
        val body = bodyOf(testModel(providerModelId = "gemini-3.8-flash", tokenLimit = 900))

        assertEquals(
            Json.parseToJsonElement(
                """
                {
                  "model": "gemini-3.8-flash",
                  "system_instruction": "Be brief.",
                  "input": [
                    {"type": "user_input", "content": [{"type": "text", "text": "Hi"}]},
                    {"type": "model_output", "content": [{"type": "text", "text": "Hello"}]}
                  ],
                  "stream": true,
                  "store": false,
                  "generation_config": {"max_output_tokens": 900}
                }
                """
            ),
            body,
        )
    }

    @Test
    fun `empty system text sends no system instruction`() {
        val request = LlmRequest(SavedModelId("m1"), "", listOf(LlmMessage(LlmRole.USER, "Hi")))

        val body = Json.parseToJsonElement(format.requestBody(testModel(), request)).jsonObject

        assertFalse(body.containsKey("system_instruction"))
    }

    @Test
    fun `the effort goes in the thinking level`() {
        val body = bodyOf(testModel(effort = Effort.XHIGH, tokenLimit = 900))

        assertEquals(
            """{"max_output_tokens":900,"thinking_level":"xhigh"}""",
            body["generation_config"].toString(),
        )
    }

    @Test
    fun `model default sends no thinking level`() {
        val body = bodyOf(testModel(effort = Effort.MODEL_DEFAULT))

        assertFalse((body["generation_config"] as JsonObject).containsKey("thinking_level"))
    }

    @Test
    fun `posts to interactions with the key in its own header`() {
        ClientHarness(temp.newFolder(), ProviderType.GEMINI).use {
            val model = it.saveModel()
            it.enqueue(GeminiInteractionsFixture.reply(listOf("Hi"), 1, 1))

            it.events(model)

            val request = it.takeRequest()
            assertEquals("POST", request.method)
            assertEquals("/v1/interactions", request.url.encodedPath)
            assertEquals(ClientHarness.KEY, request.headers["x-goog-api-key"])
            assertEquals(null, request.headers["Authorization"])
        }
    }

    @Test
    fun `events are read by the type in their data, with or without an event line`() {
        val events =
            read(
                created() +
                    textEvent("Hel").substringAfter("\n") +
                    textEvent("lo") +
                    completed("completed", 5, 7).substringAfter("\n")
            )

        assertEquals(listOf(Text("Hel"), Text("lo"), Done(StopReason.END, 5, 7)), events)
    }

    @Test
    fun `tokens out counts thinking too`() {
        val events = read(created() + textEvent("Hi") + completed("completed", 5, 7, thought = 20))

        assertEquals(listOf(Text("Hi"), Done(StopReason.END, 5, 27)), events)
    }

    @Test
    fun `thinking, status updates, and new event types are not shown`() {
        val events =
            read(
                created() +
                    event(
                        "step.start",
                        buildJsonObject {
                            put("index", 0)
                            putJsonObject("step") { put("type", "thought") }
                        },
                    ) +
                    event(
                        "step.delta",
                        buildJsonObject {
                            put("index", 0)
                            putJsonObject("delta") {
                                put("type", "thought_summary")
                                putJsonObject("content") {
                                    put("type", "text")
                                    put("text", "Let me think.")
                                }
                            }
                        },
                    ) +
                    event(
                        "step.delta",
                        buildJsonObject {
                            put("index", 0)
                            putJsonObject("delta") {
                                put("type", "thought_signature")
                                put("signature", "abc")
                            }
                        },
                    ) +
                    event(
                        "interaction.status_update",
                        buildJsonObject { put("status", "in_progress") },
                    ) +
                    event("something.new", buildJsonObject {}) +
                    "event: something.else\ndata: not json\n\n" +
                    textEvent("Hi") +
                    completed("completed", 1, 2)
            )

        assertEquals(listOf(Text("Hi"), Done(StopReason.END, 1, 2)), events)
    }

    @Test
    fun `an incomplete reply ran out of tokens`() {
        assertEquals(
            listOf(Text("Hi"), Failed(LlmError.OUT_OF_TOKENS)),
            read(created() + textEvent("Hi") + completed("incomplete", 1, 2)),
        )
    }

    @Test
    fun `a failed interaction fails with its first error`() {
        val failed =
            event(
                "interaction.completed",
                buildJsonObject {
                    putJsonObject("interaction") {
                        put("id", "v1_1")
                        put("status", "failed")
                        putJsonArray("errors") {
                            addJsonObject {
                                put("code", "rate_limit_exceeded")
                                put("message", "Slow down.")
                            }
                            addJsonObject {
                                put("code", "api_error")
                                put("message", "Later.")
                            }
                        }
                    }
                },
            )

        assertEquals(
            listOf(Failed(LlmError.RATE_LIMIT, "Slow down.")),
            read(created() + failed),
        )
    }

    @Test
    fun `thinking is counted when output is left out`() {
        val completed =
            event(
                "interaction.completed",
                buildJsonObject {
                    putJsonObject("interaction") {
                        put("status", "completed")
                        putJsonObject("usage") {
                            put("total_input_tokens", 5)
                            put("total_thought_tokens", 40)
                        }
                    }
                },
            )

        assertEquals(listOf(Done(StopReason.END, 5, 40)), read(created() + completed))
    }

    @Test
    fun `another end status ends as other`() {
        assertEquals(
            listOf(Done(StopReason.OTHER, 1, 2)),
            read(created() + completed("requires_action", 1, 2)),
        )
    }

    @Test
    fun `each error code in the stream maps as its status would`() {
        val expected =
            mapOf(
                "authentication" to LlmError.BAD_KEY,
                "rate_limit_exceeded" to LlmError.RATE_LIMIT,
                "quota_exceeded" to LlmError.RATE_LIMIT,
                "too_many_requests" to LlmError.RATE_LIMIT,
                "deadline_exceeded" to LlmError.TIMEOUT,
                "gateway_timeout" to LlmError.TIMEOUT,
                "invalid_request" to LlmError.REJECTED,
                "failed_precondition" to LlmError.REJECTED,
                "parameter_unknown" to LlmError.REJECTED,
                "payment_required" to LlmError.REJECTED,
                "permission_denied" to LlmError.REJECTED,
                "not_found" to LlmError.REJECTED,
                "model_not_found" to LlmError.REJECTED,
                "out_of_range" to LlmError.REJECTED,
                "already_exists" to LlmError.REJECTED,
                "aborted" to LlmError.REJECTED,
                "cancelled" to LlmError.REJECTED,
                // Codes not in the table are the status's own name.
                "bad_request" to LlmError.REJECTED,
                "unauthorized" to LlmError.BAD_KEY,
                "forbidden" to LlmError.REJECTED,
                "request_timeout" to LlmError.TIMEOUT,
                "api_error" to LlmError.OTHER,
                "service_unavailable" to LlmError.OTHER,
                "a_new_code" to LlmError.OTHER,
                null to LlmError.OTHER,
            )

        val actual =
            expected.keys.associateWith { code ->
                (read(created() + error(code, "Oops")).single() as Failed).error
            }

        assertEquals(expected, actual)
    }

    @Test
    fun `a blocked reply in the stream ends like a content filter`() {
        val blocked = listOf("safety", "prohibited_content", "recitation", "content_blocked")

        val endings = blocked.map { read(created() + textEvent("Hi") + error(it, "Blocked.")) }

        endings.forEach {
            assertEquals(listOf(Text("Hi"), Done(StopReason.CONTENT_FILTER, null, null)), it)
        }
    }

    @Test
    fun `an error event with no event line is read by the type in its data`() {
        val events =
            read(created() + error("rate_limit_exceeded", "Slow down.").substringAfter("\n"))

        assertEquals(listOf(Failed(LlmError.RATE_LIMIT, "Slow down.")), events)
    }

    @Test
    fun `an error event with its code and message at the top is read too`() {
        val error = buildJsonObject {
            put("code", "rate_limit_exceeded")
            put("message", "Slow down.")
        }

        val events = read(created() + event("error", error))

        assertEquals(listOf(Failed(LlmError.RATE_LIMIT, "Slow down.")), events)
    }

    @Test
    fun `a bad key, which Gemini answers with status 400, is found by its reason`() {
        ClientHarness(temp.newFolder(), ProviderType.GEMINI).use {
            val model = it.saveModel()
            it.enqueue(
                """{"error":{"code":400,"message":"Invalid key.","status":"INVALID_ARGUMENT","details":[{"@type":"type.googleapis.com/google.rpc.ErrorInfo","reason":"API_KEY_INVALID","domain":"googleapis.com"}]}}""",
                400,
            )

            assertEquals(listOf(Failed(LlmError.BAD_KEY)), it.events(model))
        }
    }

    @Test
    fun `a bad key is found by its message alone, too`() {
        ClientHarness(temp.newFolder(), ProviderType.GEMINI).use {
            val model = it.saveModel()
            it.enqueue(
                """{"error":{"code":"invalid_request","message":"API key not valid. Please pass a valid API key."}}""",
                400,
            )

            assertEquals(listOf(Failed(LlmError.BAD_KEY)), it.events(model))
        }
    }

    @Test
    fun `another status 400 is still a rejected request`() {
        ClientHarness(temp.newFolder(), ProviderType.GEMINI).use {
            val model = it.saveModel()
            it.enqueue("""{"error":{"code":"safety","message":"Request blocked."}}""", 400)

            assertEquals(
                listOf(Failed(LlmError.REJECTED, "Request blocked.")),
                it.events(model),
            )
        }
    }

    @Test
    fun `a done line before the end event fails`() {
        assertEquals(
            listOf(Text("Hi"), Failed(LlmError.OTHER)),
            read(created() + textEvent("Hi") + "event: done\ndata: [DONE]\n\n"),
        )
    }

    @Test
    fun `an error message is found in the error body`() {
        val body = """{"error":{"code":"invalid_request","message":"Unknown model."}}"""

        assertEquals("Unknown model.", format.errorMessage(body))
    }

    private fun bodyOf(model: SavedModel): JsonObject {
        val messages =
            listOf(LlmMessage(LlmRole.USER, "Hi"), LlmMessage(LlmRole.ASSISTANT, "Hello"))
        val request = LlmRequest(model.id, "Be brief.", messages)
        return Json.parseToJsonElement(format.requestBody(model, request)).jsonObject
    }

    private fun read(stream: String) = readUntilEnd(format, stream)
}
