package com.stungeye.any.ui.provider

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stungeye.any.ui.provider.ProviderUiState.Form
import com.stungeye.llm.ApiKeys
import com.stungeye.llm.LlmSettings
import com.stungeye.llm.Provider
import com.stungeye.llm.ProviderId
import com.stungeye.llm.ProviderProblem
import com.stungeye.llm.ProviderType
import java.io.IOException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * [isNew] is true for a provider the user is adding. It may be stored already, if its key failed
 * before Android killed the app. Then the form opens it as saved, so its type stays fixed. Nothing
 * typed is kept outside this ViewModel.
 */
class ProviderViewModel(
    private val id: ProviderId,
    private val isNew: Boolean,
    private val settings: LlmSettings,
    private val keys: ApiKeys,
) : ViewModel() {

    private var baseUrlIsTyped = !isNew
    private val mutableState = MutableStateFlow<ProviderUiState>(ProviderUiState.Loading)

    val state: StateFlow<ProviderUiState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch { mutableState.value = load() }
    }

    fun changeName(name: String) = edit { form ->
        form.copy(name = name, problems = form.problems - ProviderProblem.NAME_EMPTY)
    }

    fun changeType(type: ProviderType) = edit { form ->
        when {
            form.saved != null -> form
            baseUrlIsTyped -> form.copy(type = type)
            else -> form.copy(type = type).withBaseUrl(type.usualBaseUrl)
        }
    }

    /** The field also reports a URL the form filled in, which is not one the user typed. */
    fun changeBaseUrl(baseUrl: String) = edit { form ->
        if (baseUrl == form.baseUrl) return@edit form
        baseUrlIsTyped = baseUrl.isNotEmpty()
        form.withBaseUrl(baseUrl)
    }

    fun changeKey(key: TypedKey) = edit { form ->
        if (key == form.key) form else form.copy(key = key, keyIsBlank = false, keyHasSpace = false)
    }

    fun ask(question: ProviderQuestion) = edit { form -> form.copy(asking = question) }

    fun answerNo() = edit { form -> form.copy(asking = null) }

    fun answerYes() {
        when (idleForm()?.asking) {
            ProviderQuestion.DELETE_PROVIDER -> deleteProvider()
            ProviderQuestion.DELETE_KEY -> deleteKey()
            null -> {}
        }
    }

    fun save() {
        val form = idleForm() ?: return
        val provider = Provider(id, form.name.trim(), form.type, form.baseUrl.trim())
        val problems = provider.problems()
        val keyIsBlank = form.key.value.isNotEmpty() && form.key.value.isBlank()
        // The library refuses to send such a key, so saving it would only fail later.
        val keyHasSpace = form.key.value.trim().any { it.isWhitespace() }
        if (problems.isNotEmpty() || keyIsBlank || keyHasSpace) {
            mutableState.value =
                form.copy(
                    problems = problems,
                    keyIsBlank = keyIsBlank,
                    keyHasSpace = keyHasSpace,
                    failure = null,
                )
            return
        }
        change(ProviderFailure.PROVIDER_NOT_SAVED) { busy ->
            settings.saveProvider(provider)
            saveKey(busy.copy(saved = provider))
        }
    }

    /** Runs after the provider is saved, because a new host deletes the old key. */
    private suspend fun saveKey(form: Form): ProviderUiState {
        if (form.key.value.isEmpty()) return ProviderUiState.Done
        return try {
            keys.save(id, form.key.value.trim())
            ProviderUiState.Done
        } catch (_: IOException) {
            form.failedWith(ProviderFailure.KEY_NOT_SAVED)
        }
    }

    private fun deleteProvider() =
        change(ProviderFailure.PROVIDER_NOT_DELETED) {
            settings.deleteProvider(id)
            ProviderUiState.Done
        }

    private fun deleteKey() =
        change(ProviderFailure.KEY_NOT_DELETED) { busy ->
            keys.delete(id)
            busy.copy(hasKey = false, isBusy = false)
        }

    private suspend fun load(): ProviderUiState =
        try {
            val saved = settings.snapshots.first().providers.find { it.id == id }
            when {
                saved != null -> saved.toForm()
                isNew -> Form()
                else -> ProviderUiState.Done
            }
        } catch (_: IOException) {
            ProviderUiState.LoadFailed
        }

    private suspend fun Provider.toForm() =
        Form(saved = this, name = name, type = type, baseUrl = baseUrl, hasKey = keys.has(id))

    /** Null unless the form is showing and nothing is being saved or deleted. */
    private fun idleForm(): Form? = (mutableState.value as? Form)?.takeIf { !it.isBusy }

    private fun edit(change: (Form) -> Form) {
        mutableState.value = change(idleForm() ?: return)
    }

    /** [failure] is what to report if [action] cannot be stored. */
    private fun change(failure: ProviderFailure, action: suspend (Form) -> ProviderUiState) {
        val form = idleForm() ?: return
        val busy = form.copy(isBusy = true, asking = null, failure = null)
        mutableState.value = busy
        // Finishes even if the user leaves, so a provider is never saved without its typed key.
        viewModelScope.launch {
            mutableState.value =
                withContext(NonCancellable) {
                    try {
                        action(busy)
                    } catch (_: IOException) {
                        busy.failedWith(failure)
                    }
                }
        }
    }

    /** Checks the key again, because a failed change can lose it. */
    private suspend fun Form.failedWith(failure: ProviderFailure): Form {
        val hasKey =
            try {
                keys.has(id)
            } catch (_: IOException) {
                false
            }
        return copy(isBusy = false, failure = failure, hasKey = hasKey)
    }
}

private fun Form.withBaseUrl(baseUrl: String) =
    copy(
        baseUrl = baseUrl,
        problems = problems.intersect(setOf(ProviderProblem.NAME_EMPTY)),
    )

/** Empty if the type has no usual one. */
private val ProviderType.usualBaseUrl: String
    get() =
        when (this) {
            ProviderType.OPENAI_COMPATIBLE -> ""
            ProviderType.OPENROUTER -> "https://openrouter.ai/api/v1"
            ProviderType.CLAUDE -> "https://api.anthropic.com/v1"
            ProviderType.OPENAI -> "https://api.openai.com/v1"
            ProviderType.GEMINI -> "https://generativelanguage.googleapis.com/v1"
        }
