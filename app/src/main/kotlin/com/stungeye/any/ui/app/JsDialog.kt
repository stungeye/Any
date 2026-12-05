package com.stungeye.any.ui.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.stungeye.any.R
import com.stungeye.any.runtime.PageDialog
import com.stungeye.any.ui.theme.AnyTheme

/**
 * An `alert`, `confirm`, or `prompt` from the page, titled with [appName] so the page cannot pose
 * as Any. [onAnswer] gets the text for OK (empty unless a prompt), or null for Cancel.
 */
@Composable
fun JsDialog(
    dialog: PageDialog,
    appName: String,
    onAnswer: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var text by
        rememberSaveable(dialog) {
            mutableStateOf((dialog as? PageDialog.Prompt)?.defaultValue.orEmpty())
        }
    AlertDialog(
        onDismissRequest = { onAnswer(null) },
        confirmButton = {
            TextButton(onClick = { onAnswer(text) }) { Text(stringResource(R.string.ok)) }
        },
        dismissButton =
            if (dialog is PageDialog.Alert) {
                null
            } else {
                {
                    TextButton(onClick = { onAnswer(null) }) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            },
        title = { Text(stringResource(R.string.page_dialog_title, appName)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(dialog.message)
                if (dialog is PageDialog.Prompt) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                    )
                }
            }
        },
        modifier = modifier,
    )
}

@Preview(name = "Prompt")
@Composable
private fun JsDialogPromptPreview() {
    AnyTheme {
        JsDialog(PageDialog.Prompt("What should this list be called?", "Groceries"), "To-do", {})
    }
}
