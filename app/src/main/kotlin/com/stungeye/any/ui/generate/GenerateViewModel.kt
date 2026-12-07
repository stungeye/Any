package com.stungeye.any.ui.generate

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stungeye.any.apps.AppId
import com.stungeye.any.generator.Generator
import com.stungeye.any.generator.MakeEvent
import com.stungeye.any.runtime.PageError
import com.stungeye.any.ui.generate.GenerateUiState.Form
import com.stungeye.llm.LlmSettings
import com.stungeye.llm.SavedModelId
import java.io.IOException
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The New app screen, or, given the app it is [changing], the change screen, which fixes the page
 * [errors] if there are any. Making runs in [viewModelScope], so it goes on in the background and
 * through rotation, and stops when the screen's nav entry is cleared. [timeSource] times it.
 */
class GenerateViewModel(
    private val settings: LlmSettings,
    private val generator: Generator,
    private val changing: AppId? = null,
    private val errors: List<PageError> = emptyList(),
    private val timeSource: TimeSource = TimeSource.Monotonic,
) : ViewModel() {
    private val mutableState = MutableStateFlow<GenerateUiState>(GenerateUiState.Loading)
    val state: StateFlow<GenerateUiState> = mutableState.asStateFlow()

    private var making: Job? = null

    init {
        viewModelScope.launch { mutableState.value = load() }
    }

    fun changeDescription(description: String) = editForm { form ->
        if (form.isMaking) form else form.copy(description = description)
    }

    fun pickModel(id: SavedModelId) = editForm { form ->
        if (form.isMaking || form.models.none { it.id == id }) form else form.copy(picked = id)
    }

    fun make() {
        val form = mutableState.value as? Form ?: return
        val model = form.picked
        if (!form.canMake || model == null) return
        mutableState.value = form.copy(progress = MakeProgress(), ended = null)
        making = viewModelScope.launch {
            val started = timeSource.markNow()
            val clock = launch {
                while (true) {
                    delay(1.seconds)
                    changeProgress { it.copy(seconds = started.elapsedNow().inWholeSeconds) }
                }
            }
            val words = form.description.trim()
            val events =
                if (changing == null) generator.make(words, model)
                else generator.change(changing, words, model, errors)
            events.collect { event ->
                when (event) {
                    is MakeEvent.Progress ->
                        changeProgress { it.copy(tokens = event.characters / CHARACTERS_PER_TOKEN) }
                    is MakeEvent.Made -> mutableState.value = GenerateUiState.Made(event.info.id)
                    is MakeEvent.Failed -> end(MakeEnd.Failed(event.failure))
                }
            }
            clock.cancel()
        }
    }

    fun stop() {
        making?.cancel()
        end(MakeEnd.Stopped)
    }

    /** While making, asks first. */
    fun back() {
        val form = mutableState.value as? Form
        if (form?.isMaking == true) {
            mutableState.value = form.copy(askingToStop = true)
        } else {
            mutableState.value = GenerateUiState.Closed
        }
    }

    fun keepMaking() = editForm { it.copy(askingToStop = false) }

    fun stopAndLeave() {
        making?.cancel()
        mutableState.value = GenerateUiState.Closed
    }

    private suspend fun load(): GenerateUiState =
        try {
            val snapshot = settings.snapshots.first()
            val models = snapshot.models
            val default = models.find { it.id == snapshot.defaultModelId } ?: models.firstOrNull()
            Form(models, default?.id, changing = changing != null, errorsToFix = errors.size)
        } catch (_: IOException) {
            GenerateUiState.LoadFailed
        }

    private fun end(how: MakeEnd) = editForm { form ->
        if (form.isMaking) form.copy(progress = null, ended = how, askingToStop = false) else form
    }

    private fun changeProgress(change: (MakeProgress) -> MakeProgress) = editForm { form ->
        form.copy(progress = form.progress?.let(change))
    }

    private fun editForm(change: (Form) -> Form) {
        val form = mutableState.value as? Form ?: return
        mutableState.value = change(form)
    }

    private companion object {
        /** About how many characters make a token, in English and in code. */
        const val CHARACTERS_PER_TOKEN = 4
    }
}
