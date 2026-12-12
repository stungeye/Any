package com.stungeye.any.ui.common

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.editableText
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import kotlinx.coroutines.flow.drop

/** A key as typed so far. Its toString leaves the key out. */
@JvmInline
value class TypedKey(val value: String) {
    /** Something was typed, but only spaces. */
    val isBlank: Boolean
        get() = value.isNotEmpty() && value.isBlank()

    /** A space or line break inside it, which no key has. Those at its ends are trimmed. */
    val hasSpace: Boolean
        get() = value.trim().any { it.isWhitespace() }

    override fun toString(): String = "TypedKey(hidden)"
}

/** Shows what is typed as dots, with no way to see it, and keeps it out of saved state. */
@Composable
fun KeyField(
    key: TypedKey,
    onKeyChange: (TypedKey) -> Unit,
    @StringRes label: Int,
    @StringRes error: Int?,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    // Core rule: rememberTextFieldState would put the typed key in saved state.
    val fieldState = remember { TextFieldState(key.value) }
    val currentOnKeyChange by rememberUpdatedState(onKeyChange)
    LaunchedEffect(fieldState) {
        snapshotFlow { fieldState.text.toString() }
            .drop(1) // The text it started with.
            .collect { currentOnKeyChange(TypedKey(it)) }
    }
    OutlinedSecureTextField(
        state = fieldState,
        modifier =
            modifier.fillMaxWidth().semantics {
                // Compose would give accessibility services the key itself. A classic
                // password field gives them dots.
                editableText = AnnotatedString("•".repeat(fieldState.text.length))
            },
        enabled = enabled,
        label = { Text(stringResource(label)) },
        supportingText = error?.let { { Text(stringResource(it)) } },
        isError = error != null,
        // At once, because rotation or Save may come right after the last edit.
        inputTransformation = { onKeyChange(TypedKey(asCharSequence().toString())) },
        textObfuscationMode = TextObfuscationMode.Hidden,
    )
}
