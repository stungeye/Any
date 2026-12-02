package com.stungeye.llm

import com.stungeye.llm.LlmEvent.Done
import com.stungeye.llm.LlmEvent.Failed
import com.stungeye.llm.LlmEvent.Text
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** Gemini's Interactions API, which Google recommends over generateContent for new projects. */
internal data object GeminiInteractions : WireFormat {
    override val path = "interactions"
    override val keyHeader = "x-goog-api-key"
    override val keyPrefix = ""
    override val headers = emptyMap<String, String>()

    override fun requestBody(model: SavedModel, request: LlmRequest): String = buildJsonObject {
        put("model", model.providerModelId)
        if (request.system.isNotEmpty()) put("system_instruction", request.system)
        putJsonArray("input") {
            request.messages.forEach {
                addJsonObject {
                    put("type", stepTypeOf(it.role))
                    putJsonArray("content") {
                        addJsonObject {
                            put("type", "text")
                            put("text", it.text)
                        }
                    }
                }
            }
        }
        put("stream", true)
        // Gemini keeps requests for up to 55 days unless told not to.
        put("store", false)
        putJsonObject("generation_config") {
            put("max_output_tokens", model.tokenLimit)
            model.effort.wireName?.let { put("thinking_level", it) }
        }
    }
        .toString()

    override fun replyReader(): ReplyReader = Reader()

    override fun errorMessage(body: String): String? = errorObjectMessage(body)

    /** Gemini answers a bad key with status 400, not 401. */
    override fun errorOf(status: Int, body: String): LlmError {
        val error = parseObject(body)?.get("error") as? JsonObject
        val keyInvalid =
            error?.string("message")?.startsWith("API key not valid") == true ||
                (error?.get("details") as? JsonArray).orEmpty().any {
                    (it as? JsonObject)?.string("reason") == "API_KEY_INVALID"
                }
        return if (status == 400 && keyInvalid) LlmError.BAD_KEY else errorOfStatus(status)
    }

    private fun stepTypeOf(role: LlmRole) =
        when (role) {
            LlmRole.USER -> "user_input"
            LlmRole.ASSISTANT -> "model_output"
        }

    private class Reader : ReplyReader {
        override fun read(event: ServerSentEvent): List<LlmEvent> {
            // Thinking, tools, and event types added after this was written, whatever their data.
            if (event.type != null && event.type !in READ_TYPES) return emptyList()
            val data = parseObject(event.data) ?: return listOf(Failed(LlmError.OTHER))
            return when (data.string("event_type") ?: event.type) {
                "step.delta" -> textOf(data["delta"] as? JsonObject)
                "interaction.completed" -> listOf(end(data["interaction"] as? JsonObject))
                // The docs show the error nested. Read it at the top too, as for OpenAI.
                "error" -> listOf(stoppedBy(data["error"] as? JsonObject ?: data))
                else -> emptyList()
            }
        }

        /** The stream stopped before interaction.completed. */
        override fun streamEnded(): LlmEvent = Failed(LlmError.OTHER)

        /** Thought summaries and signatures are deltas too, with another type. */
        private fun textOf(delta: JsonObject?): List<LlmEvent> {
            if (delta?.string("type") != "text") return emptyList()
            return listOfNotNull(delta.string("text")?.takeIf { it.isNotEmpty() }?.let(::Text))
        }

        private fun end(interaction: JsonObject?): LlmEvent {
            val usage = interaction?.get("usage") as? JsonObject
            val inputTokens = usage?.int("total_input_tokens")
            // Gemini counts thinking apart. Claude and OpenAI count it as output, so Any does too.
            val counts =
                listOfNotNull(usage?.int("total_output_tokens"), usage?.int("total_thought_tokens"))
            val outputTokens = counts.takeIf { it.isNotEmpty() }?.sum()
            return when (interaction?.string("status")) {
                "completed" -> Done(StopReason.END, inputTokens, outputTokens)
                // The docs give hitting the token limit as the example, and no reason field.
                "incomplete" -> Failed(LlmError.OUT_OF_TOKENS)
                "failed" ->
                    stoppedBy((interaction["errors"] as? JsonArray)?.firstOrNull() as? JsonObject)
                else -> Done(StopReason.OTHER, inputTokens, outputTokens)
            }
        }

        private fun stoppedBy(error: JsonObject?): LlmEvent {
            val code = error?.string("code")
            if (code in BLOCKED_CODES) return Done(StopReason.CONTENT_FILTER, null, null)
            return Failed(errorOfStatus(statusOfCode(code)), error?.string("message"))
        }
    }

    /** A done event comes after interaction.completed, so it is not read: the reply has ended. */
    private val READ_TYPES = setOf("step.delta", "interaction.completed", "error")

    /** Codes for a reply that a filter stopped. The docs list these as "generation blocked". */
    private val BLOCKED_CODES =
        setOf(
            "safety",
            "recitation",
            "language",
            "prohibited_content",
            "spii",
            "blocklist",
            "jailbreak",
            "image_safety",
            "image_prohibited_content",
            "image_recitation",
            "image_other",
            "content_blocked",
        )

    /**
     * The HTTP status an error code goes with, so a stream error maps as its status would. Codes
     * not in Gemini's table are the status's own name, such as unauthorized.
     */
    private fun statusOfCode(code: String?): Int =
        when (code) {
            "invalid_request",
            "failed_precondition",
            "parameter_unknown",
            "bad_request" -> 400
            "authentication",
            "unauthorized" -> 401
            "payment_required" -> 402
            "permission_denied",
            "forbidden" -> 403
            "not_found",
            "model_not_found" -> 404
            "request_timeout" -> 408
            "already_exists",
            "aborted" -> 409
            "out_of_range" -> 416
            "rate_limit_exceeded",
            "quota_exceeded",
            "too_many_requests" -> 429
            "cancelled" -> 499
            "deadline_exceeded",
            "gateway_timeout" -> 504
            else -> 500
        }
}
