package com.stungeye.any.ui.provider

import com.stungeye.llm.Provider
import com.stungeye.llm.ProviderProblem
import com.stungeye.llm.ProviderType

sealed interface ProviderUiState {
    /** True while something is being saved or deleted. */
    val isBusy: Boolean
        get() = false

    data object Loading : ProviderUiState

    data object LoadFailed : ProviderUiState

    /** Saved, deleted, or no longer there: the screen should close. */
    data object Done : ProviderUiState

    /** [saved] is the provider as stored, or null if it is new. A saved type cannot change. */
    data class Form(
        val saved: Provider? = null,
        val name: String = "",
        val type: ProviderType = ProviderType.OPENAI_COMPATIBLE,
        val baseUrl: String = "",
        val key: TypedKey = TypedKey(""),
        val hasKey: Boolean = false,
        val problems: Set<ProviderProblem> = emptySet(),
        val keyIsBlank: Boolean = false,
        /** The typed key has a space or line break inside it, which no provider's key has. */
        val keyHasSpace: Boolean = false,
        val failure: ProviderFailure? = null,
        val asking: ProviderQuestion? = null,
        override val isBusy: Boolean = false,
    ) : ProviderUiState
}

/** A key as typed so far. Its toString leaves the key out. */
@JvmInline
value class TypedKey(val value: String) {
    override fun toString(): String = "TypedKey(hidden)"
}

enum class ProviderFailure {
    PROVIDER_NOT_SAVED,

    /** The provider is saved. */
    KEY_NOT_SAVED,
    PROVIDER_NOT_DELETED,
    KEY_NOT_DELETED,
}

/** What the user must confirm. */
enum class ProviderQuestion {
    DELETE_PROVIDER,
    DELETE_KEY,
}
