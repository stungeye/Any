package com.stungeye.llm

import com.stungeye.llm.ChatCompletions.EffortField
import com.stungeye.llm.LlmEvent.Done
import com.stungeye.llm.LlmEvent.Failed
import com.stungeye.llm.LlmEvent.Text
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ChatCompletionsTest {

    @get:Rule val temp = TemporaryFolder()

    private val format = ChatCompletions(EffortField.TOP_LEVEL)

    @Test
    fun `the body asks for a stream with token counts, within the token limit`() {
        val body = bodyOf(format, testModel(providerModelId = "gemini-flash", tokenLimit = 900))

        assertEquals(
            Json.parseToJsonElement(
                """
                {
                  "model": "gemini-flash",
                  "messages": [
                    {"role": "system", "content": "Be brief."},
                    {"role": "user", "content": "Hi"},
                    {"role": "assistant", "content": "Hello"}
                  ],
                  "stream": true,
                  "stream_options": {"include_usage": true},
                  "max_tokens": 900
                }
                """
            ),
            body,
        )
    }

    @Test
    fun `empty system text sends no system message`() {
        val request = LlmRequest(SavedModelId("m1"), "", listOf(LlmMessage(LlmRole.USER, "Hi")))

        val body = Json.parseToJsonElement(format.requestBody(testModel(), request)).jsonObject

        assertEquals("""[{"role":"user","content":"Hi"}]""", body["messages"].toString())
    }

    @Test
    fun `OpenRouter takes the effort inside reasoning`() {
        val openRouter = ChatCompletions(EffortField.REASONING_OBJECT)

        val body = bodyOf(openRouter, testModel(effort = Effort.XHIGH))

        assertEquals("""{"effort":"xhigh"}""", body["reasoning"].toString())
        assertNull(body["reasoning_effort"])
    }

    @Test
    fun `OpenRouter sends no reasoning for model default`() {
        val openRouter = ChatCompletions(EffortField.REASONING_OBJECT)

        val body = bodyOf(openRouter, testModel(effort = Effort.MODEL_DEFAULT))

        assertFalse(body.containsKey("reasoning"))
    }

    @Test
    fun `each provider type gets its effort field`() {
        assertEquals(
            listOf(
                ChatCompletions(EffortField.TOP_LEVEL),
                ChatCompletions(EffortField.REASONING_OBJECT),
                ClaudeMessages,
                OpenAiResponses,
                GeminiInteractions,
            ),
            ProviderType.entries.map(::formatOf),
        )
    }

    @Test
    fun `posts to chat completions under the base URL, with or without its last slash`() {
        listOf("/v1", "/v1/").forEach { path ->
            ClientHarness(temp.newFolder(), ProviderType.OPENAI_COMPATIBLE, basePath = path).use {
                val model = it.saveModel()
                it.enqueue(ChatCompletionsFixture.reply(listOf("Hi"), 1, 1))

                it.events(model)

                val request = it.takeRequest()
                assertEquals("POST", request.method)
                assertEquals("/v1/chat/completions", request.url.encodedPath)
            }
        }
    }

    @Test
    fun `comment lines in the stream are skipped`() {
        val events = read(": OPENROUTER PROCESSING\n\n" + ChatCompletionsFixture.chunk("Hi"))

        assertEquals(listOf(Text("Hi")), events)
    }

    @Test
    fun `a content filter ends the reply`() {
        val reader = format.replyReader()

        reader.read(event(ChatCompletionsFixture.chunk(finishReason = "content_filter")))

        assertEquals(Done(StopReason.CONTENT_FILTER, null, null), reader.streamEnded())
    }

    @Test
    fun `an unknown finish reason ends the reply as other`() {
        val reader = format.replyReader()

        reader.read(event(ChatCompletionsFixture.chunk(finishReason = "tool_calls")))

        assertEquals(Done(StopReason.OTHER, null, null), reader.streamEnded())
    }

    @Test
    fun `an error in the stream with no code is other`() {
        val reader = format.replyReader()

        val events = reader.read(ServerSentEvent(null, """{"error":{"message":"Oops"}}"""))

        assertEquals(listOf(Failed(LlmError.OTHER, "Oops")), events)
    }

    @Test
    fun `an error in the stream is found in a list, as Gemini may send it`() {
        val reader = format.replyReader()

        val events =
            reader.read(ServerSentEvent(null, """[{"error":{"code":429,"message":"Wait."}}]"""))

        assertEquals(listOf(Failed(LlmError.RATE_LIMIT, "Wait.")), events)
    }

    @Test
    fun `a later usage chunk without a count keeps the count`() {
        val reader = format.replyReader()
        reader.read(
            ServerSentEvent(null, """{"usage":{"prompt_tokens":12,"completion_tokens":3}}""")
        )
        reader.read(ServerSentEvent(null, """{"usage":{"prompt_tokens":12}}"""))

        reader.read(event(ChatCompletionsFixture.chunk(finishReason = "stop")))

        assertEquals(Done(StopReason.END, 12, 3), reader.streamEnded())
    }

    @Test
    fun `an error message is found in a list, as Gemini may send it`() {
        val body =
            """[{"error":{"code":400,"message":"Bad effort.","status":"INVALID_ARGUMENT"}}]"""

        assertEquals("Bad effort.", format.errorMessage(body))
    }

    private fun bodyOf(format: ChatCompletions, model: SavedModel): JsonObject {
        val messages =
            listOf(LlmMessage(LlmRole.USER, "Hi"), LlmMessage(LlmRole.ASSISTANT, "Hello"))
        val request = LlmRequest(model.id, "Be brief.", messages)
        return Json.parseToJsonElement(format.requestBody(model, request)).jsonObject
    }

    /** Every event in [stream], read as the client reads it. */
    private fun read(stream: String): List<LlmEvent> {
        val events = ServerSentEventReader(okio.Buffer().writeUtf8(stream))
        val reader = format.replyReader()
        return generateSequence { events.next() }.flatMap { reader.read(it) }.toList()
    }

    private fun event(chunk: String) = ServerSentEvent(null, chunk.removePrefix("data: ").trim())
}
