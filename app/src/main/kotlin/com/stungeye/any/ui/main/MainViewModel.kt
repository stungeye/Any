package com.stungeye.any.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stungeye.any.apps.AppId
import com.stungeye.any.apps.AppStore
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * [copySamples] runs before the first list, so the samples show on first launch. [wipeAppData]
 * deletes what an app saved in its WebView storage.
 */
class MainViewModel(
    private val apps: AppStore,
    copySamples: suspend () -> Unit,
    private val wipeAppData: suspend (AppId) -> Unit,
) : ViewModel() {

    private val mutableState = MutableStateFlow<MainUiState>(MainUiState.Loading)
    val state: StateFlow<MainUiState> = mutableState.asStateFlow()

    /** Apps being deleted stay off the list, so they cannot be opened or deleted again. */
    private val deleting = mutableSetOf<AppId>()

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
        deleting += app.id
        updateContent { it.copy(apps = it.apps - app, askingToDelete = null) }
        viewModelScope.launch {
            // Data first: if Any stops halfway, the app is listed again, so it can be deleted
            // again.
            try {
                wipeAppData(app.id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: RuntimeException) {
                // Such as no WebView. The ID is never reused, so no app can reach what is left.
            }
            apps.delete(app.id)
            deleting -= app.id
            showApps()
        }
    }

    private suspend fun showApps() {
        val items =
            apps
                .list()
                .filter { it.id !in deleting }
                .map { AppItem(it.id, it.name, it.description) }
        mutableState.value = MainUiState.Content(items)
    }

    private fun updateContent(change: (MainUiState.Content) -> MainUiState.Content) {
        mutableState.update { if (it is MainUiState.Content) change(it) else it }
    }
}
