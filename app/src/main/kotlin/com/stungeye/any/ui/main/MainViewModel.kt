package com.stungeye.any.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stungeye.any.apps.AppId
import com.stungeye.any.apps.AppStore
import com.stungeye.any.apps.ImportResult
import com.stungeye.any.apps.SyncResult
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch

/**
 * [copySamples] runs before the first list, so the samples show on first launch. [wipeAppData]
 * deletes what an app saved in its WebView storage.
 */
class MainViewModel(
    private val apps: AppStore,
    copySamples: suspend () -> Unit,
    private val wipeAppData: suspend (AppId) -> Unit,
    private val importApp: suspend (String) -> ImportResult,
    private val syncApps: suspend () -> SyncResult,
) : ViewModel() {

    private val mutableState = MutableStateFlow<MainUiState>(MainUiState.Loading)
    val state: StateFlow<MainUiState> = mutableState.asStateFlow()

    /** True until the Sync dialog closes, and a cancelled sync has stopped saving. */
    val isSyncing: Boolean
        get() =
            (state.value as? MainUiState.Content)?.sync != null || syncJobs.any { !it.isCompleted }

    /** Apps being deleted stay off the list, so they cannot be opened or deleted again. */
    private val deleting = mutableSetOf<AppId>()

    /**
     * Deletes, imports, and syncs that have not ended. A sync or a delete first waits for the
     * earlier ones: a cancelled import or sync may still be saving an app, and the store still
     * lists an app that is being deleted.
     */
    private var changes = emptyList<Job>()

    private var importJob: Job? = null

    /** The last is the one the dialog shows. The others were cancelled, and may still be saving. */
    private var syncJobs = emptyList<Job>()

    private val firstList: Job = viewModelScope.launch {
        try {
            copySamples()
        } catch (_: IOException) {
            // The next launch tries again. The apps that are there still show.
        }
        showApps()
    }

    /**
     * Reads the list again, such as when the screen shows again: an app made on another screen is
     * saved while this ViewModel lives.
     */
    fun refresh() {
        viewModelScope.launch {
            firstList.join()
            showApps()
        }
    }

    fun askToDelete(id: AppId) {
        openDialog { content ->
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
        val earlier = changes
        launchChange {
            earlier.joinAll()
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

    fun openImport() {
        openDialog { it.copy(importForm = ImportForm()) }
    }

    fun import(url: String) {
        if (importJob?.isActive == true) return
        updateContent { it.copy(importForm = ImportForm(inProgress = true)) }
        importJob = launchChange {
            when (val result = importApp(url)) {
                is ImportResult.Imported -> {
                    updateContent {
                        it.copy(
                            importForm = null,
                            imported = ImportDone(result.info.name, result.isUpdate),
                        )
                    }
                    showApps()
                }
                is ImportResult.Failed ->
                    updateContent { it.copy(importForm = ImportForm(problem = result.problem)) }
            }
        }
    }

    fun cancelImport() {
        val job = importJob
        importJob = null
        job?.cancel()
        updateContent { it.copy(importForm = null) }
        if (job != null) {
            // The app may have been saved before the import stopped.
            viewModelScope.launch {
                job.join()
                showApps()
            }
        }
    }

    fun importedShown() {
        updateContent { it.copy(imported = null) }
    }

    fun sync() {
        val content = state.value as? MainUiState.Content ?: return
        if (content.hasDialogOpen) return
        updateContent { it.copy(sync = SyncState.Running) }
        val earlier = changes
        val job = launchChange {
            earlier.joinAll()
            val result = syncApps()
            // So a cancelled sync never opens the dialog again.
            currentCoroutineContext().ensureActive()
            showApps()
            updateContent { it.copy(sync = SyncState.Done(result)) }
        }
        syncJobs = syncJobs.filterNot { it.isCompleted } + job
    }

    /** Closes the dialog, and stops the sync if it is still running. */
    fun closeSync() {
        updateContent { it.copy(sync = null) }
        val job = syncJobs.lastOrNull()?.takeIf { it.isActive } ?: return
        job.cancel()
        // It may have saved some apps before it stopped.
        viewModelScope.launch {
            job.join()
            showApps()
        }
    }

    private fun launchChange(change: suspend () -> Unit): Job {
        val job = viewModelScope.launch { change() }
        changes = changes.filterNot { it.isCompleted } + job
        return job
    }

    private suspend fun showApps() {
        val items =
            apps
                .list()
                .filter { it.id !in deleting }
                .map { AppItem(it.id, it.name, it.description) }
        // Keeps the dialogs, which may be open for another app or an import.
        mutableState.update {
            (it as? MainUiState.Content)?.copy(apps = items) ?: MainUiState.Content(items)
        }
    }

    /** Does nothing if another is open. A fast second tap can come before the first one shows. */
    private fun openDialog(open: (MainUiState.Content) -> MainUiState.Content) {
        updateContent { if (it.hasDialogOpen) it else open(it) }
    }

    private fun updateContent(change: (MainUiState.Content) -> MainUiState.Content) {
        mutableState.update { if (it is MainUiState.Content) change(it) else it }
    }
}
