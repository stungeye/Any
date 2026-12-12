package com.stungeye.any.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stungeye.any.apps.SharedRepo
import com.stungeye.llm.ApiKeys
import com.stungeye.llm.LlmSettings
import com.stungeye.llm.SavedModelId
import com.stungeye.llm.SettingsSnapshot
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val settings: LlmSettings,
    keys: ApiKeys,
    sharedRepo: SharedRepo,
) : ViewModel() {

    private val defaultNotChosen = MutableStateFlow(false)

    val state: StateFlow<SettingsUiState> =
        settings.snapshots
            .onStart { defaultNotChosen.value = false }
            .map { it.toContent(keys).copy(sharedRepo = sharedRepo.read()) }
            .combine(defaultNotChosen) { content, failed ->
                content.copy(defaultNotChosen = failed)
            }
            .catch<SettingsUiState> {
                if (it is IOException) emit(SettingsUiState.LoadFailed) else throw it
            }
            .restartingOnEachVisit()

    fun chooseDefault(id: SavedModelId) {
        defaultNotChosen.value = false
        viewModelScope.launch {
            try {
                settings.chooseDefaultModel(id)
            } catch (_: IOException) {
                defaultNotChosen.value = true
            }
        }
    }

    /**
     * Stops as soon as the screen is hidden, and forgets what it showed. A change to a key or the
     * shared repo does not change the settings, so starting over on the next visit is what reads
     * them again.
     */
    private fun Flow<SettingsUiState>.restartingOnEachVisit() =
        stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(stopTimeoutMillis = 0, replayExpirationMillis = 0),
            SettingsUiState.Loading,
        )
}

private suspend fun SettingsSnapshot.toContent(keys: ApiKeys): SettingsUiState.Content {
    val providerNames = providers.associate { it.id to it.name }
    return SettingsUiState.Content(
        providers = providers.map { ProviderItem(it.id, it.name, keys.has(it.id)) },
        startedOver = startedOver,
        models =
            models.map {
                ModelItem(
                    id = it.id,
                    name = it.name,
                    providerName = providerNames[it.providerId].orEmpty(),
                    effort = it.effort,
                    isDefault = it.id == defaultModelId,
                )
            },
    )
}
