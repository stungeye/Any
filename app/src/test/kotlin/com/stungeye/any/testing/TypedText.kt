package com.stungeye.any.testing

import androidx.compose.runtime.State
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher

/** Not every collection in saved state has a toString that shows what is in it. */
fun Any?.spelledOut(): String =
    when (this) {
        is Map<*, *> -> entries.joinToString { it.key.spelledOut() + it.value.spelledOut() }
        is Iterable<*> -> joinToString { it.spelledOut() }
        is Array<*> -> joinToString { it.spelledOut() }
        is State<*> -> value.spelledOut()
        else -> toString()
    }

/** A key field shows only dots, so a test can check how many. */
fun showsCharacters(count: Int) =
    SemanticsMatcher("shows $count characters") {
        it.config[SemanticsProperties.EditableText].length == count
    }
