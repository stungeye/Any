package com.stungeye.any.runtime

import com.stungeye.any.apps.AppGrantsStore
import com.stungeye.any.apps.AppId
import com.stungeye.any.apps.HostGrant
import com.stungeye.llm.LlmClient
import com.stungeye.llm.LlmError
import com.stungeye.llm.LlmEvent
import com.stungeye.llm.LlmRequest
import com.stungeye.llm.LlmSettings
import com.stungeye.llm.SavedModel
import com.stungeye.llm.SavedModelId
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus

/** Asks the user what a call needs. Each waits until the user answers. */
interface BridgeQuestions {
    /** Which of [models] the app should use, with [picked] chosen at first. Null for Cancel. */
    suspend fun askForModel(models: List<SavedModel>, picked: SavedModelId?): SavedModelId?

    /** Tells the user the app needs a model, and none are saved. Returns once they have read it. */
    suspend fun tellNoModels()

    /** Whether the app may reach [host]. Null if the user dismissed the question. */
    suspend fun askForHost(host: String): HostChoice?
}

enum class HostChoice {
    ALLOW,
    DENY,
}

/**
 * Runs the calls one open app makes through `any`, in [scope]. Any makes each call itself, so the
 * app never sees a key. Use it from one thread, such as the main thread.
 */
class BridgeCalls(
    private val app: AppId,
    private val llm: LlmClient,
    private val settings: LlmSettings,
    private val http: FetchClient,
    private val grants: AppGrantsStore,
    private val questions: BridgeQuestions,
    scope: CoroutineScope,
) {
    private val calls = SupervisorJob(scope.coroutineContext.job)
    /** A call that fails even to answer, such as to a page that is gone, just ends. */
    private val callScope = scope + calls + CoroutineExceptionHandler { _, _ -> }

    /** The model lookup under way, which every call that needs the model waits on. */
    private var modelLookup: Deferred<SavedModelId?>? = null

    /** Each host lookup under way, which every call to that host waits on. */
    private val hostLookups = mutableMapOf<String, Deferred<Boolean>>()

    /** Runs the call in [json], sending each answer to [reply] as JSON. */
    fun call(json: String, reply: (String) -> Unit) {
        val answer = { it: BridgeAnswer -> reply(it.toJson()) }
        when (val call = readBridgeCall(json)) {
            is BridgeCall.Bad ->
                answer(BridgeAnswer.Failed(call.id, BridgeError.BAD_REQUEST, call.message))
            is BridgeCall.Fetch -> launch(call.id, answer) { runFetch(call, answer) }
            is BridgeCall.Llm -> launch(call.id, answer) { runLlm(call, answer) }
        }
    }

    /** Cancels every call and open question, for when the page closes. Later calls still run. */
    fun cancelAll() {
        calls.cancelChildren()
    }

    private fun launch(id: Int, answer: (BridgeAnswer) -> Unit, run: suspend () -> Unit) {
        callScope.launch {
            try {
                run()
            } catch (_: IOException) {
                answer(BridgeAnswer.Failed(id, BridgeError.FAILED, SETTINGS_FAILED))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Nothing an app sends may take Any down.
                answer(BridgeAnswer.Failed(id, BridgeError.FAILED, CALL_FAILED))
            }
        }
    }

    /** A call that is wrong in itself fails before the user is asked about its host. */
    private suspend fun runFetch(call: BridgeCall.Fetch, answer: (BridgeAnswer) -> Unit) {
        val host =
            when (val checked = checkFetch(call.request)) {
                is CheckedFetch.Bad ->
                    return answer(
                        BridgeAnswer.Failed(call.id, checked.failure.error, checked.failure.message)
                    )
                // OkHttp keeps a trailing dot, but it names the same host.
                is CheckedFetch.Good -> checked.request.url.host.removeSuffix(".")
            }
        if (!allowed(host)) {
            return answer(
                BridgeAnswer.Failed(
                    call.id,
                    BridgeError.DENIED,
                    "The user did not let the app reach $host.",
                )
            )
        }
        val result =
            when (val result = http.fetch(call.request)) {
                is FetchResult.Done ->
                    BridgeAnswer.FetchDone(call.id, result.status, result.headers, result.text)
                is FetchResult.Failed -> BridgeAnswer.Failed(call.id, result.error, result.message)
            }
        answer(result)
    }

    /**
     * Whether the app may reach [host]. Calls to the same host while it is asked share the answer.
     */
    private suspend fun allowed(host: String): Boolean {
        val lookup =
            hostLookups[host]
                ?: callScope
                    .async { lookUpOrAskForHost(host) }
                    .also { started ->
                        hostLookups[host] = started
                        started.invokeOnCompletion {
                            if (hostLookups[host] === started) hostLookups.remove(host)
                        }
                    }
        return lookup.await()
    }

    /** A dismissed question saves nothing, so the next call asks again. */
    private suspend fun lookUpOrAskForHost(host: String): Boolean {
        grants.readGrants(app).hosts[host]?.let {
            return it.allowed
        }
        val allowed =
            when (questions.askForHost(host)) {
                HostChoice.ALLOW -> true
                HostChoice.DENY -> false
                null -> return false
            }
        grants.updateGrants(app) { it.copy(hosts = it.hosts + (host to HostGrant(allowed))) }
        return allowed
    }

    private suspend fun runLlm(call: BridgeCall.Llm, answer: (BridgeAnswer) -> Unit) {
        val model =
            model() ?: return answer(BridgeAnswer.Failed(call.id, BridgeError.NO_MODEL, NO_MODEL))
        val text = StringBuilder()
        llm.stream(LlmRequest(model, call.system, call.messages)).collect { event ->
            when (event) {
                is LlmEvent.Text -> {
                    text.append(event.text)
                    answer(BridgeAnswer.Text(call.id, event.text))
                }
                is LlmEvent.Done -> answer(BridgeAnswer.LlmDone(call.id, text.toString()))
                is LlmEvent.Failed -> answer(failure(call.id, event))
            }
        }
    }

    /** The app's model. Calls that come while it is looked up, or asked for, share the answer. */
    private suspend fun model(): SavedModelId? {
        val lookup =
            modelLookup
                ?: callScope
                    .async { lookUpOrAskForModel() }
                    .also { started ->
                        modelLookup = started
                        started.invokeOnCompletion {
                            if (modelLookup === started) modelLookup = null
                        }
                    }
        return lookup.await()
    }

    /** A model that was deleted counts as none. */
    private suspend fun lookUpOrAskForModel(): SavedModelId? {
        val saved = settings.snapshots.first()
        val assigned = grants.readGrants(app).model
        if (saved.models.any { it.id == assigned }) return assigned
        if (saved.models.isEmpty()) {
            questions.tellNoModels()
            return null
        }
        val picked = questions.askForModel(saved.models, saved.defaultModelId) ?: return null
        grants.updateGrants(app) { it.copy(model = picked) }
        return picked
    }
}

