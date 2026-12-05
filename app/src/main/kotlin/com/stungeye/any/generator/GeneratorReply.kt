package com.stungeye.any.generator

import com.stungeye.any.apps.AppManifest
import com.stungeye.any.apps.MAX_HTML_BYTES
import com.stungeye.any.apps.isWholePage

/** What the LLM's reply holds, once checked. */
sealed interface GeneratorReply {
    /** The files of a new app. */
    data class NewApp(val manifest: AppManifest, val spec: String, val html: String) :
        GeneratorReply

    data class Failed(val problem: ReplyProblem) : GeneratorReply
}

enum class ReplyProblem {
    /** A block is missing or not closed. */
    MISSING_PART,
    /** `app.json` does not parse, or has no name. */
    BAD_APP_JSON,
    /** `app.html` is a whole page, not a body fragment. */
    WHOLE_PAGE,
    HTML_TOO_BIG,
}

/**
 * Reads a new app's `<app-json>`, `<spec-md>`, and `<app-html>` blocks from [reply], and checks
 * them. Text round the blocks is ignored, and so is a code fence round a block's contents.
 */
fun parseNewApp(reply: String): GeneratorReply {
    val json = block(reply, "app-json")
    val spec = block(reply, "spec-md")
    val html = block(reply, "app-html")
    if (json == null || spec == null || html == null) return failed(ReplyProblem.MISSING_PART)
    val manifest = AppManifest.parse(json) ?: return failed(ReplyProblem.BAD_APP_JSON)
    return when {
        html.toByteArray().size > MAX_HTML_BYTES -> failed(ReplyProblem.HTML_TOO_BIG)
        isWholePage(html) -> failed(ReplyProblem.WHOLE_PAGE)
        else -> GeneratorReply.NewApp(manifest, spec, html)
    }
}

private fun failed(problem: ReplyProblem) = GeneratorReply.Failed(problem)

/**
 * The contents of the block `<tag>…</tag>` in [reply], trimmed, or null if there is none or it is
 * blank. The block ends at the first `</tag>`, and starts at the last `<tag>` before it, so text
 * before the blocks that names a tag is not taken for it.
 */
private fun block(reply: String, tag: String): String? {
    val end = reply.indexOf("</$tag>").takeIf { it >= 0 } ?: return null
    val start = reply.lastIndexOf("<$tag>", end).takeIf { it >= 0 } ?: return null
    val contents = reply.substring(start + "<$tag>".length, end).trim()
    val unfenced = FENCED.matchEntire(contents)?.groupValues?.get(1)?.trim() ?: contents
    return unfenced.ifBlank { null }
}

/** A code fence round the whole of a block's contents, such as ```` ```html ````. */
private val FENCED = Regex("```[^\\n]*\\n(.*?)\\n?```", RegexOption.DOT_MATCHES_ALL)
