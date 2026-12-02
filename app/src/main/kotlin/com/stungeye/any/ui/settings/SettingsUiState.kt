package com.stungeye.any.ui.settings

import com.stungeye.llm.ProviderId

sealed interface SettingsUiState {
    data object Loading : SettingsUiState

    data object LoadFailed : SettingsUiState

    /** [startedOver] is true if the old settings could not be read. */
    data class Content(val providers: List<ProviderItem>, val startedOver: Boolean) :
        SettingsUiState
}

data class ProviderItem(val id: ProviderId, val name: String, val hasKey: Boolean)
