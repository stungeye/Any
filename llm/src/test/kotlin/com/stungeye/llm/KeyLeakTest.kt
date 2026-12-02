package com.stungeye.llm

import com.stungeye.llm.ClientHarness.Companion.KEY
import com.stungeye.llm.LlmEvent.Failed
import com.stungeye.llm.LlmEvent.Text
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/** Groundwork for the core rule: generated apps never see API keys. Run for each format. */
@RunWith(Parameterized::class)
internal class KeyLeakTest(private val format: FormatFixture) {

    @get:Rule val temp = TemporaryFolder()

    private lateinit var harness: ClientHarness

    @Before
    fun open() {
        harness = ClientHarness(temp.newFolder(), format.providerType)
    }

    @After fun close() = harness.close()

    @Test
    fun `a key echoed in the text, split across pieces, is taken out`() {
        val events = eventsWhenServerSends { key ->
            format.reply(listOf("Your key is ${key.take(5)}", "${key.drop(5)}.", " Bye"), 1, 1)
        }

        assertNoKeyIn(events)
        assertEquals(
            "Your key is [key]. Bye",
            events.filterIsInstance<Text>().joinToString("") { it.text },
        )
    }

    @Test
    fun `a text that only starts like the key is passed on whole`() {
        val events = eventsWhenServerSends { key ->
            format.reply(listOf(key.take(5), " Bye"), 1, 1)
        }

        assertEquals(
            "${KEY.take(5)} Bye",
            events.filterIsInstance<Text>().joinToString("") { it.text },
        )
    }

    @Test
    fun `most of a key, at the end of a reply cut off by the token limit, is taken out`() {
        val events = eventsWhenServerSends { key ->
            format.cutOff(listOf("Your key is ${key.dropLast(1)}"))
        }

        assertNoKeyIn(events, KEY.dropLast(1))
        assertEquals(
            listOf(Text("Your key is "), Text("[key]"), Failed(LlmError.OUT_OF_TOKENS)),
            events,
        )
    }

    @Test
    fun `a key echoed in a rejected request is taken out`() {
        val events = eventsWhenServerSends(code = 400) { key -> format.errorBody(400, "Bad: $key") }

        assertEquals(listOf(Failed(LlmError.REJECTED, "Bad: [key]")), events)
    }

    @Test
    fun `a key echoed with a bad key error is not shown`() {
        val events = eventsWhenServerSends(code = 401) { key -> format.errorBody(401, "Bad: $key") }

        assertEquals(listOf(Failed(LlmError.BAD_KEY)), events)
    }

    @Test
    fun `a key echoed in an error in the stream is taken out`() {
        val events = eventsWhenServerSends { key -> format.rateLimitMidStream(listOf("Hi"), key) }

        assertNoKeyIn(events)
        assertEquals(Failed(LlmError.RATE_LIMIT, "[key]"), events.last())
    }

    @Test
    fun `a redirect is not followed, so the other server gets nothing`() {
        httpsServer().use { other ->
            val model = harness.saveModel()
            harness.server.enqueue(
                MockResponse.Builder()
                    .code(307)
                    .setHeader("Location", other.url("/v1/elsewhere"))
                    .build()
            )

            assertEquals(listOf(Failed(LlmError.OTHER)), harness.events(model))
            assertEquals(0, other.requestCount)
        }
    }

    /** The server replies with what [body] makes of the key the request carried. */
    private fun eventsWhenServerSends(code: Int = 200, body: (String) -> String): List<LlmEvent> {
        val model = harness.saveModel()
        harness.server.dispatcher =
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest) =
                    MockResponse.Builder()
                        .code(code)
                        .body(body(format.keyOf(request).orEmpty()))
                        .build()
            }
        return harness.events(model)
    }

    private fun assertNoKeyIn(events: List<LlmEvent>, key: String = KEY) {
        assertFalse(events.toString(), events.toString().contains(key))
    }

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
