package com.stungeye.any.ui.common

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.stungeye.any.R

@Composable
fun FormField(
    value: String,
    onValueChange: (String) -> Unit,
    @StringRes label: Int,
    @StringRes error: Int?,
    enabled: Boolean,
    keyboardOptions: KeyboardOptions,
    modifier: Modifier = Modifier,
    @StringRes hint: Int? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        label = { Text(stringResource(label)) },
        supportingText = (error ?: hint)?.let { { Text(stringResource(it)) } },
        isError = error != null,
        keyboardOptions = keyboardOptions,
        singleLine = true,
    )
}

/** Radio buttons, one row for each choice. */
@Composable
fun <T> ChoiceList(
    choices: List<T>,
    picked: T,
    label: @Composable (T) -> String,
    onPick: (T) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.selectableGroup()) {
        choices.forEach { choice ->
            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .selectable(
                            selected = choice == picked,
                            enabled = enabled,
                            role = Role.RadioButton,
                            onClick = { onPick(choice) },
                        )
                        .heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = choice == picked, onClick = null, enabled = enabled)
                Text(label(choice))
            }
        }
    }
}

@Composable
fun DeleteDialog(
    title: String,
    explanation: String,
    onYes: () -> Unit,
    onNo: () -> Unit,
    modifier: Modifier = Modifier,
    @StringRes confirm: Int = R.string.delete,
) {
    AlertDialog(
        onDismissRequest = onNo,
        confirmButton = {
            TextButton(onClick = onYes) { Text(stringResource(confirm)) }
        },
        modifier = modifier,
        dismissButton = {
            TextButton(onClick = onNo) { Text(stringResource(R.string.cancel)) }
        },
        title = { Text(title) },
        text = { Text(explanation) },
    )
}
