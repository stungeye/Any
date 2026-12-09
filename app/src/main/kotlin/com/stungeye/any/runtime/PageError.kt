package com.stungeye.any.runtime

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * An uncaught error or rejected promise in an app's page. [line] and [column] are in the app's
 * `app.html`, and null when the error has no place there: either it is in Any's shell ([inShell]),
 * or it has no place at all, as a rejected promise has none. [stack] is the chain of named calls
 * that led to it, one per line, or null if there are none. [fullStack] is every frame, with each
 * place given as a line and column in `app.html`, or as in Any's shell, for the LLM to fix it.
 * Serializable, so Fix can carry it to the change screen.
 */
@Serializable
data class PageError(
    val message: String,
    val line: Int?,
    val column: Int?,
    val stack: String?,
    val fullStack: String? = null,
    val inShell: Boolean = false,
)

/**
 * Reads what the shell's error hook sends. Null if it is not a report the hook would send. A very
 * long message or stack is cut short.
 */
fun parsePageError(json: String): PageError? {
    val report =
        try {
            reportFormat.decodeFromString<ErrorReport>(json)
        } catch (_: SerializationException) {
            return null
        } catch (_: IllegalArgumentException) {
            return null
        }
    // A browser sends line 0 for an error with no place, such as "Script error.".
    val pageLine = report.line?.takeIf { it > 0 }
    val line = pageLine?.let { appLine(it, report.firstLine) }
    val frames = report.stack?.let { frames(it.take(MAX_TEXT), report.message) }.orEmpty()
    return PageError(
        message = report.message.take(MAX_TEXT),
        line = line,
        column = report.column.takeIf { line != null },
        stack = namedCalls(frames),
        fullStack =
            frames.joinToString("\n") { withAppPlaces(it, report.firstLine) }.ifEmpty { null },
        inShell = pageLine != null && line == null,
    )
}

/** Null for a line in Any's shell, before the app's fragment. */
private fun appLine(pageLine: Int, firstLine: Int) = (pageLine - firstLine + 1).takeIf { it > 0 }

/** The stack's frames. Leaves out the first line when it only repeats the message, as V8's does. */
private fun frames(stack: String, message: String): List<String> {
    val lines = stack.lines().map { it.trim() }.filter { it.isNotEmpty() }
    val repeatsMessage = lines.firstOrNull()?.let { message.endsWith(it) } == true
    return if (repeatsMessage) lines.drop(1) else lines
}

/**
 * The chain of calls that led to the error: the [frames] without their places, which the error's
 * line already gives. Leaves out frames with no name, which hold only a place.
 */
private fun namedCalls(frames: List<String>): String? =
    frames
        .filterNot { UNNAMED_FRAME.matches(it) }
        .joinToString("\n") { it.replace(FRAME_PLACE, "") }
        .ifEmpty { null }

/** [frame] with each place in the page given in `app.html`, or as in Any's shell. */
private fun withAppPlaces(frame: String, firstLine: Int): String =
    PLACE.replace(frame) { place ->
        val (pageLine, column) = place.destructured
        val line = pageLine.toIntOrNull() ?: return@replace place.value
        appLine(line, firstLine)?.let { "app.html:$it:$column" } ?: "Any's shell"
    }

/** A place in the app's page, such as `https://<id>.apps.any.stungeye.com/:12:5`. */
private const val PAGE_PLACE = """https://\S+?/:(\d+):(\d+)"""

private val PLACE = Regex(PAGE_PLACE)

private val FRAME_PLACE = Regex(""" \($PAGE_PLACE\)""")

private val UNNAMED_FRAME = Regex("""at $PAGE_PLACE""")

/** The most characters kept of an error's message, and of its stack. */
private const val MAX_TEXT = 2_000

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
