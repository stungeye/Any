package com.stungeye.any.runtime

import com.stungeye.llm.LlmMessage
import com.stungeye.llm.LlmRole
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

/** A call the page made through `any`. Answers carry its [id], so the page can settle it. */
sealed interface BridgeCall {
    /** `any.llm`. [system] is empty when the app gave none. */
    data class Llm(val id: Int, val system: String, val messages: List<LlmMessage>) : BridgeCall

    /** `any.fetch`. The request is checked when it is made, not when it is read. */
    data class Fetch(val id: Int, val request: FetchRequest) : BridgeCall

    /** A call that is wrong in itself. [id] is null if even that could not be read. */
    data class Bad(val id: Int?, val message: String) : BridgeCall
}

/** Why a call failed, as the page's `Error.code`. */
enum class BridgeError(val code: String) {
    NO_MODEL("no-model"),
    DENIED("denied"),
    PRIVATE_ADDRESS("private-address"),
    OFFLINE("offline"),
    TIMEOUT("timeout"),
    RATE_LIMIT("rate-limit"),
    TOO_BIG("too-big"),
    BAD_REQUEST("bad-request"),
    FAILED("failed"),
}

/**
 * What Any sends back for a call: any number of [Text], then one [LlmDone], [FetchDone], or
 * [Failed].
 */
sealed interface BridgeAnswer {
    fun toJson(): String

    /** A part of an LLM reply, for `onText`. */
    data class Text(val id: Int, val text: String) : BridgeAnswer {
        override fun toJson() = buildJsonObject {
            put("id", id)
            put("type", "text")
            put("text", text)
        }
            .toString()
    }

    /** The whole LLM reply, which the call's promise gives. */
    data class LlmDone(val id: Int, val text: String) : BridgeAnswer {
        override fun toJson() = buildJsonObject {
            put("id", id)
            put("type", "done")
            put("value", text)
        }
            .toString()
    }

    /** A `fetch` reply, which the call's promise gives as `{ status, headers, text }`. */
    data class FetchDone(
        val id: Int,
        val status: Int,
        val headers: Map<String, String>,
        val text: String,
    ) : BridgeAnswer {
        override fun toJson() = buildJsonObject {
            put("id", id)
            put("type", "done")
            put(
                "value",
                buildJsonObject {
                    put("status", status)
                    put("headers", buildJsonObject { headers.forEach { (n, v) -> put(n, v) } })
                    put("text", text)
                },
            )
        }
            .toString()
    }

    data class Failed(val id: Int?, val error: BridgeError, val message: String) : BridgeAnswer {
        override fun toJson() = buildJsonObject {
            put("id", id)
            put("type", "error")
            put("code", error.code)
            put("message", message)
        }
            .toString()
    }
}

/**
 * Reads a call as the shell's script writes it. Never throws: a broken call reads as
 * [BridgeCall.Bad].
 */
fun readBridgeCall(json: String): BridgeCall {
    val call =
        try {
            Json.parseToJsonElement(json) as? JsonObject
        } catch (_: SerializationException) {
            null
        } ?: return BridgeCall.Bad(null, "The call is not a JSON object.")
    val id = (call["id"] as? JsonPrimitive)?.takeUnless { it.isString }?.intOrNull
    return when (val kind = call.text("kind")) {
        "llm" -> readLlmCall(id, call)
        "fetch" -> readFetchCall(id, call)
        else -> BridgeCall.Bad(id, "Unknown kind of call: $kind.")
    }
}

private fun readLlmCall(id: Int?, call: JsonObject): BridgeCall {
    if (id == null) return BridgeCall.Bad(null, "The call has no ID.")
    val system =
        if (call.isMissing("system")) ""
        else call.text("system") ?: return bad(id, "system must be text.")
    val messages =
        (call["messages"] as? JsonArray)?.map { readMessage(it) ?: return bad(id, BAD_MESSAGE) }
    if (messages.isNullOrEmpty()) return bad(id, "any.llm needs at least one message.")
    return BridgeCall.Llm(id, system, messages)
}

private fun readFetchCall(id: Int?, call: JsonObject): BridgeCall {
    if (id == null) return BridgeCall.Bad(null, "The call has no ID.")
    val url = call.text("url") ?: return bad(id, "any.fetch needs a URL.")
    val method =
        if (call.isMissing("method")) "GET"
        else call.text("method") ?: return bad(id, "method must be text.")
    val headers =
        if (call.isMissing("headers")) emptyMap()
        else
            (call["headers"] as? JsonObject)?.mapValues { (_, value) ->
                (value as? JsonPrimitive)?.takeIf { it.isString }?.content
                    ?: return bad(id, BAD_HEADERS)
            } ?: return bad(id, BAD_HEADERS)
    val body =
        if (call.isMissing("body")) null
        else call.text("body") ?: return bad(id, "body must be text.")
    return BridgeCall.Fetch(id, FetchRequest(url, method, headers, body))
}

private fun readMessage(element: JsonElement): LlmMessage? {
    val message = element as? JsonObject ?: return null
    val role =
        when (message.text("role")) {
            "user" -> LlmRole.USER
            "assistant" -> LlmRole.ASSISTANT
            else -> return null
        }
    return LlmMessage(role, message.text("text") ?: return null)
}

/** The field as text, or null if it is missing or not a string. */
private fun JsonObject.text(name: String): String? =
    (get(name) as? JsonPrimitive)?.takeIf { it.isString }?.content

/** JSON.stringify leaves out a field that is undefined, and the app may pass null. */
private fun JsonObject.isMissing(name: String) = get(name) in listOf(null, JsonNull)

private fun bad(id: Int, message: String) = BridgeCall.Bad(id, message)

private const val BAD_HEADERS = "headers must be an object of text values by name."

private const val BAD_MESSAGE =
    "Each message needs a role, \"user\" or \"assistant\", and its text."
