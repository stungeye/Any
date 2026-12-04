package com.stungeye.any.ui.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.stungeye.any.R
import com.stungeye.any.runtime.PageError
import com.stungeye.any.ui.theme.AnyTheme

/** Says the page hit errors. Details shows the first one. */
@Composable
fun ErrorBar(errors: PageErrors, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
    ) {
        Column(Modifier.padding(start = 16.dp, end = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    pluralStringResource(R.plurals.app_error_headline, errors.count, errors.count),
                    Modifier.weight(1f),
                )
                TextButton(
                    onClick = { expanded = !expanded },
                    colors =
                        ButtonDefaults.textButtonColors(contentColor = LocalContentColor.current),
                ) {
                    Text(
                        stringResource(
                            if (expanded) R.string.app_error_hide_details
                            else R.string.app_error_details
                        )
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        painterResource(R.drawable.ic_close),
                        stringResource(R.string.app_error_dismiss),
                    )
                }
            }
            if (expanded) {
                ErrorDetails(
                    errors.first,
                    Modifier.heightIn(max = 240.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(end = 12.dp, bottom = 12.dp),
                )
            }
        }
    }
}

@Composable
private fun ErrorDetails(error: PageError, modifier: Modifier = Modifier) {
    SelectionContainer(modifier) {
        Column {
            Text(error.message)
            if (error.line != null && error.column != null) {
                Text(
                    stringResource(R.string.app_error_place, error.line, error.column),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (error.stack != null) {
                Text(
                    error.stack,
                    Modifier.padding(top = 8.dp),
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Preview(name = "Error bar")
@Composable
private fun ErrorBarPreview() {
    val error = PageError("Uncaught TypeError: x is undefined", 12, 5, null)
    AnyTheme { ErrorBar(PageErrors(error, count = 2), {}) }
}
