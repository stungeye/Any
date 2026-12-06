package com.stungeye.any.generator

import com.stungeye.any.apps.AppManifest
import com.stungeye.any.apps.MAX_HTML_BYTES
import com.stungeye.any.apps.isWholePage

/** What the LLM's reply holds, once checked. */
sealed interface GeneratorReply {
    /** The files of a new app. */
    data class NewApp(val manifest: AppManifest, val spec: String, val html: String) : NewAppReply

    /**
     * A change to an app: its new [spec], the [edits] to its `app.html`, and its new [manifest] if
     * the name or description changed.
     */
    data class Change(val manifest: AppManifest?, val spec: String, val edits: List<Edit>) :
        ChangeReply

    data class Failed(val problem: ReplyProblem) : NewAppReply, ChangeReply
}

/** A reply that should hold a new app. */
sealed interface NewAppReply : GeneratorReply

/** A reply that should hold a change to an app. */
sealed interface ChangeReply : GeneratorReply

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
fun parseNewApp(reply: String): NewAppReply {
    val json = block(reply, "app-json")
    val spec = block(reply, "spec-md")
    val html = block(reply, "app-html")
    if (json == null || spec == null || html == null) return failed(ReplyProblem.MISSING_PART)
    val manifest = AppManifest.parse(json) ?: return failed(ReplyProblem.BAD_APP_JSON)
    return htmlProblem(html)?.let(::failed) ?: GeneratorReply.NewApp(manifest, spec, html)
}

/**
 * Reads a change's `<spec-md>` block, each `<edit>` in order, and `<app-json>` if there is one, as
 * [parseNewApp] reads blocks. A `<find>` or `<replace>` is trimmed, and its code fence taken off. A
 * change needs at least one edit.
 */
fun parseChange(reply: String): ChangeReply {
    val spec = block(reply, "spec-md") ?: return failed(ReplyProblem.MISSING_PART)
    // No edits is most likely a whole new app.html, which a change must not send.
    val edits = edits(reply)?.ifEmpty { null } ?: return failed(ReplyProblem.MISSING_PART)
    val json = block(reply, "app-json")
    val manifest = json?.let { AppManifest.parse(it) ?: return failed(ReplyProblem.BAD_APP_JSON) }
    return GeneratorReply.Change(manifest, spec, edits)
}

/** Why [html] cannot be an app's `app.html`, or null if it can. */
fun htmlProblem(html: String): ReplyProblem? =
    when {
        html.toByteArray().size > MAX_HTML_BYTES -> ReplyProblem.HTML_TOO_BIG
        isWholePage(html) -> ReplyProblem.WHOLE_PAGE
        else -> null
    }

private fun failed(problem: ReplyProblem) = GeneratorReply.Failed(problem)

/**
 * The contents of the block `<tag>…</tag>` in [reply], trimmed, or null if there is none or it is
 * blank. The block ends at the first `</tag>`, and starts at the last `<tag>` before it, so text
 * before the blocks that names a tag is not taken for it.
 */
private fun block(reply: String, tag: String): String? = contents(reply, tag)?.ifBlank { null }

/** Like [block], but a blank block reads as empty. */
private fun contents(text: String, tag: String): String? {
    val end = text.indexOf("</$tag>").takeIf { it >= 0 } ?: return null
    val start = text.lastIndexOf("<$tag>", end).takeIf { it >= 0 } ?: return null
    val contents = text.substring(start + "<$tag>".length, end).trim()
    return FENCED.matchEntire(contents)?.groupValues?.get(1)?.trim() ?: contents
}

/**
 * Each `<edit>` in [reply], in order, or null if one is not closed or lacks its `<find>` or
 * `<replace>`. Each edit starts at the last `<edit>` before its `</edit>`, as a block does.
 */
private fun edits(reply: String): List<Edit>? {
    val edits = mutableListOf<Edit>()
    var from = 0
    while (true) {
        val end = reply.indexOf(EDIT_CLOSE, from).takeIf { it >= 0 } ?: break
        val start = reply.lastIndexOf(EDIT_OPEN, end).takeIf { it >= from } ?: return null
        val edit = reply.substring(start + EDIT_OPEN.length, end)
        val find = contents(edit, "find") ?: return null
        val replace = contents(edit, "replace") ?: return null
        edits += Edit(find, replace)
        from = end + EDIT_CLOSE.length
    }
    // An edit opened after the last one closed was cut off.
    return edits.takeIf { reply.indexOf(EDIT_OPEN, from) < 0 }
}

private const val EDIT_OPEN = "<edit>"
private const val EDIT_CLOSE = "</edit>"

/** A code fence round the whole of a block's contents, such as ```` ```html ````. */
private val FENCED = Regex("```[^\\n]*\\n(.*?)\\n?```", RegexOption.DOT_MATCHES_ALL)
