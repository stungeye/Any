package com.stungeye.llm

import java.util.UUID
import kotlinx.serialization.Serializable

@JvmInline
@Serializable
public value class SavedModelId(public val value: String) {
    public companion object {
        public fun random(): SavedModelId = SavedModelId(UUID.randomUUID().toString())
    }
}

/** MODEL_DEFAULT sends no effort setting. */
public enum class Effort {
    MODEL_DEFAULT,
    NONE,
    MINIMAL,
    LOW,
    MEDIUM,
    HIGH,
    XHIGH,
    MAX,
}

/** [providerModelId] is the provider's own ID for the model, typed by the user. */
@Serializable
public data class SavedModel(
    val id: SavedModelId,
    val providerId: ProviderId,
    val providerModelId: String,
    val name: String,
    val effort: Effort,
    val tokenLimit: Int,
) {
    /** Why this model may not be saved. Empty if it may. */
    public fun problems(): Set<SavedModelProblem> =
        setOfNotNull(
            SavedModelProblem.NAME_EMPTY.takeIf { name.isBlank() },
            SavedModelProblem.PROVIDER_MODEL_ID_EMPTY.takeIf { providerModelId.isBlank() },
            SavedModelProblem.TOKEN_LIMIT_NOT_POSITIVE.takeIf { tokenLimit <= 0 },
        )

    public companion object {
        public const val DEFAULT_TOKEN_LIMIT: Int = 16_000
    }
}

public enum class SavedModelProblem {
    NAME_EMPTY,
    PROVIDER_MODEL_ID_EMPTY,
    TOKEN_LIMIT_NOT_POSITIVE,
}
