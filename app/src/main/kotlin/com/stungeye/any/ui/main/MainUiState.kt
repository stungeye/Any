package com.stungeye.any.ui.main

import com.stungeye.any.apps.AppId

sealed interface MainUiState {
    data object Loading : MainUiState

    /** [askingToDelete] is the app the delete confirm is showing for, if any. */
    data class Content(val apps: List<AppItem>, val askingToDelete: AppItem? = null) : MainUiState
}

data class AppItem(val id: AppId, val name: String, val description: String)
