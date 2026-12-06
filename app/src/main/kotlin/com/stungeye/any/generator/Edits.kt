package com.stungeye.any.generator

/** One search/replace edit to `app.html`: [find] must match exactly once. */
data class Edit(val find: String, val replace: String)

sealed interface EditsResult {
    data class Applied(val html: String) : EditsResult

    /** Nothing was changed. */
    data class Failed(val failures: List<FailedEdit>) : EditsResult
}

/** Edit [number], counted from 1, whose [find] matched [matches] times instead of once. */
data class FailedEdit(val number: Int, val find: String, val matches: Int)

/**
 * Applies [edits] to [html] in order, each to the text the ones before it left, all or none. An
 * edit that fails is skipped, so the rest are still checked and every failure is named.
 */
fun applyEdits(html: String, edits: List<Edit>): EditsResult {
    var text = html
    val failures = mutableListOf<FailedEdit>()
    edits.forEachIndexed { index, edit ->
        val matches = countMatches(text, edit.find)
        if (matches == 1) {
            text = text.replace(edit.find, edit.replace)
        } else {
            failures += FailedEdit(index + 1, edit.find, matches)
        }
    }
    return if (failures.isEmpty()) EditsResult.Applied(text) else EditsResult.Failed(failures)
}

/**
 * Counts overlapping matches too, since an edit there would be just as unclear. An empty [find]
 * matches at every place.
 */
private fun countMatches(text: String, find: String): Int {
    if (find.isEmpty()) return text.length + 1
    var count = 0
    var from = text.indexOf(find)
    while (from >= 0) {
        count++
        from = text.indexOf(find, from + 1)
    }
    return count
}
