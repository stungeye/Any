package com.stungeye.any.generator

import com.stungeye.any.apps.App
import com.stungeye.any.apps.AppId
import com.stungeye.any.apps.AppInfo
import com.stungeye.any.apps.AppManifest
import com.stungeye.any.apps.AppStore
import com.stungeye.any.apps.AssetReader
import com.stungeye.any.apps.TokenCounts
import com.stungeye.any.runtime.PageError
import com.stungeye.llm.LlmClient
import com.stungeye.llm.LlmError
import com.stungeye.llm.LlmEvent
import com.stungeye.llm.LlmMessage
import com.stungeye.llm.LlmRequest
import com.stungeye.llm.LlmRole
import com.stungeye.llm.SavedModelId
import com.stungeye.llm.StopReason
import java.io.IOException
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

sealed interface MakeEvent {
    /** [characters] of the reply have come so far. */
    data class Progress(val characters: Int) : MakeEvent

    data class Made(val info: AppInfo) : MakeEvent

    data class Failed(val failure: MakeFailure) : MakeEvent
}

sealed interface MakeFailure {
    data class CallFailed(val error: LlmError, val providerMessage: String?) : MakeFailure

    /** The reply reached the model's token limit. */
    data object CutOff : MakeFailure

    /** The provider ended the reply as filtered, such as when the model refused. */
    data object Refused : MakeFailure

    data class BadReply(val problem: ReplyProblem) : MakeFailure

    data object NotSaved : MakeFailure

    /** The app to change could not be read, or is gone. */
    data object NotRead : MakeFailure

    /** A change's edits did not apply, even after asking the LLM once more. */
    data object EditsFailed : MakeFailure
}

/**
 * Asks an LLM to write apps. The system prompt is the asset [SYSTEM_PROMPT], so its words can
 * change without code.
 */
class Generator(
    private val llm: LlmClient,
    private val store: AppStore,
    private val assets: AssetReader,
    private val now: () -> Instant = { Clock.System.now() },
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    /**
     * Asks [model] to write the app the user [description] describes, and saves it if the reply
     * passes every check. Tells of [MakeEvent.Progress] as the reply comes, then ends with
     * [MakeEvent.Made] or [MakeEvent.Failed]. Stopping the collection stops the call and saves
     * nothing.
     */
    fun make(description: String, model: SavedModelId): Flow<MakeEvent> = flow {
        val request =
            LlmRequest(model, systemPrompt(), listOf(LlmMessage(LlmRole.USER, description)))
        val reply = streamReply(request) ?: return@flow
        emit(save(parseNewApp(reply.text), reply.tokens))
    }

    /**
     * Asks [model] to change the app [id] as the user [request]s, and saves it, under the same ID,
     * if the reply passes every check. Given page [errors], it is a fix: they go with the request,
     * which may then be blank. Its saved data and grants stay as they are. If an edit does not
     * apply, asks once more, saying which failed. Tells of [MakeEvent.Progress] as the replies
     * come, then ends with [MakeEvent.Made] or [MakeEvent.Failed]. Stopping the collection stops
     * the call and changes nothing.
     */
    fun change(
        id: AppId,
        request: String,
        model: SavedModelId,
        errors: List<PageError> = emptyList(),
    ): Flow<MakeEvent> = flow {
        val saved = store.read(id) ?: return@flow emit(MakeEvent.Failed(MakeFailure.NotRead))
        // Models write plain line endings, so a `find` would miss a file saved with Windows ones.
        val app = saved.copy(html = saved.html.replace("\r\n", "\n"))
        val ask = LlmMessage(LlmRole.USER, changeRequest(app, request, errors))
        val first = LlmRequest(model, systemPrompt(), listOf(ask))
        val firstReply = streamReply(first) ?: return@flow
        var tokens = firstReply.tokens
        var outcome = changed(app, parseChange(firstReply.text))
        if (outcome is ChangeOutcome.EditsFailed) {
            val answer = LlmMessage(LlmRole.ASSISTANT, firstReply.text)
            val again = LlmMessage(LlmRole.USER, retryRequest(outcome.failures))
            val retry = first.copy(messages = listOf(ask, answer, again))
            val secondReply = streamReply(retry, before = firstReply.text.length) ?: return@flow
            tokens += secondReply.tokens
            outcome = changed(app, parseChange(secondReply.text))
        }
        emit(
            when (outcome) {
                is ChangeOutcome.Changed -> saved(outcome.app.withTokens(tokens))
                is ChangeOutcome.Failed -> MakeEvent.Failed(outcome.failure)
                is ChangeOutcome.EditsFailed -> MakeEvent.Failed(MakeFailure.EditsFailed)
            }
        )
    }

    private suspend fun systemPrompt(): String =
        withContext(dispatcher) { assets.read(SYSTEM_PROMPT) }

    /**
     * Streams the reply to [request], telling of its progress, counted on from [before] characters.
     * Gives the whole reply, or null once it has told why there is none.
     */
    private suspend fun FlowCollector<MakeEvent>.streamReply(
        request: LlmRequest,
        before: Int = 0,
    ): Reply? {
        val text = StringBuilder()
        var tokens: TokenCounts? = null
        llm.stream(request).collect { event ->
            when (event) {
                is LlmEvent.Text -> {
                    text.append(event.text)
                    emit(MakeEvent.Progress(before + text.length))
                }
                is LlmEvent.Failed -> emit(MakeEvent.Failed(callFailure(event)))
                is LlmEvent.Done ->
                    if (event.stopReason == StopReason.CONTENT_FILTER) {
                        emit(MakeEvent.Failed(MakeFailure.Refused))
                    } else {
                        tokens = TokenCounts(event.inputTokens, event.outputTokens)
                    }
            }
        }
        return tokens?.let { Reply(text.toString(), it) }
    }

    /** A whole reply, and the tokens its call used. */
    private class Reply(val text: String, val tokens: TokenCounts)

    private fun callFailure(event: LlmEvent.Failed): MakeFailure =
        if (event.error == LlmError.OUT_OF_TOKENS) MakeFailure.CutOff
        else MakeFailure.CallFailed(event.error, event.providerMessage)

    private suspend fun save(reply: NewAppReply, tokens: TokenCounts): MakeEvent {
        val files =
            when (reply) {
                is GeneratorReply.Failed ->
                    return MakeEvent.Failed(MakeFailure.BadReply(reply.problem))
                is GeneratorReply.NewApp -> reply
            }
        val time = now()
        // A new ID gives the app its own origin. Its grants start empty: no model, no hosts.
        val info = files.manifest.toInfo(AppId.random(), created = time, updated = time)
        return saved(App(info, files.html, files.spec).withTokens(tokens))
    }

    /** [app] with the [reply]'s change made, or why it cannot be. */
    private fun changed(app: App, reply: ChangeReply): ChangeOutcome {
        val change =
            when (reply) {
                is GeneratorReply.Failed ->
                    return ChangeOutcome.Failed(MakeFailure.BadReply(reply.problem))
                is GeneratorReply.Change -> reply
            }
        val html =
            when (val edited = applyEdits(app.html, change.edits)) {
                is EditsResult.Failed -> return ChangeOutcome.EditsFailed(edited.failures)
                is EditsResult.Applied -> edited.html
            }
        htmlProblem(html)?.let {
            return ChangeOutcome.Failed(MakeFailure.BadReply(it))
        }
        val manifest = change.manifest
        val renamed =
            if (manifest == null) app.info
            else
                app.info.copy(
                    formatVersion = manifest.formatVersion,
                    name = manifest.name,
                    description = manifest.description,
                )
        // The same ID keeps the app's origin, and so its saved data. Saving keeps its grants.
        val info = renamed.copy(updated = now(), changedOnPhone = true)
        return ChangeOutcome.Changed(App(info, html, change.spec))
    }

    private suspend fun saved(app: App): MakeEvent =
        try {
            store.save(app)
            MakeEvent.Made(app.info)
        } catch (_: IOException) {
            MakeEvent.Failed(MakeFailure.NotSaved)
        }

    private sealed interface ChangeOutcome {
        data class Changed(val app: App) : ChangeOutcome

        data class Failed(val failure: MakeFailure) : ChangeOutcome

        data class EditsFailed(val failures: List<FailedEdit>) : ChangeOutcome
    }

    private companion object {
        const val SYSTEM_PROMPT = "generator/system.md"
    }
}

