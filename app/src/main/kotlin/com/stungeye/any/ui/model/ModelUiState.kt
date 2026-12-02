package com.stungeye.any.ui.model

import com.stungeye.llm.Effort
import com.stungeye.llm.Provider
import com.stungeye.llm.SavedModel
import com.stungeye.llm.SavedModelId
import com.stungeye.llm.SavedModelProblem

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
    ) : ModelUiState {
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

enum class ModelFailure {
    NOT_SAVED,
    NOT_DELETED,
}
