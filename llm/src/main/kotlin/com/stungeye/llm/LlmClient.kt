package com.stungeye.llm

import kotlinx.coroutines.flow.Flow

/** Calls saved models, whatever their provider. */
public interface LlmClient {
    /**
     * Streams the reply: any number of [LlmEvent.Text], then one [LlmEvent.Done] or
     * [LlmEvent.Failed]. It never throws. Stopping the collection cancels the request.
     */
    public fun stream(request: LlmRequest): Flow<LlmEvent>
}

/** [system] is left out when empty. */
public data class LlmRequest(
    val modelId: SavedModelId,
    val system: String,
    val messages: List<LlmMessage>,
)

public data class LlmMessage(val role: LlmRole, val text: String)

public enum class LlmRole {
    USER,
    ASSISTANT,
}

public sealed interface LlmEvent {
    public data class Text(val text: String) : LlmEvent

    /** Token counts are null when the provider sent none. */
    public data class Done(
        val stopReason: StopReason,
        val inputTokens: Int?,
        val outputTokens: Int?,
    ) : LlmEvent

    /**
     * [providerMessage] is what the provider said about the error, if anything, with the key taken
     * out. It is always null for [LlmError.BAD_KEY].
     */
    public data class Failed(val error: LlmError, val providerMessage: String? = null) : LlmEvent
}

public enum class StopReason {
    END,
    CONTENT_FILTER,
    OTHER,
}

public enum class LlmError {
    NO_KEY,
    BAD_KEY,
    RATE_LIMIT,
    OFFLINE,
    TIMEOUT,
    REJECTED,

    /** The reply reached the model's token limit. Thinking counts too, so it may have no text. */
    OUT_OF_TOKENS,

    /** Also: the model is not saved, a redirect, or a reply that stops early or makes no sense. */
    OTHER,
}
