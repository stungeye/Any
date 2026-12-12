package com.stungeye.any.ui.sharedrepo

import com.stungeye.any.apps.SavedRepo
import com.stungeye.any.ui.common.TypedKey

sealed interface SharedRepoUiState {
    /** True while something is being saved or deleted. */
    val isBusy: Boolean
        get() = false

    data object Loading : SharedRepoUiState

    /** Saved or removed: the screen should close. */
    data object Done : SharedRepoUiState

    /** [saved] is the shared repo as stored. */
    data class Form(
        val saved: SavedRepo = SavedRepo(),
        val url: String = "",
        val token: TypedKey = TypedKey(""),
        val urlIsNotAFolder: Boolean = false,
        val tokenIsBlank: Boolean = false,
        val tokenHasSpace: Boolean = false,
        val failure: SharedRepoFailure? = null,
        val asking: SharedRepoQuestion? = null,
        override val isBusy: Boolean = false,
    ) : SharedRepoUiState
}

enum class SharedRepoFailure {
    REPO_NOT_SAVED,

    /** The folder is saved. */
    TOKEN_NOT_SAVED,
    REPO_NOT_REMOVED,
    TOKEN_NOT_DELETED,
}

/** What the user must confirm. */
enum class SharedRepoQuestion {
    REMOVE_REPO,
    DELETE_TOKEN,
}
