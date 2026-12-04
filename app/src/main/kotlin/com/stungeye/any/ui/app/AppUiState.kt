package com.stungeye.any.ui.app

import com.stungeye.any.apps.App
import com.stungeye.any.runtime.PageDialog
import com.stungeye.any.runtime.PageError

sealed interface AppUiState {
    data object Loading : AppUiState

    /**
     * [dialog] is a JavaScript dialog the page waits on. [errors] are the page's, until dismissed.
     */
    data class Running(
        val app: App,
        val dialog: PageDialog? = null,
        val errors: PageErrors? = null,
    ) : AppUiState

    /** The app is gone, or its files cannot be read. */
    data object CouldNotOpen : AppUiState

    /** This phone's WebView cannot keep apps off the network, so none can open. */
    data object CannotKeepOffline : AppUiState

    /** The page's renderer crashed or was killed. */
    data object Stopped : AppUiState
}

/** The first error since the bar was last dismissed, and how many there have been. */
data class PageErrors(val first: PageError, val count: Int)