/** This app with [tokens] in place of any earlier counts. With no count known, it has none. */
private fun App.withTokens(tokens: TokenCounts): App {
    val known = tokens.takeIf { it.input != null || it.output != null }
    return copy(info = info.copy(tokens = known))
}

/**
 * The user message for a change: the app's files as they are now, then the user's [words]. For a
 * fix, the page [errors] come before the words, which may be blank.
 */
private fun changeRequest(app: App, words: String, errors: List<PageError>): String = buildString {
    val manifest = AppManifest(app.info.formatVersion, app.info.name, app.info.description)
    appendLine("Change this app. Its files as they are now:")
    appendLine()
    appendLine("<app-json>${Json.encodeToString(manifest)}</app-json>")
    if (app.spec == null) {
        appendLine("It has no spec.md yet: write one.")
    } else {
        appendLine("<spec-md>\n${app.spec}\n</spec-md>")
    }
    appendLine("<app-html>\n${app.html}\n</app-html>")
    appendLine()
    if (errors.isEmpty()) {
        appendLine("The change the user asks for:")
        appendLine()
        append(words)
        return@buildString
    }
    appendLine("The app hit these errors while it ran. Fix their cause.")
    errors.forEachIndexed { index, error ->
        appendLine()
        appendLine("Error ${index + 1}: ${error.message}")
        val place =
            when {
                error.line != null && error.column != null ->
                    "app.html line ${error.line}, column ${error.column}"
                error.inShell -> "in Any's shell"
                error.fullStack != null -> "unknown, see the stack"
                else -> "unknown"
            }
        appendLine("Place: $place")
        error.fullStack?.let { appendLine("Stack:\n$it") }
    }
    if (words.isNotBlank()) {
        appendLine()
        appendLine("The user adds:")
        appendLine()
        append(words)
    }
}

/** The user message that asks again, naming each edit in [failures]. */
private fun retryRequest(failures: List<FailedEdit>): String = buildString {
    appendLine("These edits did not apply, so nothing was changed:")
    failures.forEach { failure ->
        val matched =
            if (failure.matches == 0) "matches nothing" else "matches ${failure.matches} places"
        appendLine("- Edit ${failure.number}: its find $matched in app.html.")
    }
    appendLine()
    append(
        "app.html is still as it was in my first message. Reply again in full: spec-md, every " +
            "edit, and app-json if the name or description changes. Copy each find exactly, " +
            "with enough lines round it to match one place."
    )
}
