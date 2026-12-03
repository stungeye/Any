package com.stungeye.any.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stungeye.any.apps.AppId
import com.stungeye.any.apps.AppStore
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** [copySamples] runs before the first list, so the samples show on first launch. */
class MainViewModel(private val apps: AppStore, copySamples: suspend () -> Unit) : ViewModel() {

    private val mutableState = MutableStateFlow<MainUiState>(MainUiState.Loading)
    val state: StateFlow<MainUiState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                copySamples()
            } catch (_: IOException) {
                // The next launch tries again. The apps that are there still show.
            }
            showApps()
        }
    }

    fun askToDelete(id: AppId) {
        updateContent { content ->
            content.copy(askingToDelete = content.apps.firstOrNull { it.id == id })
        }
    }

    fun cancelDelete() {
        updateContent { it.copy(askingToDelete = null) }
    }

    fun confirmDelete() {
        val app = (state.value as? MainUiState.Content)?.askingToDelete ?: return
        cancelDelete()
        viewModelScope.launch {
            apps.delete(app.id)
            showApps()
        }
    }

    private suspend fun showApps() {
        val items = apps.list().map { AppItem(it.id, it.name, it.description) }
        mutableState.value = MainUiState.Content(items)
    }

    private fun updateContent(change: (MainUiState.Content) -> MainUiState.Content) {
        mutableState.update { if (it is MainUiState.Content) change(it) else it }
    }
}
