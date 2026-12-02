package com.stungeye.llm

import com.stungeye.llm.ClientHarness.Companion.KEY
import com.stungeye.llm.LlmEvent.Done
import com.stungeye.llm.LlmEvent.Failed
import com.stungeye.llm.LlmEvent.Text
import java.io.File
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/** The behaviour every wire format shares, run once for each format. */
@RunWith(Parameterized::class)
internal class LlmClientFormatTest(private val format: FormatFixture) {

    @get:Rule val temp = TemporaryFolder()

    private lateinit var folder: File
    private lateinit var harness: ClientHarness

    @Before
    fun open() {
        folder = temp.newFolder()
        harness = ClientHarness(folder, format.providerType)
    }

    @After fun close() = harness.close()

    @Test
    fun `streams the text, then done with the token counts`() {
        val model = harness.saveModel()
        harness.enqueue(format.reply(listOf("Hel", "lo"), inputTokens = 12, outputTokens = 3))

        val events = harness.events(model)

        assertEquals(listOf(Text("Hel"), Text("lo"), Done(StopReason.END, 12, 3)), events)
    }

    @Test
    fun `an empty text event between two pieces gives no text`() {
        val model = harness.saveModel()
        harness.enqueue(format.reply(listOf("Hel", "", "lo"), inputTokens = 12, outputTokens = 3))

        val events = harness.events(model)

        assertEquals(listOf(Text("Hel"), Text("lo"), Done(StopReason.END, 12, 3)), events)
    }

    @Test
    fun `sends the saved key`() {
        val model = harness.saveModel()
        harness.enqueue(format.reply(listOf("Hi"), 1, 1))

        harness.events(model)

        assertEquals(KEY, format.keyOf(harness.takeRequest()))
    }

    @Test
    fun `sends the key without the spaces or line break at its ends`() {
        val model = harness.saveModel(key = " $KEY\r\n")
        harness.enqueue(format.reply(listOf("Hi"), 1, 1))

        harness.events(model)

        assertEquals(KEY, format.keyOf(harness.takeRequest()))
    }

    @Test
    fun `sends the effort`() {
        val model = harness.saveModel(effort = Effort.HIGH)
        harness.enqueue(format.reply(listOf("Hi"), 1, 1))

        harness.events(model)

        assertEquals("high", format.effortOf(requestBody()))
    }

    @Test
    fun `sends no effort for model default`() {
        val model = harness.saveModel(effort = Effort.MODEL_DEFAULT)
        harness.enqueue(format.reply(listOf("Hi"), 1, 1))

        harness.events(model)

        assertNull(format.effortOf(requestBody()))
    }

    @Test
    fun `a model that is not saved fails`() {
        val model = harness.saveModel().copy(id = SavedModelId("not saved"))

        assertEquals(listOf(Failed(LlmError.OTHER)), harness.events(model))
    }

    @Test
    fun `a call fails when the disk cannot read the settings`() {
        // A folder in the file's place is one thing that the disk cannot read.
        File(folder, "settings.json").mkdirs()

        assertEquals(listOf(Failed(LlmError.OTHER)), harness.events(testModel()))
    }

    @Test
    fun `no key fails, and sends nothing`() {
        val model = harness.saveModel(key = null)

        assertEquals(listOf(Failed(LlmError.NO_KEY)), harness.events(model))
        assertEquals(0, harness.server.requestCount)
    }

    @Test
    fun `a key with a line break inside is a bad key, and sends nothing`() {
        val model = harness.saveModel(key = "made-up\nkey")

        assertEquals(listOf(Failed(LlmError.BAD_KEY)), harness.events(model))
        assertEquals(0, harness.server.requestCount)
    }

    @Test
    fun `status 401 is a bad key, without the provider's words`() {
        assertStatusFails(401, Failed(LlmError.BAD_KEY))
    }

    @Test
    fun `status 429 is a rate limit`() {
        assertStatusFails(429, Failed(LlmError.RATE_LIMIT, "Slow down."))
    }

    @Test
    fun `status 400 is a rejected request, with the provider's words`() {
        assertStatusFails(400, Failed(LlmError.REJECTED, "Slow down."))
    }

    @Test
    fun `status 403 is a rejected request`() {
        assertStatusFails(403, Failed(LlmError.REJECTED, "Slow down."))
    }

    @Test
    fun `status 408 is a timeout, and the call is not sent again`() {
        val model = harness.saveModel()
        harness.enqueue(format.errorBody(408, "Slow down."), 408)
        // With retryOnConnectionFailure, OkHttp would send the call again and get this.
        harness.enqueue(format.reply(listOf("Hi"), 1, 1))

        assertEquals(listOf(Failed(LlmError.TIMEOUT, "Slow down.")), harness.events(model))
        assertEquals(1, harness.server.requestCount)
    }

