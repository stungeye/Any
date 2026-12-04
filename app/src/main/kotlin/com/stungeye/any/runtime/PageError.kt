package com.stungeye.any.runtime

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * An uncaught error or rejected promise in an app's page. [line] and [column] are in the app's
 * `app.html`, and null when the error has no place there. [stack] is the chain of named calls that
 * led to it, one per line, or null if there are none.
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
        stack = report.stack?.let { frames(it, report.message) },
    )
}

/** Null for a line in Any's shell, before the app's fragment. */
private fun appLine(pageLine: Int, firstLine: Int) = (pageLine - firstLine + 1).takeIf { it > 0 }

/**
 * The chain of calls that led to the error: the stack's frames, without their places, which the
 * error's line already gives. Leaves out the first line when it only repeats the message, as V8's
 * does, and frames with no name, which hold only a place.
 */
private fun frames(stack: String, message: String): String? {
    val lines = stack.lines().map { it.trim() }.filter { it.isNotEmpty() }
    val repeatsMessage = lines.firstOrNull()?.let { message.endsWith(it) } == true
    return (if (repeatsMessage) lines.drop(1) else lines)
        .filterNot { UNNAMED_FRAME.matches(it) }
        .joinToString("\n") { it.replace(FRAME_PLACE, "") }
        .ifEmpty { null }
}

/** A place in the app's page, such as `https://<id>.apps.any.stungeye.com/:12:5`. */
private const val PAGE_PLACE = """https://\S+?/:\d+:\d+"""

private val FRAME_PLACE = Regex(""" \($PAGE_PLACE\)""")

private val UNNAMED_FRAME = Regex("""at $PAGE_PLACE""")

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
