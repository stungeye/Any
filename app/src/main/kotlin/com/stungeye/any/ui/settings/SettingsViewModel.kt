package com.stungeye.any.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stungeye.llm.ApiKeys
import com.stungeye.llm.LlmSettings
import com.stungeye.llm.SettingsSnapshot
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class SettingsViewModel(settings: LlmSettings, keys: ApiKeys) : ViewModel() {

    val state: StateFlow<SettingsUiState> =
        settings.snapshots
            .map<SettingsSnapshot, SettingsUiState> { it.toContent(keys) }
            .catch { if (it is IOException) emit(SettingsUiState.LoadFailed) else throw it }
            .restartingOnEachVisit()

    /**
     * Stops as soon as the screen is hidden, and forgets what it showed. A key change does not
     * change the settings, so starting over on the next visit is what checks the keys again.
     */
    private fun Flow<SettingsUiState>.restartingOnEachVisit() =
        stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(stopTimeoutMillis = 0, replayExpirationMillis = 0),
            SettingsUiState.Loading,
        )
}

private suspend fun SettingsSnapshot.toContent(keys: ApiKeys) =
    SettingsUiState.Content(
        providers = providers.map { ProviderItem(it.id, it.name, keys.has(it.id)) },
        startedOver = startedOver,
    )
