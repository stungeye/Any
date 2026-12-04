package com.stungeye.any.runtime

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * An uncaught error or rejected promise in an app's page. [line] and [column] are in the app's
 * `app.html`, and null when the error has no place there. [stack] is the stack's frames, with
 * places in the page shown as `app.html:line:column`.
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
    val line = report.line?.let { appLine(it, report.firstLine) }
    return PageError(
        message = report.message,
        line = line,
        column = report.column.takeIf { line != null },
        stack = report.stack?.let { frames(it, report.message, report.firstLine) },
    )
}

/** Null for a line in Any's shell, before the app's fragment. */
private fun appLine(pageLine: Int, firstLine: Int) = (pageLine - firstLine + 1).takeIf { it > 0 }

/**
 * The stack without its first line when that only repeats the message, as V8's does, and with each
 * place in the page as a place in `app.html`.
 */
private fun frames(stack: String, message: String, firstLine: Int): String? {
    val lines = stack.lines().map { it.trim() }.filter { it.isNotEmpty() }
    val repeatsMessage = lines.firstOrNull()?.let { message.endsWith(it) } == true
    return (if (repeatsMessage) lines.drop(1) else lines)
        .joinToString("\n") { frame ->
            frame.replace(PAGE_PLACE) { place ->
                val (pageLine, column) = place.destructured
                appLine(pageLine.toInt(), firstLine)?.let { "app.html:$it:$column" } ?: place.value
            }
        }
        .ifEmpty { null }
}

/** A place in the app's page, such as `https://<id>.apps.any.stungeye.com/:12:5`. */
private val PAGE_PLACE = Regex("""https://\S+?/:(\d+):(\d+)""")

private val reportFormat = Json { ignoreUnknownKeys = true }

/** [line] is in the page. [firstLine] is the page line the app's fragment starts on. */
@Serializable
private class ErrorReport(
    val message: String,
    val line: Int? = null,
    val column: Int? = null,
    val stack: String? = null,
    val firstLine: Int = 1,
)
