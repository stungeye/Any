package com.stungeye.any.ui.main

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.stungeye.any.R
import com.stungeye.any.apps.ImportProblem
import com.stungeye.any.ui.common.FormField

@Composable
fun ImportDialog(
    form: ImportForm,
    onImport: (String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var url by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onCancel,
        confirmButton = {
            TextButton(
                onClick = { onImport(url) },
                enabled = !form.inProgress && url.isNotBlank(),
            ) {
                Text(stringResource(R.string.main_import_button))
            }
        },
        modifier = modifier,
        dismissButton = {
            TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
        },
        title = { Text(stringResource(R.string.main_import)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(stringResource(R.string.main_import_explanation))
                FormField(
                    value = url,
                    onValueChange = { url = it },
                    label = R.string.main_import_url,
                    error = form.problem?.let(::importProblemText),
                    enabled = !form.inProgress,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                if (form.inProgress) {
                    val importing = stringResource(R.string.main_importing)
                    LinearProgressIndicator(
                        Modifier.fillMaxWidth().semantics { contentDescription = importing }
                    )
                }
            }
        },
    )
}

@StringRes
internal fun importProblemText(problem: ImportProblem): Int =
    when (problem) {
        ImportProblem.NOT_A_GITHUB_FOLDER -> R.string.import_not_a_github_folder
        ImportProblem.NOT_FOUND -> R.string.import_not_found
        ImportProblem.OFFLINE -> R.string.import_offline
        ImportProblem.GITHUB_ERROR -> R.string.import_github_error
        ImportProblem.HTML_TOO_BIG -> R.string.import_html_too_big
        ImportProblem.SPEC_TOO_BIG -> R.string.import_spec_too_big
        ImportProblem.BAD_MANIFEST -> R.string.import_bad_manifest
        ImportProblem.WHOLE_PAGE -> R.string.import_whole_page
        ImportProblem.NOT_SAVED -> R.string.import_not_saved
    }
