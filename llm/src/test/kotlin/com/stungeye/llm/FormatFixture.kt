package com.stungeye.llm

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import mockwebserver3.RecordedRequest

/** What a fake provider sends and receives in one wire format, for the shared client tests. */
internal interface FormatFixture {
    val providerType: ProviderType

    /** The key the request carried, or null. */
    fun keyOf(request: RecordedRequest): String?

    /** The effort the request asked for, or null if it asked for none. */
    fun effortOf(body: JsonObject): String?

    fun textEvent(text: String): String

    /** The text, then a normal end with these token counts. */
    fun reply(pieces: List<String>, inputTokens: Int, outputTokens: Int): String

    /** The text, then an end at the token limit. */
    fun cutOff(pieces: List<String>): String

    /** The text, then a rate limit error in the stream. */
    fun rateLimitMidStream(pieces: List<String>, message: String): String

    fun errorBody(code: Int, message: String): String

    /** An event that is not valid JSON. */
    val brokenEvent: String
}

internal object ChatCompletionsFixture : FormatFixture {
    override val providerType = ProviderType.OPENAI_COMPATIBLE

    override fun toString() = "Chat Completions"

    override fun keyOf(request: RecordedRequest) =
        request.headers["Authorization"]?.removePrefix("Bearer ")

    override fun effortOf(body: JsonObject) = body["reasoning_effort"]?.jsonPrimitive?.contentOrNull

    override fun textEvent(text: String) = chunk(content = text)

    override fun reply(pieces: List<String>, inputTokens: Int, outputTokens: Int) =
        texts(pieces) +
            chunk(finishReason = "stop") +
            data(
                buildJsonObject {
                    putJsonArray("choices") {}
                    putJsonObject("usage") {
                        put("prompt_tokens", inputTokens)
                        put("completion_tokens", outputTokens)
                    }
                }
                    .toString()
            ) +
            DONE

    override fun cutOff(pieces: List<String>) =
        texts(pieces) + chunk(finishReason = "length") + DONE

    override fun rateLimitMidStream(pieces: List<String>, message: String) =
        texts(pieces) +
            data(
                buildJsonObject {
                    putJsonObject("error") {
                        put("code", 429)
                        put("message", message)
                    }
                    putJsonArray("choices") {
                        addJsonObject {
                            putJsonObject("delta") { put("content", "") }
                            put("finish_reason", "error")
                        }
                    }
                }
                    .toString()
            )

    override fun errorBody(code: Int, message: String) = buildJsonObject {
        putJsonObject("error") {
            put("code", code)
            put("message", message)
        }
    }
        .toString()

    override val brokenEvent = data("{not json")

    fun chunk(content: String? = null, finishReason: String? = null) =
        data(
            buildJsonObject {
                putJsonArray("choices") {
                    addJsonObject {
                        put("index", 0)
                        putJsonObject("delta") { if (content != null) put("content", content) }
                        put("finish_reason", finishReason)
                    }
                }
            }
                .toString()
        )

    private fun texts(pieces: List<String>) = pieces.joinToString("") { textEvent(it) }

    private fun data(json: String) = "data: $json\n\n"

    private const val DONE = "data: [DONE]\n\n"
}

internal object ClaudeMessagesFixture : FormatFixture {
    override val providerType = ProviderType.CLAUDE

    override fun toString() = "Claude Messages"

    override fun keyOf(request: RecordedRequest) = request.headers["x-api-key"]

    override fun effortOf(body: JsonObject) =
        (body["output_config"] as? JsonObject)?.get("effort")?.jsonPrimitive?.contentOrNull

    override fun textEvent(text: String) =
        event(
            "content_block_delta",
            buildJsonObject {
                put("type", "content_block_delta")
                put("index", 0)
                putJsonObject("delta") {
                    put("type", "text_delta")
                    put("text", text)
                }
            },
        )

    override fun reply(pieces: List<String>, inputTokens: Int, outputTokens: Int) =
        start(inputTokens) + texts(pieces) + end("end_turn", outputTokens)

    override fun cutOff(pieces: List<String>) = start(1) + texts(pieces) + end("max_tokens", 1)

    override fun rateLimitMidStream(pieces: List<String>, message: String) =
        start(1) + texts(pieces) + error("rate_limit_error", message)

    override fun errorBody(code: Int, message: String) = errorJson(typeOf(code), message).toString()

    override val brokenEvent = "event: content_block_delta\ndata: {not json\n\n"

