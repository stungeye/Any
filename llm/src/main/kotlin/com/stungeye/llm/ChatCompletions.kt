package com.stungeye.llm

import com.stungeye.llm.LlmEvent.Done
import com.stungeye.llm.LlmEvent.Failed
import com.stungeye.llm.LlmEvent.Text
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** The Chat Completions API, as Gemini and OpenRouter take it. */
internal data class ChatCompletions(private val effortField: EffortField) : WireFormat {

    enum class EffortField {
        /** `reasoning_effort`, as Gemini and OpenAI take it. */
        TOP_LEVEL,

        /** `reasoning.effort`, as OpenRouter takes it. */
        REASONING_OBJECT,
    }

    override val path = "chat/completions"
    override val keyHeader = "Authorization"
    override val keyPrefix = "Bearer "

    override fun requestBody(model: SavedModel, request: LlmRequest): String = buildJsonObject {
        put("model", model.providerModelId)
        putJsonArray("messages") {
            if (request.system.isNotEmpty()) {
                addJsonObject {
                    put("role", "system")
                    put("content", request.system)
                }
            }
            request.messages.forEach {
                addJsonObject {
                    put("role", it.role.name.lowercase())
                    put("content", it.text)
                }
            }
        }
        put("stream", true)
        // Gemini needs this to send token counts. OpenRouter always sends them.
        putJsonObject("stream_options") { put("include_usage", true) }
        // Both providers take this field. OpenRouter prefers max_completion_tokens.
        put("max_tokens", model.tokenLimit)
        val effort = model.effort.takeIf { it != Effort.MODEL_DEFAULT }?.name?.lowercase()
        if (effort != null) {
            when (effortField) {
                EffortField.TOP_LEVEL -> put("reasoning_effort", effort)
                EffortField.REASONING_OBJECT ->
                    putJsonObject("reasoning") {
                        put("effort", effort)
                    }
            }
        }
    }
        .toString()

    override fun replyReader(): ReplyReader = Reader()

    override fun errorMessage(body: String): String? =
        (parseObject(body)?.get("error") as? JsonObject)?.string("message")

    private class Reader : ReplyReader {
        private var finishReason: String? = null
        private var inputTokens: Int? = null
        private var outputTokens: Int? = null

        override fun read(event: ServerSentEvent): List<LlmEvent> {
            if (event.data == "[DONE]") return listOf(streamEnded())
            val chunk = parseObject(event.data) ?: return listOf(Failed(LlmError.OTHER))
            (chunk["error"] as? JsonObject)?.let {
                return listOf(failedFrom(it))
            }
            (chunk["usage"] as? JsonObject)?.let {
                inputTokens = it.int("prompt_tokens") ?: inputTokens
                outputTokens = it.int("completion_tokens") ?: outputTokens
            }
            val choice = (chunk["choices"] as? JsonArray)?.firstOrNull() as? JsonObject
            choice?.string("finish_reason")?.let { finishReason = it }
            val text = (choice?.get("delta") as? JsonObject)?.string("content")
            return listOfNotNull(text?.takeIf { it.isNotEmpty() }?.let(::Text))
        }

        override fun streamEnded(): LlmEvent =
            when (finishReason) {
                // The stream stopped early.
                null,
                "error" -> Failed(LlmError.OTHER)
                "length" -> Failed(LlmError.OUT_OF_TOKENS)
                "stop" -> Done(StopReason.END, inputTokens, outputTokens)
                "content_filter" -> Done(StopReason.CONTENT_FILTER, inputTokens, outputTokens)
                else -> Done(StopReason.OTHER, inputTokens, outputTokens)
            }

        private fun failedFrom(error: JsonObject): Failed {
            val code = (error["code"] as? JsonPrimitive)?.intOrNull
            return Failed(code?.let(::errorOfStatus) ?: LlmError.OTHER, error.string("message"))
        }
    }
}

/** Null if the text is not a JSON object. Gemini may send a list holding one error object. */
private fun parseObject(text: String): JsonObject? {
    val json =
        try {
            Json.parseToJsonElement(text)
        } catch (_: SerializationException) {
            return null
        }
    return ((json as? JsonArray)?.firstOrNull() ?: json) as? JsonObject
}

private fun JsonObject.string(name: String): String? = (get(name) as? JsonPrimitive)?.contentOrNull

private fun JsonObject.int(name: String): Int? = (get(name) as? JsonPrimitive)?.intOrNull
