package com.stungeye.any.runtime

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * An uncaught error or rejected promise in an app's page. [line] and [column] are in the app's
 * `app.html`, and null when the error has no place there.
 */
data class PageError(val message: String, val line: Int?, val column: Int?, val stack: String?)

/** Reads what the shell's error hook sends. Null if it is not a report the hook would send. */
fun parsePageError(json: String): PageError? {
    val report =
        try {
            reportFormat.decodeFromString<ErrorReport>(json)
        } catch (_: SerializationException) {
            return null
        } catch (_: IllegalArgumentException) {
            return null
        }
    val inApp = report.line != null && report.line > 0
    return PageError(
        message = report.message,
        line = report.line.takeIf { inApp },
        column = report.column.takeIf { inApp },
        stack = report.stack,
    )
}

private val reportFormat = Json { ignoreUnknownKeys = true }

@Serializable
private class ErrorReport(
    val message: String,
    val line: Int? = null,
    val column: Int? = null,
    val stack: String? = null,
)