    fun start(inputTokens: Int) =
        event(
            "message_start",
            buildJsonObject {
                put("type", "message_start")
                putJsonObject("message") {
                    put("id", "msg_1")
                    put("type", "message")
                    put("role", "assistant")
                    putJsonArray("content") {}
                    put("model", "claude-test")
                    put("stop_reason", null as String?)
                    putJsonObject("usage") {
                        put("input_tokens", inputTokens)
                        put("output_tokens", 1)
                    }
                }
            },
        ) +
            event(
                "content_block_start",
                buildJsonObject {
                    put("type", "content_block_start")
                    put("index", 0)
                    putJsonObject("content_block") {
                        put("type", "text")
                        put("text", "")
                    }
                },
            )

    /** The block's end, then the stop reason and output count, then the message's end. */
    fun end(stopReason: String?, outputTokens: Int) =
        event(
            "content_block_stop",
            buildJsonObject {
                put("type", "content_block_stop")
                put("index", 0)
            },
        ) +
            messageDelta(stopReason, outputTokens) +
            event("message_stop", buildJsonObject { put("type", "message_stop") })

    fun messageDelta(stopReason: String?, outputTokens: Int) =
        event(
            "message_delta",
            buildJsonObject {
                put("type", "message_delta")
                putJsonObject("delta") {
                    put("stop_reason", stopReason)
                    put("stop_sequence", null as String?)
                }
                putJsonObject("usage") { put("output_tokens", outputTokens) }
            },
        )

    fun error(type: String, message: String) = event("error", errorJson(type, message))

    fun event(type: String, data: JsonObject) = "event: $type\ndata: $data\n\n"

    private fun texts(pieces: List<String>) = pieces.joinToString("") { textEvent(it) }

    private fun errorJson(type: String, message: String) = buildJsonObject {
        put("type", "error")
        putJsonObject("error") {
            put("type", type)
            put("message", message)
        }
    }

    private fun typeOf(code: Int) =
        when (code) {
            400 -> "invalid_request_error"
            401 -> "authentication_error"
            403 -> "permission_error"
            408,
            504 -> "timeout_error"
            429 -> "rate_limit_error"
            529 -> "overloaded_error"
            else -> "api_error"
        }
}

internal object OpenAiResponsesFixture : FormatFixture {
    override val providerType = ProviderType.OPENAI

    override fun toString() = "OpenAI Responses"

    override fun keyOf(request: RecordedRequest) =
        request.headers["Authorization"]?.removePrefix("Bearer ")

    override fun effortOf(body: JsonObject) =
        (body["reasoning"] as? JsonObject)?.get("effort")?.jsonPrimitive?.contentOrNull

    override fun textEvent(text: String) =
        event(
            "response.output_text.delta",
            buildJsonObject {
                put("item_id", "msg_1")
                put("output_index", 0)
                put("content_index", 0)
                put("delta", text)
            },
        )

    override fun reply(pieces: List<String>, inputTokens: Int, outputTokens: Int) =
        created() + texts(pieces) + end("response.completed", inputTokens, outputTokens)

    override fun cutOff(pieces: List<String>) =
        created() + texts(pieces) + end("response.incomplete", 1, 1, reason = "max_output_tokens")

    override fun rateLimitMidStream(pieces: List<String>, message: String) =
        created() + texts(pieces) + failed("rate_limit_exceeded", message)

    override fun errorBody(code: Int, message: String) = buildJsonObject {
        putJsonObject("error") {
            put("message", message)
            put("type", if (code == 429) "rate_limit_error" else "invalid_request_error")
            put("param", null as String?)
            put("code", null as String?)
        }
    }
        .toString()

    override val brokenEvent = "event: response.output_text.delta\ndata: {not json\n\n"

    fun created() =
        event("response.created", buildJsonObject { put("response", response("in_progress")) })

    /** An end event of [type], with this status reason and these token counts. */
    fun end(type: String, inputTokens: Int, outputTokens: Int, reason: String? = null) =
        event(
            type,
            buildJsonObject {
                put(
                    "response",
                    response(
                        status = type.removePrefix("response."),
                        reason = reason,
                        inputTokens = inputTokens,
                        outputTokens = outputTokens,
                    ),
                )
            },
        )

    fun failed(code: String?, message: String) =
        event(
            "response.failed",
            buildJsonObject {
                put(
                    "response",
                    buildJsonObject {
                        put("id", "resp_1")
                        put("status", "failed")
                        putJsonObject("error") {
                            put("code", code)
                            put("message", message)
                        }
                    },
                )
            },
        )

