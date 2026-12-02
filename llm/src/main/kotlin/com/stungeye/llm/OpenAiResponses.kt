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

/**
 * OpenAI's Responses API, which takes max_output_tokens for every model, unlike Chat Completions.
 */
internal data object OpenAiResponses : WireFormat {
    override val path = "responses"
    override val keyHeader = "Authorization"
    override val keyPrefix = "Bearer "
    override val headers = emptyMap<String, String>()

    override fun requestBody(model: SavedModel, request: LlmRequest): String = buildJsonObject {
        put("model", model.providerModelId)
        if (request.system.isNotEmpty()) put("instructions", request.system)
        putJsonArray("input") {
            request.messages.forEach {
                addJsonObject {
                    put("role", it.role.name.lowercase())
                    put("content", it.text)
                }
            }
        }
        put("stream", true)
        // OpenAI keeps requests for at least 30 days unless told not to.
        put("store", false)
        put("max_output_tokens", model.tokenLimit)
        model.effort.wireName?.let { effort ->
            putJsonObject("reasoning") { put("effort", effort) }
        }
    }
        .toString()

    override fun replyReader(): ReplyReader = Reader()

    override fun errorMessage(body: String): String? = errorObjectMessage(body)

    private class Reader : ReplyReader {
        private var refused = false

        override fun read(event: ServerSentEvent): List<LlmEvent> {
            // Thinking, tools, and event types added after this was written, whatever their data.
            if (event.type != null && event.type !in READ_TYPES) return emptyList()
            // The docs do not say OpenAI sends this. If it comes, the end event did not.
            if (event.data == "[DONE]") return listOf(streamEnded())
            val data = parseObject(event.data) ?: return listOf(Failed(LlmError.OTHER))
            val response = data["response"] as? JsonObject
            return when (data.string("type") ?: event.type) {
                "response.output_text.delta" -> textOf(data)
                // A refusal is the model's own words, so it is shown.
                "response.refusal.delta" -> {
                    refused = true
                    textOf(data)
                }
                "response.completed" -> listOf(end(response, StopReason.END))
                "response.incomplete" -> listOf(incomplete(response))
                "response.failed" -> listOf(failedFrom(response?.get("error") as? JsonObject))
                // The docs read show code and message at the top; some clients see them nested.
                "error" -> listOf(failedFrom(data["error"] as? JsonObject ?: data))
                else -> emptyList()
            }
        }

        /** The stream stopped before an end event. */
        override fun streamEnded(): LlmEvent = Failed(LlmError.OTHER)

        private fun textOf(data: JsonObject): List<LlmEvent> =
            listOfNotNull(data.string("delta")?.takeIf { it.isNotEmpty() }?.let(::Text))

        private fun incomplete(response: JsonObject?): LlmEvent =
            when ((response?.get("incomplete_details") as? JsonObject)?.string("reason")) {
                "max_output_tokens" -> Failed(LlmError.OUT_OF_TOKENS)
                "content_filter" -> end(response, StopReason.CONTENT_FILTER)
                else -> end(response, StopReason.OTHER)
            }

        private fun end(response: JsonObject?, reason: StopReason): Done {
            val usage = response?.get("usage") as? JsonObject
            return Done(
                if (refused) StopReason.CONTENT_FILTER else reason,
                usage?.int("input_tokens"),
                usage?.int("output_tokens"),
            )
        }

        private fun failedFrom(error: JsonObject?): Failed =
            Failed(errorOfCode(error?.string("code")), error?.string("message"))
    }

    private val READ_TYPES =
        setOf(
            "response.output_text.delta",
            "response.refusal.delta",
            "response.completed",
            "response.incomplete",
            "response.failed",
            "error",
        )

    private fun errorOfCode(code: String?): LlmError =
        when (code) {
            "rate_limit_exceeded" -> LlmError.RATE_LIMIT
            "invalid_prompt" -> LlmError.REJECTED
            else -> LlmError.OTHER
        }
}
