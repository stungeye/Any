package com.stungeye.any.ui.app

import com.stungeye.any.apps.App

sealed interface AppUiState {
    data object Loading : AppUiState

    data class Running(val app: App) : AppUiState

    /** The app is gone, or its files cannot be read. */
    data object CouldNotOpen : AppUiState

    /** This phone's WebView cannot keep apps off the network, so none can open. */
    data object CannotKeepOffline : AppUiState
}
