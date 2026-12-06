package com.stungeye.any.generator

import com.stungeye.any.apps.App
import com.stungeye.any.apps.AppId
import com.stungeye.any.apps.AppInfo
import com.stungeye.any.apps.AppStore
import com.stungeye.any.apps.AssetReader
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
        val system = withContext(dispatcher) { assets.read(SYSTEM_PROMPT) }
        val request = LlmRequest(model, system, listOf(LlmMessage(LlmRole.USER, description)))
        val reply = streamReply(request) ?: return@flow
        emit(save(parseNewApp(reply)))
    }

    /**
     * Streams the reply to [request], telling of its progress. Gives the whole reply, or null once
     * it has told why there is none.
     */
    private suspend fun FlowCollector<MakeEvent>.streamReply(request: LlmRequest): String? {
        val reply = StringBuilder()
        var complete = false
        llm.stream(request).collect { event ->
            when (event) {
                is LlmEvent.Text -> {
                    reply.append(event.text)
                    emit(MakeEvent.Progress(reply.length))
                }
                is LlmEvent.Failed -> emit(MakeEvent.Failed(callFailure(event)))
                is LlmEvent.Done ->
                    if (event.stopReason == StopReason.CONTENT_FILTER) {
                        emit(MakeEvent.Failed(MakeFailure.Refused))
                    } else {
                        complete = true
                    }
            }
        }
        return reply.toString().takeIf { complete }
    }

    private fun callFailure(event: LlmEvent.Failed): MakeFailure =
        if (event.error == LlmError.OUT_OF_TOKENS) MakeFailure.CutOff
        else MakeFailure.CallFailed(event.error, event.providerMessage)

    private suspend fun save(reply: GeneratorReply): MakeEvent {
        val files =
            when (reply) {
                is GeneratorReply.Failed ->
                    return MakeEvent.Failed(MakeFailure.BadReply(reply.problem))
                is GeneratorReply.NewApp -> reply
            }
        val time = now()
        // A new ID gives the app its own origin. Its grants start empty: no model, no hosts.
        val info = files.manifest.toInfo(AppId.random(), created = time, updated = time)
        return try {
            store.save(App(info, files.html, files.spec))
            MakeEvent.Made(info)
        } catch (_: IOException) {
            MakeEvent.Failed(MakeFailure.NotSaved)
        }
    }

    private companion object {
        const val SYSTEM_PROMPT = "generator/system.md"
    }
}
