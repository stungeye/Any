package com.stungeye.any.ui.model

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stungeye.any.ui.model.ModelUiState.Form
import com.stungeye.llm.Effort
import com.stungeye.llm.LlmClient
import com.stungeye.llm.LlmEvent
import com.stungeye.llm.LlmMessage
import com.stungeye.llm.LlmRequest
import com.stungeye.llm.LlmRole
import com.stungeye.llm.LlmSettings
import com.stungeye.llm.ProviderId
import com.stungeye.llm.SavedModelId
import com.stungeye.llm.SavedModelProblem
import com.stungeye.llm.SettingsSnapshot
import java.io.IOException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * [isNew] is true for a model the user is adding. It may be stored already, if Android killed the
 * app just after a save. Then the form opens it as saved, so its provider stays fixed. Nothing
 * typed is kept outside this ViewModel.
 */
class ModelViewModel(
    private val id: SavedModelId,
    private val isNew: Boolean,
    private val settings: LlmSettings,
    private val client: LlmClient,
) : ViewModel() {

    private val mutableState = MutableStateFlow<ModelUiState>(ModelUiState.Loading)

    val state: StateFlow<ModelUiState> = mutableState.asStateFlow()

    private var testCall: Job? = null

    init {
        viewModelScope.launch { mutableState.value = load() }
    }

    fun changeName(name: String) = edit { form ->
        form.copy(name = name, problems = form.problems - SavedModelProblem.NAME_EMPTY)
    }

    /** A saved model keeps its provider. An effort the new provider lacks goes back to default. */
    fun changeProvider(providerId: ProviderId) = edit { form ->
        val provider = form.providers.find { it.id == providerId }
        if (form.saved != null || provider == null) return@edit form
        val effort = form.effort.takeIf { it in provider.type.effortChoices }
        form.copy(provider = provider, effort = effort ?: Effort.MODEL_DEFAULT)
    }

    fun changeProviderModelId(providerModelId: String) = edit { form ->
        form.copy(
            providerModelId = providerModelId,
            problems = form.problems - SavedModelProblem.PROVIDER_MODEL_ID_EMPTY,
        )
    }

    fun changeEffort(effort: Effort) = edit { form ->
        if (effort in form.effortChoices) form.copy(effort = effort) else form
    }

    fun changeTokenLimit(tokenLimit: String) = edit { form ->
        form.copy(
            tokenLimit = tokenLimit,
            problems = form.problems - SavedModelProblem.TOKEN_LIMIT_NOT_POSITIVE,
        )
    }

    fun askToDelete() = edit { form -> form.copy(askingToDelete = true) }

    fun answerNo() = edit { form -> form.copy(askingToDelete = false) }

    fun answerYes() {
        if (idleForm()?.askingToDelete != true) return
        change(ModelFailure.NOT_DELETED) { settings.deleteModel(id) }
    }

    fun save() {
        val form = idleForm() ?: return
        val model = form.toModel(id)
        val problems = model.problems()
        if (problems.isNotEmpty()) {
            mutableState.value = form.copy(problems = problems, failure = null)
            return
        }
        change(ModelFailure.NOT_SAVED) { settings.saveModel(model) }
    }

    /** Streams the saved model's reply to [TEST_PROMPT]. It stops if the user leaves. */
    fun test() {
        val form = mutableState.value as? Form ?: return
        if (!form.canTest || form.saved == null) return
        val request =
            LlmRequest(form.saved.id, system = "", listOf(LlmMessage(LlmRole.USER, TEST_PROMPT)))
        mutableState.value = form.copy(test = TestRun())
        testCall = viewModelScope.launch {
            client.stream(request).collect { event -> changeTest { it.after(event) } }
        }
    }

    fun stopTest() {
        testCall?.cancel()
        changeTest { if (it.isRunning) it.copy(end = TestEnd.Stopped) else it }
    }

    private fun changeTest(change: (TestRun) -> TestRun) {
        val form = mutableState.value as? Form ?: return
        val test = form.test ?: return
        mutableState.value = form.copy(test = change(test))
    }

    private fun TestRun.after(event: LlmEvent): TestRun =
        when (event) {
            is LlmEvent.Text -> copy(reply = reply + event.text)
            is LlmEvent.Done ->
                copy(
                    end = TestEnd.Finished(event.stopReason, event.inputTokens, event.outputTokens)
                )
            is LlmEvent.Failed -> copy(end = TestEnd.Failed(event.error, event.providerMessage))
        }

    private suspend fun load(): ModelUiState =
        try {
            settings.snapshots.first().toForm() ?: ModelUiState.Done
        } catch (_: IOException) {
            ModelUiState.LoadFailed
        }

    /** Null if there is nothing to edit: no provider for a new model, or no saved model. */
    private fun SettingsSnapshot.toForm(): Form? {
        val model = models.find { it.id == id }
        if (model == null) {
            val first = providers.firstOrNull()
            return if (isNew && first != null) Form(providers = providers, provider = first)
            else null
        }
        val provider = providers.find { it.id == model.providerId } ?: return null
        // A hand-edited file can hold an effort the type lacks. Save would refuse it.
        val effort = model.effort.takeIf { it in provider.type.effortChoices }
        return Form(
            providers = listOf(provider),
            provider = provider,
            saved = model,
            name = model.name,
            providerModelId = model.providerModelId,
            effort = effort ?: Effort.MODEL_DEFAULT,
            tokenLimit = model.tokenLimit.toString(),
        )
    }

    /** Null unless the form is showing and nothing is being saved or deleted. */
    private fun idleForm(): Form? = (mutableState.value as? Form)?.takeIf { !it.isBusy }

    private fun edit(change: (Form) -> Form) {
        mutableState.value = change(idleForm() ?: return)
    }

    /** [failure] is what to report if [action] cannot be stored. Done if it can. */
    private fun change(failure: ModelFailure, action: suspend () -> Unit) {
        val form = idleForm() ?: return
        mutableState.value = form.copy(isBusy = true, askingToDelete = false, failure = null)
        // Finishes even if the user leaves, as the provider form does.
        viewModelScope.launch {
            mutableState.value =
                withContext(NonCancellable) {
                    try {
                        action()
                        ModelUiState.Done
                    } catch (_: IOException) {
                        // From the form as it is now, since a Test may have moved on meanwhile.
                        val now = mutableState.value as? Form ?: form
                        now.copy(isBusy = false, failure = failure)
                    }
                }
        }
    }

    companion object {
        /** Short, so a Test costs little. */
        const val TEST_PROMPT = "Say hello in one short sentence."
    }
}
