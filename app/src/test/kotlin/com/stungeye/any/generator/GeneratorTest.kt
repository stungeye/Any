package com.stungeye.any.generator

import com.stungeye.any.apps.AppGrants
import com.stungeye.any.apps.AssetReader
import com.stungeye.any.apps.SHELL_VERSION
import com.stungeye.any.testing.FakeAppStore
import com.stungeye.any.testing.FakeLlm
import com.stungeye.llm.LlmError
import com.stungeye.llm.LlmEvent
import com.stungeye.llm.LlmMessage
import com.stungeye.llm.LlmRequest
import com.stungeye.llm.LlmRole
import com.stungeye.llm.SavedModelId
import com.stungeye.llm.StopReason
import java.io.IOException
import java.util.UUID
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class GeneratorTest {

    private val llm = FakeLlm()
    private val store = FakeAppStore()
    private val assetsRead = mutableListOf<String>()
    private val assets = AssetReader { path ->
        assetsRead += path
        "The system prompt."
    }
    private val generator =
        Generator(llm.client, store, assets, now = { NOW }, dispatcher = Dispatchers.Unconfined)

    @Test
    fun make_sendsTheSystemPromptAndTheUsersWords_toThePickedModel() = runTest {
        reply(REPLY)

        generator.make("A focus timer.", MODEL).toList()

        assertEquals(listOf("generator/system.md"), assetsRead)
        assertEquals(
            listOf(
                LlmRequest(
                    MODEL,
                    "The system prompt.",
                    listOf(LlmMessage(LlmRole.USER, "A focus timer.")),
                )
            ),
            llm.requests,
        )
    }

    @Test
    fun make_tellsHowManyCharactersHaveCome_asTheyCome() = runTest {
        llm.replies.send(LlmEvent.Text("<app-"))
        reply(REPLY.removePrefix("<app-"))

        val progress =
            generator.make("A focus timer.", MODEL).toList().filterIsInstance<MakeEvent.Progress>()

        assertEquals(listOf(5, REPLY.length).map { MakeEvent.Progress(it) }, progress)
    }

    @Test
    fun make_withAGoodReply_savesANewApp_andSaysWhich() = runTest {
        reply(REPLY)

        val last = generator.make("A focus timer.", MODEL).toList().last()

        val app = store.apps.values.single()
        assertEquals(MakeEvent.Made(app.info), last)
        assertEquals("Pomodoro", app.info.name)
        assertEquals("A focus timer.", app.info.description)
        assertEquals(1, app.info.formatVersion)
        assertEquals(NOW, app.info.created)
        assertEquals(NOW, app.info.updated)
        assertEquals(SHELL_VERSION, app.info.shellVersion)
        assertEquals(null, app.info.sourceUrl)
        assertEquals("# Pomodoro", app.spec)
        assertEquals("<main>Pomodoro</main>", app.html)
    }

    // Core rule: each app runs in its own origin, which comes from its ID.
    @Test
    fun make_givesEachNewAppItsOwnRandomId() = runTest {
        reply(REPLY)
        generator.make("A focus timer.", MODEL).toList()
        reply(REPLY)
        generator.make("A focus timer.", MODEL).toList()

        val ids = store.apps.keys.map { it.value }
        assertEquals(2, ids.size)
        assertNotEquals(ids[0], ids[1])
        ids.forEach { UUID.fromString(it) }
    }

    // Core rule: the user assigns each app's model, so a new app starts with none, and no hosts.
    @Test
    fun make_savesTheNewAppWithNoGrants() = runTest {
        reply(REPLY)

        generator.make("A focus timer.", MODEL).toList()

        assertEquals(AppGrants(), store.readGrants(store.apps.keys.single()))
        assertEquals(emptyMap<Any, Any>(), store.grants)
    }

    @Test
    fun make_whenTheCallFails_savesNothing_andSaysWhy() = runTest {
        llm.replies.send(LlmEvent.Failed(LlmError.OFFLINE, "No route"))

        val last = generator.make("A focus timer.", MODEL).toList().last()

        assertEquals(MakeEvent.Failed(MakeFailure.CallFailed(LlmError.OFFLINE, "No route")), last)
        assertEquals(0, store.apps.size)
    }

    @Test
    fun make_whenTheReplyIsCutOffByTheTokenLimit_savesNothing_andSaysSo() = runTest {
        llm.replies.send(LlmEvent.Text(REPLY.substringBefore("<app-html>")))
        llm.replies.send(LlmEvent.Failed(LlmError.OUT_OF_TOKENS))

        val last = generator.make("A focus timer.", MODEL).toList().last()

        assertEquals(MakeEvent.Failed(MakeFailure.CutOff), last)
        assertEquals(0, store.apps.size)
    }

    // Providers end a refusal with this stop reason. Its text may even pass the checks.
    @Test
    fun make_whenTheModelRefuses_savesNothing_andSaysSo() = runTest {
        llm.replies.send(LlmEvent.Text(REPLY))
        llm.replies.send(LlmEvent.Done(StopReason.CONTENT_FILTER, 10, 20))

        val last = generator.make("A focus timer.", MODEL).toList().last()

        assertEquals(MakeEvent.Failed(MakeFailure.Refused), last)
        assertEquals(0, store.apps.size)
    }

    @Test
    fun make_whenTheReplyFailsACheck_savesNothing_andSaysWhich() = runTest {
        reply(REPLY.replace("<main>", "<!doctype html><main>"))

        val last = generator.make("A focus timer.", MODEL).toList().last()

        assertEquals(MakeEvent.Failed(MakeFailure.BadReply(ReplyProblem.WHOLE_PAGE)), last)
        assertEquals(0, store.apps.size)
    }

    @Test
    fun make_whenTheAppCannotBeSaved_saysSo() = runTest {
        store.saveFailure = IOException("disk full")
        reply(REPLY)

        val last = generator.make("A focus timer.", MODEL).toList().last()

        assertEquals(MakeEvent.Failed(MakeFailure.NotSaved), last)
    }

    @Test
    fun make_stopped_savesNothing_andEndsTheCall() = runTest {
        llm.replies.send(LlmEvent.Text(REPLY))
        val making = launch { generator.make("A focus timer.", MODEL).collect {} }
        runCurrent()
        assertEquals(1, llm.openCalls)

        making.cancel()
        runCurrent()

        assertEquals(0, llm.openCalls)
        assertEquals(0, store.apps.size)
    }

    private suspend fun reply(text: String) {
        llm.replies.send(LlmEvent.Text(text))
        llm.replies.send(LlmEvent.Done(StopReason.END, 10, 20))
    }

    private companion object {
        val MODEL = SavedModelId("m1")
        val NOW = Instant.parse("2026-12-05T10:00:00Z")
        val REPLY =
            """<app-json>{ "name": "Pomodoro", "description": "A focus timer." }</app-json>
<spec-md># Pomodoro</spec-md>
<app-html><main>Pomodoro</main></app-html>"""
    }
}
