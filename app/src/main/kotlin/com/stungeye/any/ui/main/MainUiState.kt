package com.stungeye.any.ui.main

import com.stungeye.any.apps.AppId
import com.stungeye.any.apps.ImportProblem

sealed interface MainUiState {
    data object Loading : MainUiState

    /**
     * [askingToDelete] is the app the delete confirm is showing for, if any. [importForm] is the
     * import dialog, when it is open. [imported] says which app the last import added or updated,
     * until it has been shown.
     */
    data class Content(
        val apps: List<AppItem>,
        val askingToDelete: AppItem? = null,
        val importForm: ImportForm? = null,
        val imported: ImportDone? = null,
    ) : MainUiState
}

data class AppItem(val id: AppId, val name: String, val description: String)

/** [problem] is why the last try failed. */
data class ImportForm(val inProgress: Boolean = false, val problem: ImportProblem? = null)

data class ImportDone(val name: String, val isUpdate: Boolean)
