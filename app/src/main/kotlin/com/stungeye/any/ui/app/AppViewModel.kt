package com.stungeye.any.ui.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stungeye.any.apps.AppGrants
import com.stungeye.any.apps.AppGrantsStore
import com.stungeye.any.apps.AppId
import com.stungeye.any.apps.AppStore
import com.stungeye.any.apps.HostGrant
import com.stungeye.any.runtime.BridgeCalls
import com.stungeye.any.runtime.BridgeQuestions
import com.stungeye.any.runtime.FetchClient
import com.stungeye.any.runtime.NetworkLock
import com.stungeye.any.runtime.PageDialog
import com.stungeye.any.runtime.PageError
import com.stungeye.any.runtime.PageListener
import com.stungeye.llm.LlmClient
import com.stungeye.llm.LlmSettings
import com.stungeye.llm.SavedModel
import com.stungeye.llm.SavedModelId
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Runs one app: the page's listener, and what its calls through the bridge ask the user. Calls run
 * in [viewModelScope], so they carry on while Any is in the background, and stop when the app is
 * left.
 */
class AppViewModel(
    private val id: AppId,
    private val apps: AppStore,
    private val grants: AppGrantsStore,
    llm: LlmClient,
    private val llmSettings: LlmSettings,
    http: FetchClient,
    networkLock: NetworkLock,
) : ViewModel(), PageListener, BridgeQuestions {

    private val mutableState = MutableStateFlow<AppUiState>(AppUiState.Loading)
    val state: StateFlow<AppUiState> = mutableState.asStateFlow()

    /** The app's grants. Once a call saves an answer, App settings show what was saved. */
    private val callGrants =
        object : AppGrantsStore by grants {
            override suspend fun updateGrants(id: AppId, change: (AppGrants) -> AppGrants) {
                grants.updateGrants(id, change)
                showSavedGrants()
            }
        }

    private val bridge = BridgeCalls(id, llm, llmSettings, http, callGrants, this, viewModelScope)

    init {
        viewModelScope.launch {
            val locked =
                try {
                    networkLock.lock()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: RuntimeException) {
                    // WebView throws while it is disabled or mid-update. The lock tries again
                    // next time.
                    mutableState.value = AppUiState.WebViewUnavailable
                    return@launch
                }
            mutableState.value =
                if (!locked) {
                    AppUiState.CannotKeepOffline
                } else {
                    apps.read(id)?.let { AppUiState.Running(it, canUndo = apps.hasPrevious(id)) }
                        ?: AppUiState.CouldNotOpen
                }
        }
    }

    /** Answers the open dialog. Called once at most, and only from the main thread. */
    private var answerOpenDialog: ((String?) -> Unit)? = null

    /** Questions from the bridge, in the order asked. The first is shown. Main thread only. */
    private val questions = ArrayDeque<OpenQuestion>()

    override fun onDialog(dialog: PageDialog, answer: (String?) -> Unit) {
        answerOpenDialog?.invoke(null)
        answerOpenDialog = answer
        updateRunning { it.copy(dialog = dialog) }
    }

    override fun onError(error: PageError) {
        updateRunning {
            val errors = it.errors
            it.copy(errors = errors?.copy(count = errors.count + 1) ?: PageErrors(error, count = 1))
        }
    }

    override fun onBridgeCall(call: String, reply: (String) -> Unit) {
        bridge.call(call, reply)
    }

    override fun onCrash() {
        answerOpenDialog = null
        bridge.cancelAll()
        mutableState.value = AppUiState.Stopped
    }

    /** The page's WebView could not be built, such as while WebView updates. */
    fun onWebViewUnavailable() {
        answerOpenDialog = null
        bridge.cancelAll()
        mutableState.value = AppUiState.WebViewUnavailable
    }

    fun answerDialog(text: String?) {
        val answer = answerOpenDialog ?: return
        answerOpenDialog = null
        answer(text)
        updateRunning { it.copy(dialog = null) }
    }

    fun dismissErrors() {
        updateRunning { it.copy(errors = null) }
    }

    override suspend fun askForModel(models: List<SavedModel>, picked: SavedModelId?) =
        (ask(BridgeQuestion.Model(models, picked)) as? QuestionAnswer.UseModel)?.model

    override suspend fun tellNoModels() {
        ask(BridgeQuestion.NoModels)
    }

    override suspend fun askForHost(host: String) =
        when (val answer = ask(BridgeQuestion.Host(host))) {
            is QuestionAnswer.AllowHost -> HostGrant(allowed = true, answer.homeNetwork)
            QuestionAnswer.DenyHost -> HostGrant(allowed = false)
            else -> null
        }

    /**
     * Answers [question], if it is still the one shown. A tap meant for one that was just answered
     * must not answer the next. Equal, not the same: the screen may hold an earlier copy.
     */
    fun answerQuestion(question: BridgeQuestion, answer: QuestionAnswer) {
        val open = questions.firstOrNull()?.takeIf { it.question == question } ?: return
        questions.removeFirst()
        showFirstQuestion()
        open.answer.complete(answer)
    }

    fun openAppSettings() {
        viewModelScope.launch {
            val settings =
                try {
                    val saved = grants.readGrants(id)
                    AppSettings(llmSettings.snapshots.first().models, saved.model)
                        .withHosts(saved.hosts)
                } catch (_: IOException) {
                    return@launch
                }
            updateRunning { it.copy(settings = settings) }
        }
    }

    /** Saves [model] as the app's. If it cannot be saved, the sheet shows the one kept. */
    fun chooseModel(model: SavedModelId) {
        viewModelScope.launch {
            try {
                grants.updateGrants(id) { it.copy(model = model) }
            } catch (_: IOException) {
                return@launch
            }
            showSavedGrants()
        }
    }

    /** Forgets the app's answer for [host], so its next call there asks again. */
    fun removeHost(host: String) {
        viewModelScope.launch {
            try {
                grants.updateGrants(id) { it.copy(hosts = it.hosts - host) }
            } catch (_: IOException) {
                return@launch
            }
            showSavedGrants()
        }
    }

    /** Marks [host] as on the home network, or not, if the app is still allowed to reach it. */
    fun setHomeNetwork(host: String, on: Boolean) {
        viewModelScope.launch {
            try {
                grants.updateGrants(id) { saved ->
                    val grant =
                        saved.hosts[host]?.takeIf { it.allowed } ?: return@updateGrants saved
                    saved.copy(hosts = saved.hosts + (host to grant.copy(homeNetwork = on)))
                }
            } catch (_: IOException) {
                return@launch
            }
            showSavedGrants()
        }
    }

    fun askToUndo() {
        updateRunning { it.copy(askingToUndo = it.canUndo) }
    }

    fun cancelUndo() {
        updateRunning { it.copy(askingToUndo = false) }
    }

    /**
     * Puts back the app's previous version and runs it from the start. A new [AppUiState.Running]
     * makes the screen build a new page, and closing the old one ends its dialogs and calls. If the
     * undo fails, the app runs on as it was.
     */
    fun confirmUndo() {
        updateRunning { it.copy(askingToUndo = false) }
        viewModelScope.launch {
            try {
                apps.undo(id)
            } catch (_: IOException) {
                return@launch
            }
            mutableState.value =
                apps.read(id)?.let { AppUiState.Running(it, canUndo = apps.hasPrevious(id)) }
                    ?: AppUiState.CouldNotOpen
        }
    }

    fun closeAppSettings() {
        updateRunning { it.copy(settings = null) }
    }

    override fun onClosed() {
        answerOpenDialog?.invoke(null)
        answerOpenDialog = null
        bridge.cancelAll()
        updateRunning { it.copy(dialog = null, errors = null) }
    }

    /**
     * Waits in turn, then until the user answers. A call that is cancelled takes its question away.
     */
    private suspend fun ask(question: BridgeQuestion): QuestionAnswer {
        val open = OpenQuestion(question)
        questions.addLast(open)
        showFirstQuestion()
        try {
            return open.answer.await()
        } finally {
            if (questions.remove(open)) showFirstQuestion()
        }
    }

    private fun showFirstQuestion() {
        updateRunning { it.copy(question = questions.firstOrNull()?.question) }
    }

    /** Shows the saved grants in App settings, if they are open. */
    private suspend fun showSavedGrants() {
        val saved = grants.readGrants(id)
        updateRunning {
            it.copy(settings = it.settings?.copy(model = saved.model)?.withHosts(saved.hosts))
        }
    }

    private fun AppSettings.withHosts(hosts: Map<String, HostGrant>) =
        copy(hosts = hosts.toSortedMap())

    private fun updateRunning(change: (AppUiState.Running) -> AppUiState.Running) {
        mutableState.update { if (it is AppUiState.Running) change(it) else it }
    }

    private class OpenQuestion(val question: BridgeQuestion) {
        val answer = CompletableDeferred<QuestionAnswer>()
    }
}
