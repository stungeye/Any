package com.stungeye.any.generator

import com.stungeye.any.apps.App
import com.stungeye.any.apps.AppGrants
import com.stungeye.any.apps.AssetReader
import com.stungeye.any.apps.HostGrant
import com.stungeye.any.apps.SHELL_VERSION
import com.stungeye.any.apps.TokenCounts
import com.stungeye.any.runtime.PageError
import com.stungeye.any.testing.FakeAppStore
import com.stungeye.any.testing.FakeLlm
import com.stungeye.any.testing.NEW_APP_REPLY
import com.stungeye.any.testing.testApp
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @Test
    fun make_savesTheCallsTokenCounts_andSaysThem() = runTest {
        reply(REPLY, inputTokens = 12_100, outputTokens = 3_450)

        val last = generator.make("A focus timer.", MODEL).toList().last()

        val tokens = TokenCounts(input = 12_100, output = 3_450)
        assertEquals(tokens, store.apps.values.single().info.tokens)
        assertEquals(tokens, (last as MakeEvent.Made).info.tokens)
    }

    @Test
    fun make_whenTheProviderSendsNoCounts_savesNone() = runTest {
        reply(REPLY, inputTokens = null, outputTokens = null)

        generator.make("A focus timer.", MODEL).toList()

        assertNull(store.apps.values.single().info.tokens)
    }

    @Test
    fun make_whenTheProviderSendsOneCount_savesThatOne() = runTest {
        reply(REPLY, inputTokens = null, outputTokens = 3_450)

        generator.make("A focus timer.", MODEL).toList()

        assertEquals(
            TokenCounts(input = null, output = 3_450),
            store.apps.values.single().info.tokens,
        )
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

    @Test
    fun change_sendsTheSystemPrompt_theAppsFiles_andTheUsersWords_toThePickedModel() = runTest {
        store.apps[APP.info.id] = APP
        reply(CHANGE)

        generator.change(APP.info.id, "Add a pause.", MODEL).toList()

        val request = llm.requests.single()
        assertEquals(MODEL, request.modelId)
        assertEquals("The system prompt.", request.system)
        val message = request.messages.single()
        assertEquals(LlmRole.USER, message.role)
        listOf(
                """<app-json>{"name":"Pomodoro","description":"A focus timer."}</app-json>""",
                "<spec-md>\n# Pomodoro\n</spec-md>",
                "<app-html>\n${APP.html}\n</app-html>",
                "Add a pause.",
            )
            .forEach { assertTrue(it, it in message.text) }
    }

    @Test
    fun fix_sendsEachErrorsMessagePlaceAndStack_withTheFiles() = runTest {
        store.apps[APP.info.id] = APP
        reply(CHANGE)
        val errors =
            listOf(
                PageError("Uncaught TypeError: x", 3, 5, "at add", "at add (app.html:3:5)\nat go"),
                PageError("Uncaught Error: no-model", null, null, null, null, inShell = true),
                PageError("Uncaught (in promise) nope", null, null, null, null),
            )

        generator.change(APP.info.id, "", MODEL, errors).toList()

        val text = llm.requests.single().messages.single().text
        listOf(
                "<app-html>\n${APP.html}\n</app-html>",
                "Error 1: Uncaught TypeError: x\n" +
                    "Place: app.html line 3, column 5\n" +
                    "Stack:\nat add (app.html:3:5)\nat go\n",
                "Error 2: Uncaught Error: no-model\nPlace: in Any's shell\n",
                "Error 3: Uncaught (in promise) nope\nPlace: unknown\n",
            )
            .forEach { assertTrue(text, it in text) }
        assertFalse(text, "The user adds" in text)
        assertEquals(
            "<main><button>Start</button><button>Pause</button></main>",
            store.apps.getValue(APP.info.id).html,
        )
    }

    @Test
    fun fix_ofARejectionWithNoPlace_saysThePlaceIsUnknown_andPointsToTheStack() = runTest {
        store.apps[APP.info.id] = APP
        reply(CHANGE)
        val rejection =
            PageError(
                "Uncaught (in promise) Error: nope",
                null,
                null,
                "at load",
                "at load (app.html:7:3)",
            )

        generator.change(APP.info.id, "", MODEL, listOf(rejection)).toList()

        val text = llm.requests.single().messages.single().text
        assertTrue(text, "Place: unknown, see the stack\nStack:\nat load (app.html:7:3)" in text)
        assertFalse(text, "not in app.html" in text)
    }

    @Test
    fun fix_withANote_sendsItAfterTheErrors() = runTest {
        store.apps[APP.info.id] = APP
        reply(CHANGE)
        val error = PageError("Uncaught Error: boom", 3, 5, null, null)

        generator
            .change(APP.info.id, "It broke when I tapped Start.", MODEL, listOf(error))
            .toList()

        val text = llm.requests.single().messages.single().text
        assertTrue(text, text.endsWith("The user adds:\n\nIt broke when I tapped Start."))
        assertTrue(
            text,
            text.indexOf("Error 1: Uncaught Error: boom") < text.indexOf("The user adds"),
        )
    }

    @Test
    fun change_ofAnAppWithNoSpec_asksForOne() = runTest {
        store.apps[APP.info.id] = APP.copy(spec = null)
        reply(CHANGE)

        generator.change(APP.info.id, "Add a pause.", MODEL).toList()

        val text = llm.requests.single().messages.single().text
        assertFalse(text, "<spec-md>" in text)
        assertTrue(text, "has no spec.md yet" in text)
    }

    @Test
    fun change_withAGoodReply_savesTheEditedApp_underItsOwnId_andSaysSo() = runTest {
        store.apps[APP.info.id] = APP

        reply(CHANGE)
        val last = generator.change(APP.info.id, "Add a pause.", MODEL).toList().last()

        val app = store.apps.values.single()
        assertEquals(MakeEvent.Made(app.info), last)
        assertEquals(
            APP.info.copy(updated = NOW, tokens = TokenCounts(10, 20), changedOnPhone = true),
            app.info,
        )
        assertEquals("# Pomodoro\n\nWith a pause.", app.spec)
        assertEquals("<main><button>Start</button><button>Pause</button></main>", app.html)
    }

    // Sync must never overwrite the change. The hashes still say which files it came from.
    @Test
    fun change_marksTheAppAsChangedOnThePhone_andKeepsItsHashes() = runTest {
        val hashes = mapOf("app.json" to "1", "app.html" to "2")
        store.apps[APP.info.id] = APP.copy(info = APP.info.copy(sourceHashes = hashes))

        reply(CHANGE)
        generator.change(APP.info.id, "Add a pause.", MODEL).toList()

        val info = store.apps.values.single().info
        assertTrue(info.changedOnPhone)
        assertEquals(hashes, info.sourceHashes)
    }

    @Test
    fun change_withErrorsToFix_marksTheAppAsChangedOnThePhone() = runTest {
        store.apps[APP.info.id] = APP

        reply(CHANGE)
        generator.change(APP.info.id, "", MODEL, listOf(PageError("Oops", 1, 1, null))).toList()

        assertTrue(store.apps.values.single().info.changedOnPhone)
    }

    // A sample built on Windows may ship with CRLF line endings. Models write LF.
    @Test
    fun change_ofAnAppWithWindowsLineEndings_appliesEditsWrittenWithPlainOnes() = runTest {
        store.apps[APP.info.id] = APP.copy(html = "<main>\r\n<button>Start</button>\r\n</main>")

        reply(
            "<spec-md># Pomodoro</spec-md><edit><find><button>Start</button>\n</main></find>" +
                "<replace><button>Start</button>\n<button>Pause</button>\n</main></replace></edit>"
        )
        generator.change(APP.info.id, "Add a pause.", MODEL).toList()

        assertEquals(
            "<main>\n<button>Start</button>\n<button>Pause</button>\n</main>",
            store.apps.getValue(APP.info.id).html,
        )
    }

    @Test
    fun change_withAnAppJson_changesTheNameAndDescription() = runTest {
        store.apps[APP.info.id] = APP

        reply("""<app-json>{ "name": "Timer", "description": "Times." }</app-json>$CHANGE""")
        generator.change(APP.info.id, "Rename it.", MODEL).toList()

        val info = store.apps.getValue(APP.info.id).info
        assertEquals("Timer", info.name)
        assertEquals("Times.", info.description)
    }

    // Core rule: the user assigns each app's model, so a change keeps it, and the hosts too.
    @Test
    fun change_keepsTheAppsGrants() = runTest {
        store.apps[APP.info.id] = APP
        val grants =
            AppGrants(SavedModelId("m9"), mapOf("api.example.com" to HostGrant(allowed = true)))
        store.grants[APP.info.id] = grants

        reply(CHANGE)
        generator.change(APP.info.id, "Add a pause.", MODEL).toList()

        assertEquals(CHANGE_HTML, store.apps.getValue(APP.info.id).html)
        assertEquals(grants, store.readGrants(APP.info.id))
    }

    @Test
    fun change_whenAnEditDoesNotApply_asksOnceMore_withWhatFailed() = runTest {
        store.apps[APP.info.id] = APP

        reply(BAD_CHANGE)
        reply(CHANGE)
        val last = generator.change(APP.info.id, "Add a pause.", MODEL).toList().last()

        val (first, second) = llm.requests
        assertEquals(3, second.messages.size)
        assertEquals(first.messages.single(), second.messages[0])
        assertEquals(LlmMessage(LlmRole.ASSISTANT, BAD_CHANGE), second.messages[1])
        val retry = second.messages[2]
        assertEquals(LlmRole.USER, retry.role)
        assertTrue(retry.text, "Edit 1: its find matches nothing" in retry.text)
        assertEquals(MakeEvent.Made(store.apps.getValue(APP.info.id).info), last)
        assertEquals(CHANGE_HTML, store.apps.getValue(APP.info.id).html)
    }

    @Test
    fun change_savesTheCallsTokenCounts_inPlaceOfTheEarlierOnes() = runTest {
        store.apps[APP.info.id] = APP.withTokens(TokenCounts(input = 1, output = 2))

        reply(CHANGE, inputTokens = 300, outputTokens = 40)
        generator.change(APP.info.id, "Add a pause.", MODEL).toList()

        assertEquals(TokenCounts(300, 40), store.apps.getValue(APP.info.id).info.tokens)
    }

    @Test
    fun change_whenTheProviderSendsNoCounts_dropsTheEarlierOnes() = runTest {
        store.apps[APP.info.id] = APP.withTokens(TokenCounts(input = 1, output = 2))

        reply(CHANGE, inputTokens = null, outputTokens = null)
        generator.change(APP.info.id, "Add a pause.", MODEL).toList()

        assertNull(store.apps.getValue(APP.info.id).info.tokens)
    }

    @Test
    fun change_withARetry_addsBothCallsCounts() = runTest {
        store.apps[APP.info.id] = APP

        reply(BAD_CHANGE, inputTokens = 100, outputTokens = 10)
        reply(CHANGE, inputTokens = 250, outputTokens = 30)
        val last = generator.change(APP.info.id, "Add a pause.", MODEL).toList().last()

        assertEquals(TokenCounts(350, 40), store.apps.getValue(APP.info.id).info.tokens)
        assertEquals(TokenCounts(350, 40), (last as MakeEvent.Made).info.tokens)
    }

    @Test
    fun change_withARetry_whereOneCallSentNoCount_keepsThatCountUnknown() = runTest {
        store.apps[APP.info.id] = APP

        reply(BAD_CHANGE, inputTokens = null, outputTokens = 10)
        reply(CHANGE, inputTokens = 250, outputTokens = 30)
        generator.change(APP.info.id, "Add a pause.", MODEL).toList()

        assertEquals(TokenCounts(null, 40), store.apps.getValue(APP.info.id).info.tokens)
    }

    @Test
    fun change_whenAnEditFailsTwice_changesNothing_andSaysSo() = runTest {
        store.apps[APP.info.id] = APP

        reply(BAD_CHANGE)
        reply(BAD_CHANGE)
        val last = generator.change(APP.info.id, "Add a pause.", MODEL).toList().last()

        assertEquals(MakeEvent.Failed(MakeFailure.EditsFailed), last)
        assertEquals(2, llm.requests.size)
        assertEquals(APP, store.apps.getValue(APP.info.id))
    }

    @Test
    fun change_tellsHowManyCharactersHaveCome_throughTheRetry() = runTest {
        store.apps[APP.info.id] = APP

        reply(BAD_CHANGE)
        reply(CHANGE)
        val progress =
            generator
                .change(APP.info.id, "Add a pause.", MODEL)
                .toList()
                .filterIsInstance<MakeEvent.Progress>()

        val expected = listOf(BAD_CHANGE.length, BAD_CHANGE.length + CHANGE.length)
        assertEquals(expected.map { MakeEvent.Progress(it) }, progress)
    }

    @Test
    fun change_whenTheReplyFailsACheck_changesNothing_andDoesNotAskAgain() = runTest {
        store.apps[APP.info.id] = APP

        reply(CHANGE.substringAfter("</spec-md>"))
        val last = generator.change(APP.info.id, "Add a pause.", MODEL).toList().last()

        assertEquals(MakeEvent.Failed(MakeFailure.BadReply(ReplyProblem.MISSING_PART)), last)
        assertEquals(1, llm.requests.size)
        assertEquals(APP, store.apps.getValue(APP.info.id))
    }

    @Test
    fun change_whenTheEditedPageFailsACheck_changesNothing_andSaysWhich() = runTest {
        store.apps[APP.info.id] = APP

        reply(CHANGE.replace("<button>Pause</button>", "<!doctype html>"))
        val last = generator.change(APP.info.id, "Add a pause.", MODEL).toList().last()

        assertEquals(MakeEvent.Failed(MakeFailure.BadReply(ReplyProblem.WHOLE_PAGE)), last)
        assertEquals(APP, store.apps.getValue(APP.info.id))
    }

    @Test
    fun change_ofAnAppThatCannotBeRead_saysSo_andCallsNoModel() = runTest {
        val last = generator.change(APP.info.id, "Add a pause.", MODEL).toList().last()

        assertEquals(MakeEvent.Failed(MakeFailure.NotRead), last)
        assertEquals(0, llm.requests.size)
    }

    private suspend fun reply(text: String, inputTokens: Int? = 10, outputTokens: Int? = 20) {
        llm.replies.send(LlmEvent.Text(text))
        llm.replies.send(LlmEvent.Done(StopReason.END, inputTokens, outputTokens))
    }

    private fun App.withTokens(tokens: TokenCounts) = copy(info = info.copy(tokens = tokens))

    private companion object {
        val MODEL = SavedModelId("m1")
        val NOW = Instant.parse("2026-12-05T10:00:00Z")
        const val REPLY = NEW_APP_REPLY

        val APP =
            testApp(
                name = "Pomodoro",
                description = "A focus timer.",
                sourceUrl = "https://github.com/o/r/tree/main/pomodoro",
                html = "<main><button>Start</button></main>",
                spec = "# Pomodoro",
            )

        /** Adds a Pause button to [APP]. */
        const val CHANGE =
            """<spec-md># Pomodoro

With a pause.</spec-md>
<edit><find></main></find><replace><button>Pause</button></main></replace></edit>"""

        const val CHANGE_HTML = "<main><button>Start</button><button>Pause</button></main>"

        /** Its find matches nothing in [APP]. */
        const val BAD_CHANGE =
            """<spec-md># Pomodoro</spec-md>
<edit><find></section></find><replace><button>Pause</button></section></replace></edit>"""
    }
}
