package com.stungeye.any.ui.model

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stungeye.any.ui.model.ModelUiState.Form
import com.stungeye.llm.Effort
import com.stungeye.llm.LlmSettings
import com.stungeye.llm.ProviderId
import com.stungeye.llm.SavedModel
import com.stungeye.llm.SavedModelId
import com.stungeye.llm.SavedModelProblem
import com.stungeye.llm.SettingsSnapshot
import java.io.IOException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * [isNew] is true for a model the user is adding. It may be stored already, if Android killed the
 * app just after a save. Nothing typed is kept outside this ViewModel.
 */
class ModelViewModel(
    private val id: SavedModelId,
    private val isNew: Boolean,
    private val settings: LlmSettings,
) : ViewModel() {

    private val mutableState = MutableStateFlow<ModelUiState>(ModelUiState.Loading)

    val state: StateFlow<ModelUiState> = mutableState.asStateFlow()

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
        val model =
            SavedModel(
                id = id,
                providerId = form.provider.id,
                providerModelId = form.providerModelId.trim(),
                name = form.name.trim(),
                effort = form.effort,
                // 0 is never a valid limit, so problems() reports anything that is not a number.
                tokenLimit = form.tokenLimit.trim().toIntOrNull() ?: 0,
            )
        val problems = model.problems()
        if (problems.isNotEmpty()) {
            mutableState.value = form.copy(problems = problems, failure = null)
            return
        }
        change(ModelFailure.NOT_SAVED) { settings.saveModel(model) }
    }

    private suspend fun load(): ModelUiState =
        try {
            settings.snapshots.first().toForm() ?: ModelUiState.Done
        } catch (_: IOException) {
            ModelUiState.LoadFailed
        }

    /** Null if there is nothing to edit: no provider for a new model, or no saved model. */
    private fun SettingsSnapshot.toForm(): Form? {
        if (isNew) {
            val first = providers.firstOrNull() ?: return null
            return Form(providers = providers, provider = first)
        }
        val model = models.find { it.id == id } ?: return null
        val provider = providers.find { it.id == model.providerId } ?: return null
        return Form(
            providers = listOf(provider),
            provider = provider,
            saved = model,
            name = model.name,
            providerModelId = model.providerModelId,
            effort = model.effort,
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
        val busy = form.copy(isBusy = true, askingToDelete = false, failure = null)
        mutableState.value = busy
        // Finishes even if the user leaves, as the provider form does.
        viewModelScope.launch {
            mutableState.value =
                withContext(NonCancellable) {
                    try {
                        action()
                        ModelUiState.Done
                    } catch (_: IOException) {
                        busy.copy(isBusy = false, failure = failure)
                    }
                }
        }
    }
}
