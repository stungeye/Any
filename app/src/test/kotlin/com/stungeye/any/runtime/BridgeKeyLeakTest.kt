package com.stungeye.any.runtime

import com.stungeye.any.apps.AppGrants
import com.stungeye.any.apps.AppId
import com.stungeye.any.testing.FakeAppStore
import com.stungeye.any.testing.testApp
import com.stungeye.llm.FakeProvider
import com.stungeye.llm.FakeProvider.Companion.KEY
import com.stungeye.llm.SavedModel
import com.stungeye.llm.SavedModelId
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Core rule: generated apps never see API keys. Calls go through the bridge and the library's real
 * client to a provider that sends the key back in every way it can. Nothing the page gets holds it.
 */
class BridgeKeyLeakTest {

    @get:Rule val temp = TemporaryFolder()

    private lateinit var provider: FakeProvider
    private val store = FakeAppStore()
    private val app = AppId("a1")

    @Before
    fun open() {
        provider = FakeProvider(temp.newFolder())
        runBlocking {
            store.save(testApp(id = app.value))
            store.updateGrants(app) { AppGrants(model = provider.model.id) }
        }
    }

    @After fun close() = provider.close()

    @Test
    fun aKeyEchoedInTheReply_splitAcrossParts_isTakenOut() {
        val answers = answersWhenProviderSends { key ->
            chunk("Your key is ${key.take(5)}") + chunk("${key.drop(5)}.") + END
        }

        assertNoKeyIn(answers)
        assertTrue(answers.toString(), answers.last().contains("\"value\":\"Your key is [key].\""))
    }

    @Test
    fun aKeyEchoedInARejectedCall_isTakenOut() {
        val answers = answersWhenProviderSends(code = 400) { key -> errorBody(400, "Bad: $key") }

        assertNoKeyIn(answers)
        assertTrue(answers.toString(), answers.single().contains("Bad: [key]"))
    }

    @Test
    fun aKeyEchoedWithABadKeyError_isNotPassedOn() {
        val answers = answersWhenProviderSends(code = 401) { key -> errorBody(401, "Bad: $key") }

        assertNoKeyIn(answers)
        assertFalse(answers.toString(), answers.toString().contains("Bad:"))
    }

    @Test
    fun aKeyEchoedInAnErrorInTheStream_isTakenOut() {
        val answers = answersWhenProviderSends { key ->
            chunk("Hi") + "data: {\"error\":{\"code\":429,\"message\":\"$key\"},\"choices\":[]}\n\n"
        }

        assertNoKeyIn(answers)
        assertEquals(2, answers.size)
    }

    /** What the page gets for one `any.llm` call, when the provider answers with [body]. */
    private fun answersWhenProviderSends(code: Int = 200, body: (String) -> String): List<String> {
        provider.server.dispatcher =
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val key = request.headers["Authorization"].orEmpty().removePrefix("Bearer ")
                    return MockResponse.Builder().code(code).body(body(key)).build()
                }
            }
        val answers = mutableListOf<String>()
        val ended = CompletableDeferred<Unit>()
        runBlocking {
            val bridge =
                BridgeCalls(
                    app,
                    provider.client,
                    provider.settings,
                    { _, _ -> error("No call reaches a host.") },
                    store,
                    NO_QUESTIONS,
                    this,
                )
            bridge.call(CALL) { answer ->
                answers += answer
                if (!answer.contains("\"type\":\"text\"")) ended.complete(Unit)
            }
            withTimeout(20.seconds) { ended.await() }
            // The bridge's calls live as long as their scope, like a page's.
            coroutineContext.cancelChildren()
        }
        return answers
    }

    private fun assertNoKeyIn(answers: List<String>) {
        assertTrue("The provider got no call.", provider.server.requestCount > 0)
        assertFalse(answers.toString(), answers.toString().contains(KEY))
    }

    private companion object {
        const val CALL = """{"id":1,"kind":"llm","messages":[{"role":"user","text":"Hi"}]}"""

        const val END =
            "data: {\"choices\":[{\"index\":0,\"delta\":{},\"finish_reason\":\"stop\"}]}\n\n" +
                "data: [DONE]\n\n"

        fun chunk(text: String) =
            "data: {\"choices\":[{\"index\":0,\"delta\":{\"content\":\"$text\"}," +
                "\"finish_reason\":null}]}\n\n"

        fun errorBody(code: Int, message: String) =
            "{\"error\":{\"code\":$code,\"message\":\"$message\"}}"

        val NO_QUESTIONS =
            object : BridgeQuestions {
                override suspend fun askForModel(
                    models: List<SavedModel>,
                    picked: SavedModelId?,
                ) = error("The model is assigned, so nothing asks.")

                override suspend fun tellNoModels() = error("The model is saved.")

                override suspend fun askForHost(host: String) = error("No call reaches a host.")
            }
    }
}