    @Test
    fun `status 503 asking to wait 0 seconds is not sent again`() {
        val model = harness.saveModel()
        harness.server.enqueue(
            MockResponse.Builder()
                .code(503)
                .setHeader("Retry-After", "0")
                .body(format.errorBody(503, "Busy."))
                .build()
        )
        // OkHttp itself sends a call again after this, unless the client stops it.
        harness.enqueue(format.reply(listOf("Hi"), 1, 1))

        assertEquals(listOf(Failed(LlmError.OTHER, "Busy.")), harness.events(model))
        assertEquals(1, harness.server.requestCount)
    }

    @Test
    fun `a provider saved without https, by editing the file, gets no request`() {
        MockWebServer().use { plain ->
            plain.start()
            val model = harness.saveModelUnchecked(baseUrl = plain.url("/v1").toString())
            plain.enqueue(MockResponse.Builder().body(format.reply(listOf("Hi"), 1, 1)).build())

            assertEquals(listOf(Failed(LlmError.OTHER)), harness.events(model))
            assertEquals(0, plain.requestCount)
        }
    }

    @Test
    fun `an unexpected error fails the call instead of throwing`() {
        val model = harness.saveModel()
        harness.vault.beforeRead = { throw IllegalStateException("made-up failure") }

        assertEquals(listOf(Failed(LlmError.OTHER)), harness.events(model))
    }

    @Test
    fun `status 500 is other`() {
        assertStatusFails(500, Failed(LlmError.OTHER, "Slow down."))
    }

    @Test
    fun `an error body that is not JSON gives no provider words`() {
        val model = harness.saveModel()
        harness.enqueue("<html>Bad gateway</html>", code = 502)

        assertEquals(listOf(Failed(LlmError.OTHER)), harness.events(model))
    }

    @Test
    fun `no server is offline`() {
        val model = harness.saveModel()
        harness.server.close()

        assertEquals(listOf(Failed(LlmError.OFFLINE)), harness.events(model))
    }

    @Test
    fun `no data in time is a timeout, and the text so far stays`() {
        ClientHarness(temp.newFolder(), format.providerType, readTimeout = 1.seconds).use {
            val model = it.saveModel()
            it.enqueueThenStall(format.textEvent("Hel"))

            assertEquals(listOf(Text("Hel"), Failed(LlmError.TIMEOUT)), it.events(model))
        }
    }

    @Test
    fun `a reply cut off by the token limit is out of tokens`() {
        val model = harness.saveModel()
        harness.enqueue(format.cutOff(listOf("Hel")))

        assertEquals(listOf(Text("Hel"), Failed(LlmError.OUT_OF_TOKENS)), harness.events(model))
    }

    @Test
    fun `an empty reply cut off by the token limit is out of tokens`() {
        val model = harness.saveModel()
        harness.enqueue(format.cutOff(emptyList()))

        assertEquals(listOf(Failed(LlmError.OUT_OF_TOKENS)), harness.events(model))
    }

    @Test
    fun `an error in the stream ends the call, and the text so far stays`() {
        val model = harness.saveModel()
        harness.enqueue(format.rateLimitMidStream(listOf("Hel"), "Slow down."))

        val events = harness.events(model)

        assertEquals(listOf(Text("Hel"), Failed(LlmError.RATE_LIMIT, "Slow down.")), events)
    }

    @Test
    fun `a stream that stops without an end fails, and the text so far stays`() {
        val model = harness.saveModel()
        harness.enqueue(format.textEvent("Hel"))

        assertEquals(listOf(Text("Hel"), Failed(LlmError.OTHER)), harness.events(model))
    }

    @Test
    fun `an event that is not JSON fails`() {
        val model = harness.saveModel()
        harness.enqueue(format.textEvent("Hel") + format.brokenEvent + format.textEvent("lo"))

        assertEquals(listOf(Text("Hel"), Failed(LlmError.OTHER)), harness.events(model))
    }

    @Test
    fun `stopping the collection cancels the request`() = runBlocking {
        val model = harness.saveModel()
        harness.enqueueThenStall(format.textEvent("Hel"))

        // The stall outlasts this timeout, so only cancelling can end the call in time.
        val first = withTimeout(5.seconds) { harness.stream(model).first() }

        assertEquals(Text("Hel"), first)
    }

    private fun assertStatusFails(code: Int, expected: Failed) {
        val model = harness.saveModel()
        harness.enqueue(format.errorBody(code, "Slow down."), code)

        assertEquals(listOf(expected), harness.events(model))
    }

    private fun requestBody() =
        Json.parseToJsonElement(checkNotNull(harness.takeRequest().body).utf8()).jsonObject

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun formats(): List<FormatFixture> =
            listOf(
                ChatCompletionsFixture,
                ClaudeMessagesFixture,
                OpenAiResponsesFixture,
                GeminiInteractionsFixture,
            )
    }
}
