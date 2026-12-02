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
