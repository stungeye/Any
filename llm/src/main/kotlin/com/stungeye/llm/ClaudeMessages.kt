package com.stungeye.llm

import com.stungeye.llm.LlmEvent.Done
import com.stungeye.llm.LlmEvent.Failed
import com.stungeye.llm.LlmEvent.Text
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** Claude's own Messages API, which takes effort, unlike its OpenAI-style one. */
internal data object ClaudeMessages : WireFormat {
    override val path = "messages"
    override val keyHeader = "x-api-key"
    override val keyPrefix = ""
    override val headers = mapOf("anthropic-version" to "2026-10-21")

    override fun requestBody(model: SavedModel, request: LlmRequest): String = buildJsonObject {
        put("model", model.providerModelId)
        put("max_tokens", model.tokenLimit)
        if (request.system.isNotEmpty()) put("system", request.system)
        putJsonArray("messages") {
            request.messages.forEach {
                addJsonObject {
                    put("role", it.role.name.lowercase())
                    put("content", it.text)
                }
            }
        }
        put("stream", true)
        if (model.effort != Effort.MODEL_DEFAULT) {
            putJsonObject("output_config") { put("effort", model.effort.name.lowercase()) }
        }
    }
        .toString()

    override fun replyReader(): ReplyReader = Reader()

    override fun errorMessage(body: String): String? =
        (parseObject(body)?.get("error") as? JsonObject)?.string("message")

    private class Reader : ReplyReader {
        private var stopReason: String? = null
        private var inputTokens: Int? = null
        private var outputTokens: Int? = null

        override fun read(event: ServerSentEvent): List<LlmEvent> {
            // ping, and event types added after this was written, whatever their data.
            if (event.type !in READ_TYPES) return emptyList()
            val data = parseObject(event.data) ?: return listOf(Failed(LlmError.OTHER))
            when (event.type) {
                "message_start" -> (data["message"] as? JsonObject)?.let(::readUsage)
                "content_block_delta" -> {
                    val delta = data["delta"] as? JsonObject
                    // Thinking and other block types are not shown.
                    if (delta?.string("type") == "text_delta") {
                        return listOfNotNull(
                            delta.string("text")?.takeIf { it.isNotEmpty() }?.let(::Text)
                        )
                    }
                }
                "message_delta" -> {
                    (data["delta"] as? JsonObject)?.string("stop_reason")?.let { stopReason = it }
                    readUsage(data)
                }
                "message_stop" -> return listOf(end())
                "error" -> return listOf(failedFrom(data["error"] as? JsonObject))
            }
            return emptyList()
        }

        /** The stream stopped before message_stop. */
        override fun streamEnded(): LlmEvent = Failed(LlmError.OTHER)

        /** Counts in message_delta are totals so far, so the last one wins. */
        private fun readUsage(holder: JsonObject) {
            val usage = holder["usage"] as? JsonObject ?: return
            inputTokens = usage.int("input_tokens") ?: inputTokens
            outputTokens = usage.int("output_tokens") ?: outputTokens
        }

        private fun end(): LlmEvent =
            when (stopReason) {
                null -> Failed(LlmError.OTHER)
                "max_tokens",
                "model_context_window_exceeded" -> Failed(LlmError.OUT_OF_TOKENS)
                "end_turn",
                "stop_sequence" -> Done(StopReason.END, inputTokens, outputTokens)
                "refusal" -> Done(StopReason.CONTENT_FILTER, inputTokens, outputTokens)
                else -> Done(StopReason.OTHER, inputTokens, outputTokens)
            }

        private fun failedFrom(error: JsonObject?): Failed =
            Failed(errorOfType(error?.string("type")), error?.string("message"))
    }

    private val READ_TYPES =
        setOf("message_start", "content_block_delta", "message_delta", "message_stop", "error")

    /** An error type in a stream, mapped as its status would be. */
    private fun errorOfType(type: String?): LlmError =
        when (type) {
            "authentication_error" -> LlmError.BAD_KEY
            "rate_limit_error" -> LlmError.RATE_LIMIT
            "timeout_error" -> LlmError.TIMEOUT
            "invalid_request_error",
            "billing_error",
            "permission_error",
            "not_found_error",
            "conflict_error",
            "request_too_large" -> LlmError.REJECTED
            else -> LlmError.OTHER
        }
}
