package com.stungeye.any.ui.model

import com.stungeye.llm.Effort
import com.stungeye.llm.LlmError
import com.stungeye.llm.Provider
import com.stungeye.llm.SavedModel
import com.stungeye.llm.SavedModelId
import com.stungeye.llm.SavedModelProblem
import com.stungeye.llm.StopReason

sealed interface ModelUiState {
    /** True while something is being saved or deleted. */
    val isBusy: Boolean
        get() = false

    data object Loading : ModelUiState

    data object LoadFailed : ModelUiState

    data class Form(
        /** The providers to pick from. A saved model's provider cannot change. */
        val providers: List<Provider>,
        val provider: Provider,
        /** The model as stored, or null if it is new. */
        val saved: SavedModel? = null,
        val name: String = "",
        val providerModelId: String = "",
        val effort: Effort = Effort.MODEL_DEFAULT,
        /** As typed, so it may not be a number. */
        val tokenLimit: String = SavedModel.DEFAULT_TOKEN_LIMIT.toString(),
        val problems: Set<SavedModelProblem> = emptySet(),
        val failure: ModelFailure? = null,
        val askingToDelete: Boolean = false,
        override val isBusy: Boolean = false,
        /** The last Test, or null if there has been none. */
        val test: TestRun? = null,
    ) : ModelUiState {
        /** True for a saved model whose form has been changed since. */
        val hasUnsavedChanges: Boolean
            get() = saved != null && toModel(saved.id) != saved

        /** Test calls the saved model, so it is off until the form matches it. */
        val canTest: Boolean
            get() = saved != null && !hasUnsavedChanges && !isBusy && test?.isRunning != true

        val effortChoices: List<Effort>
            get() = provider.type.effortChoices

        /** The model as Save would store it, under [id]. */
        fun toModel(id: SavedModelId): SavedModel =
            SavedModel(
                id = id,
                providerId = provider.id,
                providerModelId = providerModelId.trim(),
                name = name.trim(),
                effort = effort,
                // 0 is never a valid limit, so problems() reports anything that is not a number.
                tokenLimit = tokenLimit.trim().toIntOrNull() ?: 0,
            )
    }

    /** Saved, deleted, or no longer there: the screen should close. */
    data object Done : ModelUiState
}

/** A Test call: the reply so far, then how it ended. */
data class TestRun(val reply: String = "", val end: TestEnd? = null) {
    val isRunning: Boolean
        get() = end == null
}

sealed interface TestEnd {
    /** Token counts are null when the provider sent none. */
    data class Finished(val stopReason: StopReason, val inputTokens: Int?, val outputTokens: Int?) :
        TestEnd

    data class Failed(val error: LlmError, val providerMessage: String?) : TestEnd

    /** The user tapped Stop. */
    data object Stopped : TestEnd
}

enum class ModelFailure {
    NOT_SAVED,
    NOT_DELETED,
}
