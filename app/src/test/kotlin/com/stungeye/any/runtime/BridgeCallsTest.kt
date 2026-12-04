package com.stungeye.any.runtime

import com.stungeye.any.apps.AppGrants
import com.stungeye.any.apps.AppId
import com.stungeye.any.testing.FakeAppStore
import com.stungeye.any.testing.FakeLlm
import com.stungeye.any.testing.testApp
import com.stungeye.any.testing.testModel
import com.stungeye.any.testing.testProvider
import com.stungeye.llm.LlmError
import com.stungeye.llm.LlmEvent
import com.stungeye.llm.LlmMessage
import com.stungeye.llm.LlmRequest
import com.stungeye.llm.LlmRole
import com.stungeye.llm.SavedModel
import com.stungeye.llm.SavedModelId
import com.stungeye.llm.StopReason
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BridgeCallsTest {

    private val llm = FakeLlm()
    private val store = FakeAppStore()
    private val questions = FakeQuestions()
    private val answers = mutableListOf<JsonObject>()

    private val app = AppId("a1")
    private val fast = testModel(id = "m1", name = "Fast")
    private val smart = testModel(id = "m2", name = "Smart")

    @Test
    fun llm_first_asksForAModel_withTheDefaultPicked() = runTest {
        llm.add(testProvider())
        llm.addModel(fast)
        llm.addModel(smart)
        llm.snapshot.value = llm.snapshot.value.copy(defaultModelId = smart.id)
        val bridge = bridge()

        bridge.call(llmCall(1), ::answer)
        runCurrent()

        assertEquals(listOf(ModelQuestion(listOf(fast, smart), smart.id)), questions.asked)
    }

    @Test
    fun llm_theModelPicked_isSaved_andUsed_andLaterCallsDoNotAsk() = runTest {
        withModels()
        val bridge = bridge()
        bridge.call(llmCall(1), ::answer)
        runCurrent()

        questions.answers.send(smart.id)
        runCurrent()
        bridge.call(llmCall(2), ::answer)
        runCurrent()

        assertEquals(AppGrants(model = smart.id), store.readGrants(app))
        assertEquals(1, questions.asked.size)
        assertEquals(listOf(smart.id, smart.id), llm.requests.map { it.modelId })
    }

    @Test
    fun llm_cancel_failsWithNoModel_andTheNextCallAsksAgain() = runTest {
        withModels()
        val bridge = bridge()
        bridge.call(llmCall(1), ::answer)
        runCurrent()

        questions.answers.send(null)
        runCurrent()

        assertEquals(listOf(failed(1, "no-model")), answers.map { it.withoutMessage() })
        assertEquals(AppGrants(), store.readGrants(app))

        bridge.call(llmCall(2), ::answer)
        runCurrent()
        assertEquals(2, questions.asked.size)
    }

    @Test
    fun llm_withNoSavedModels_tellsTheUser_thenFailsWithNoModel() = runTest {
        val bridge = bridge()

        bridge.call(llmCall(1), ::answer)
        runCurrent()

        assertEquals(1, questions.noModelNotices)
        assertEquals(emptyList<ModelQuestion>(), questions.asked)
        assertEquals(listOf(failed(1, "no-model")), answers.map { it.withoutMessage() })
    }

    @Test
    fun llm_whenTheAssignedModelWasDeleted_asksAgain() = runTest {
        withModels()
        store.saveGrants(app, AppGrants(model = SavedModelId("deleted")))
        val bridge = bridge()

        bridge.call(llmCall(1), ::answer)
        runCurrent()

        assertEquals(1, questions.asked.size)
    }

    @Test
    fun llm_twoCallsWaitingOnTheModel_shareOneQuestion() = runTest {
        withModels()
        val bridge = bridge()
        bridge.call(llmCall(1), ::answer)
        bridge.call(llmCall(2), ::answer)
        runCurrent()

        questions.answers.send(null)
        runCurrent()

        assertEquals(1, questions.asked.size)
        assertEquals(
            listOf(failed(1, "no-model"), failed(2, "no-model")),
            answers.map { it.withoutMessage() },
        )
    }

    @Test
    fun llm_sendsTheCallToTheModel_streamsEachPartInOrder_thenTheWholeText() = runTest {
        withModels(assigned = fast)
        val bridge = bridge()

        bridge.call(
            """{"id":1,"kind":"llm","system":"Be brief.","messages":[""" +
                """{"role":"user","text":"Hi"}]}""",
            ::answer,
        )
        llm.replies.send(LlmEvent.Text("Hel"))
        llm.replies.send(LlmEvent.Text("lo"))
        llm.replies.send(LlmEvent.Done(StopReason.END, 1, 2))
        runCurrent()

        assertEquals(
            listOf(LlmRequest(fast.id, "Be brief.", listOf(LlmMessage(LlmRole.USER, "Hi")))),
            llm.requests,
        )
        assertEquals(
            listOf(text(1, "Hel"), text(1, "lo"), done(1, "Hello")),
            answers,
        )
    }

    @Test
    fun llm_eachError_failsWithItsCode() = runTest {
        withModels(assigned = fast)
        val bridge = bridge()
        val codes =
            mapOf(
                LlmError.NO_KEY to "failed",
                LlmError.BAD_KEY to "failed",
                LlmError.RATE_LIMIT to "rate-limit",
                LlmError.OFFLINE to "offline",
                LlmError.TIMEOUT to "timeout",
                LlmError.REJECTED to "failed",
                LlmError.OUT_OF_TOKENS to "failed",
                LlmError.OTHER to "failed",
            )
        assertEquals(LlmError.entries.toSet(), codes.keys)

        codes.keys.forEachIndexed { index, error ->
            bridge.call(llmCall(index), ::answer)
            llm.replies.send(LlmEvent.Failed(error))
            runCurrent()
        }

        assertEquals(
            codes.values.mapIndexed { index, code -> failed(index, code) },
            answers.map { it.withoutMessage() },
        )
    }

    @Test
    fun llm_failure_givesTheProvidersText() = runTest {
        withModels(assigned = fast)
        val bridge = bridge()

        bridge.call(llmCall(1), ::answer)
        llm.replies.send(LlmEvent.Failed(LlmError.REJECTED, "Unknown model 'gemini-flash'."))
        runCurrent()

        assertEquals(
            "The provider rejected the call. It said: Unknown model 'gemini-flash'.",
            answers.single().message,
        )
    }

    @Test
    fun llm_badKey_leavesOutTheProvidersText() = runTest {
        withModels(assigned = fast)
        val bridge = bridge()

        bridge.call(llmCall(1), ::answer)
        llm.replies.send(LlmEvent.Failed(LlmError.BAD_KEY, "made-up provider text"))
        runCurrent()

        assertFalse(answers.toString(), answers.toString().contains("made-up provider text"))
    }

    @Test
    fun call_thatIsBad_failsWithBadRequest_andItsId() = runTest {
        val bridge = bridge()

        bridge.call("""{"id":4,"kind":"llm","messages":[]}""", ::answer)
        runCurrent()

        assertEquals(listOf(failed(4, "bad-request")), answers.map { it.withoutMessage() })
    }

    @Test
    fun llm_whenTheSettingsCannotBeRead_fails() = runTest {
        llm.readFails = true
        val bridge = bridge()

        bridge.call(llmCall(1), ::answer)
        runCurrent()

        assertEquals(listOf(failed(1, "failed")), answers.map { it.withoutMessage() })
    }

    // Such as a reply to a page that is gone. Any must not crash.
    @Test
    fun llm_whenAReplyCannotBeSent_endsTheCall() = runTest {
        withModels(assigned = fast)
        val bridge = bridge()

        bridge.call(llmCall(1)) { throw IllegalStateException("made-up failure") }
        llm.replies.send(LlmEvent.Text("Hel"))
        runCurrent()

        assertEquals(0, llm.openCalls)
    }

    @Test
    fun llm_whenSomethingUnexpectedFails_failsTheCall() = runTest {
        withModels()
        store.readGrantsFailure = IllegalStateException("made-up failure")
        val bridge = bridge()

        bridge.call(llmCall(1), ::answer)
        runCurrent()

        assertEquals(listOf(failed(1, "failed")), answers.map { it.withoutMessage() })
    }

    @Test
    fun cancelAll_cancelsEveryCallAndOpenQuestion_andSendsNothingMore() = runTest {
        withModels()
        val bridge = bridge()
        bridge.call(llmCall(1), ::answer)
        runCurrent()
        questions.answers.send(fast.id)
        runCurrent()
        llm.replies.send(LlmEvent.Text("Hel"))
        runCurrent()
        store.grants.clear()
        bridge.call(llmCall(2), ::answer)
        runCurrent()

        bridge.cancelAll()
        runCurrent()
        llm.replies.send(LlmEvent.Text("lo"))
        runCurrent()

        assertEquals(0, llm.openCalls)
        assertEquals(0, questions.open)
        assertEquals(listOf(text(1, "Hel")), answers)
    }

    @Test
    fun cancelAll_leavesTheBridgeReadyForTheNextPage() = runTest {
        withModels(assigned = fast)
        val bridge = bridge()
        bridge.cancelAll()

        bridge.call(llmCall(1), ::answer)
        llm.replies.send(LlmEvent.Done(StopReason.END, 1, 1))
        runCurrent()

        assertEquals(listOf(done(1, "")), answers)
    }

    private fun TestScope.bridge() =
        BridgeCalls(app, llm.client, llm.settings, store, questions, backgroundScope)

    private suspend fun withModels(assigned: SavedModel? = null) {
        store.save(testApp(id = app.value))
        llm.add(testProvider())
        llm.addModel(fast)
        llm.addModel(smart)
        if (assigned != null) store.saveGrants(app, AppGrants(model = assigned.id))
    }

    private fun answer(json: String) {
        answers += Json.parseToJsonElement(json) as JsonObject
    }

    private fun llmCall(id: Int) =
        """{"id":$id,"kind":"llm","messages":[{"role":"user","text":"Hi"}]}"""

    private fun text(id: Int, text: String) = buildJsonObject {
        put("id", id)
        put("type", "text")
        put("text", text)
    }

    private fun done(id: Int, text: String) = buildJsonObject {
        put("id", id)
        put("type", "done")
        put("value", text)
    }

    private fun failed(id: Int, code: String) = buildJsonObject {
        put("id", id)
        put("type", "error")
        put("code", code)
    }

    private fun JsonObject.withoutMessage() = JsonObject(this - "message")

    private val JsonObject.message
        get() = (get("message") as JsonPrimitive).content
}

private data class ModelQuestion(val models: List<SavedModel>, val picked: SavedModelId?)

/** Each model question takes the next of [answers]. */
private class FakeQuestions : BridgeQuestions {
    val asked = mutableListOf<ModelQuestion>()
    val answers = Channel<SavedModelId?>(Channel.UNLIMITED)
    var noModelNotices = 0
    var open = 0

    override suspend fun askForModel(
        models: List<SavedModel>,
        picked: SavedModelId?,
    ): SavedModelId? {
        open++
        return try {
            asked += ModelQuestion(models, picked)
            answers.receive()
        } finally {
            open--
        }
    }

    override suspend fun tellNoModels() {
        noModelNotices++
    }
}
