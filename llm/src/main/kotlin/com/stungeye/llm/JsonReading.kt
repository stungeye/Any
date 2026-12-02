package com.stungeye.llm

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/** Null if the text is not a JSON object. Gemini may send a list holding one error object. */
internal fun parseObject(text: String): JsonObject? {
    val json =
        try {
            Json.parseToJsonElement(text)
        } catch (_: SerializationException) {
            return null
        }
    return ((json as? JsonArray)?.firstOrNull() ?: json) as? JsonObject
}

/** The message in a body like `{"error": {"message": ...}}`, as most providers send. */
internal fun errorObjectMessage(body: String): String? =
    (parseObject(body)?.get("error") as? JsonObject)?.string("message")

internal fun JsonObject.string(name: String): String? = (get(name) as? JsonPrimitive)?.contentOrNull

internal fun JsonObject.int(name: String): Int? = (get(name) as? JsonPrimitive)?.intOrNull