    /** A server-sent event with an event line, and the type in its data too. */
    fun event(type: String, fields: JsonObject) =
        "event: $type\ndata: ${JsonObject(mapOf("type" to JsonPrimitive(type)) + fields)}\n\n"

    private fun response(
        status: String,
        reason: String? = null,
        inputTokens: Int? = null,
        outputTokens: Int? = null,
    ) = buildJsonObject {
        put("id", "resp_1")
        put("object", "response")
        put("status", status)
        put("store", false)
        if (reason != null) putJsonObject("incomplete_details") { put("reason", reason) }
        if (inputTokens != null && outputTokens != null) {
            putJsonObject("usage") {
                put("input_tokens", inputTokens)
                put("output_tokens", outputTokens)
                putJsonObject("output_tokens_details") { put("reasoning_tokens", 0) }
                put("total_tokens", inputTokens + outputTokens)
            }
        }
    }

    private fun texts(pieces: List<String>) = pieces.joinToString("") { textEvent(it) }
}

internal object GeminiInteractionsFixture : FormatFixture {
    override val providerType = ProviderType.GEMINI

    override fun toString() = "Gemini Interactions"

    override fun keyOf(request: RecordedRequest) = request.headers["x-goog-api-key"]

    override fun effortOf(body: JsonObject) =
        (body["generation_config"] as? JsonObject)
            ?.get("thinking_level")
            ?.jsonPrimitive
            ?.contentOrNull

    override fun textEvent(text: String) =
        event(
            "step.delta",
            buildJsonObject {
                put("index", 1)
                putJsonObject("delta") {
                    put("type", "text")
                    put("text", text)
                }
            },
        )

    override fun reply(pieces: List<String>, inputTokens: Int, outputTokens: Int) =
        created() + texts(pieces) + completed("completed", inputTokens, outputTokens) + DONE

    override fun cutOff(pieces: List<String>) =
        created() + texts(pieces) + completed("incomplete", 1, 1) + DONE

    override fun rateLimitMidStream(pieces: List<String>, message: String) =
        created() + texts(pieces) + error("rate_limit_exceeded", message)

    override fun errorBody(code: Int, message: String) = buildJsonObject {
        putJsonObject("error") {
            put("code", codeOf(code))
            put("message", message)
        }
    }
        .toString()

    override val brokenEvent = "event: step.delta\ndata: {not json\n\n"

    /** The interaction's start, then the model's output step. */
    fun created() =
        event(
            "interaction.created",
            buildJsonObject {
                putJsonObject("interaction") {
                    put("id", "v1_1")
                    put("status", "in_progress")
                    put("object", "interaction")
                }
            },
        ) +
            event(
                "step.start",
                buildJsonObject {
                    put("index", 1)
                    putJsonObject("step") { put("type", "model_output") }
                },
            )

    /** The end event with [status] and these token counts. */
    fun completed(status: String, inputTokens: Int, outputTokens: Int, thought: Int = 0) =
        event(
            "interaction.completed",
            buildJsonObject {
                putJsonObject("interaction") {
                    put("id", "v1_1")
                    put("status", status)
                    putJsonObject("usage") {
                        put("total_tokens", inputTokens + outputTokens + thought)
                        put("total_input_tokens", inputTokens)
                        put("total_output_tokens", outputTokens)
                        put("total_thought_tokens", thought)
                    }
                }
            },
        )

    fun error(code: String?, message: String) =
        event(
            "error",
            buildJsonObject {
                putJsonObject("error") {
                    put("code", code)
                    put("message", message)
                }
            },
        )

    /** A server-sent event with an event line, and the type in its data too. */
    fun event(type: String, fields: JsonObject) =
        "event: $type\ndata: ${JsonObject(fields + ("event_type" to JsonPrimitive(type)))}\n\n"

    private fun texts(pieces: List<String>) = pieces.joinToString("") { textEvent(it) }

    private fun codeOf(status: Int) =
        when (status) {
            400 -> "invalid_request"
            401 -> "authentication"
            403 -> "permission_denied"
            404 -> "model_not_found"
            429 -> "rate_limit_exceeded"
            503 -> "service_unavailable"
            504 -> "deadline_exceeded"
            else -> "api_error"
        }

    private const val DONE = "event: done\ndata: [DONE]\n\n"
}
