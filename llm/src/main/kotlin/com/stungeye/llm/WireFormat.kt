package com.stungeye.llm

/**
 * One provider API: what to send and how to read the reply. It names the header the key goes in,
 * but never holds the key.
 */
internal interface WireFormat {
    /** Added to the provider's base URL. */
    val path: String

    val keyHeader: String

    /** Goes before the key in [keyHeader]. */
    val keyPrefix: String

    /** Sent with every request, besides the key. */
    val headers: Map<String, String>

    fun requestBody(model: SavedModel, request: LlmRequest): String

    /** A reader for one reply. */
    fun replyReader(): ReplyReader

    /** What the provider said in an error response body, if it can be found. */
    fun errorMessage(body: String): String?

    /** The error an error response stands for. Most providers say it by the status alone. */
    fun errorOf(status: Int, body: String): LlmError = errorOfStatus(status)
}

/** Reads one streamed reply. */
internal interface ReplyReader {
    /** The events this server-sent event holds. A [LlmEvent.Done] or [LlmEvent.Failed] ends it. */
    fun read(event: ServerSentEvent): List<LlmEvent>

    /** How the reply ends when the stream ends with no end event. */
    fun streamEnded(): LlmEvent
}

/** The error a status code stands for, in a response or in a stream. */
internal fun errorOfStatus(code: Int): LlmError =
    when (code) {
        401 -> LlmError.BAD_KEY
        408,
        504,
        524 -> LlmError.TIMEOUT
        429 -> LlmError.RATE_LIMIT
        in 400..499 -> LlmError.REJECTED
        else -> LlmError.OTHER
    }

/** The effort as providers spell it, or null for model default, which sends none. */
internal val Effort.wireName: String?
    get() = takeIf { it != Effort.MODEL_DEFAULT }?.name?.lowercase()

internal fun formatOf(type: ProviderType): WireFormat =
    when (type) {
        ProviderType.OPENAI_COMPATIBLE -> ChatCompletions(ChatCompletions.EffortField.TOP_LEVEL)
        ProviderType.OPENROUTER -> ChatCompletions(ChatCompletions.EffortField.REASONING_OBJECT)
        ProviderType.CLAUDE -> ClaudeMessages
        ProviderType.OPENAI -> OpenAiResponses
        ProviderType.GEMINI -> GeminiInteractions
    }