/** The provider's own words go to the app, except with a bad key, where they might hold it. */
private fun failure(id: Int, failed: LlmEvent.Failed): BridgeAnswer.Failed {
    val (error, words) =
        when (failed.error) {
            LlmError.NO_KEY -> BridgeError.FAILED to "The model's provider has no key."
            LlmError.BAD_KEY ->
                return BridgeAnswer.Failed(
                    id,
                    BridgeError.FAILED,
                    "The provider did not accept the key.",
                )
            LlmError.RATE_LIMIT -> BridgeError.RATE_LIMIT to "The provider says to slow down."
            LlmError.OFFLINE -> BridgeError.OFFLINE to "The provider could not be reached."
            LlmError.TIMEOUT -> BridgeError.TIMEOUT to "The provider took too long to answer."
            LlmError.REJECTED -> BridgeError.FAILED to "The provider rejected the call."
            LlmError.OUT_OF_TOKENS ->
                BridgeError.FAILED to "The reply reached the model's token limit."
            LlmError.OTHER -> BridgeError.FAILED to "The call failed."
        }
    val message = failed.providerMessage?.let { "$words It said: $it" } ?: words
    return BridgeAnswer.Failed(id, error, message)
}

private const val NO_MODEL = "The app has no model."

private const val SETTINGS_FAILED = "Any could not read or save its settings."

private const val CALL_FAILED = "Any could not make the call."
