package com.stungeye.llm

import kotlinx.serialization.json.JsonObject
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
