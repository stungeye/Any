package com.stungeye.any.ui.settings

import com.stungeye.any.apps.SavedRepo
import com.stungeye.llm.Effort
import com.stungeye.llm.ProviderId
import com.stungeye.llm.SavedModelId

sealed interface SettingsUiState {
    data object Loading : SettingsUiState

    data object LoadFailed : SettingsUiState

    /**
     * [startedOver] is true if the old settings could not be read. [defaultNotChosen] is true if
     * the last default the user picked could not be stored.
     */
    data class Content(
        val providers: List<ProviderItem>,
        val startedOver: Boolean,
        val models: List<ModelItem> = emptyList(),
        val defaultNotChosen: Boolean = false,
        val sharedRepo: SavedRepo = SavedRepo(),
    ) : SettingsUiState
}

data class ProviderItem(val id: ProviderId, val name: String, val hasKey: Boolean)

data class ModelItem(
    val id: SavedModelId,
    val name: String,
    val providerName: String,
    val effort: Effort,
    val isDefault: Boolean,
)
