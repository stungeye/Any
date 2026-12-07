package com.stungeye.any.ui.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.stungeye.any.R
import com.stungeye.any.runtime.PageError
import com.stungeye.any.ui.theme.AnyTheme

/**
 * Says the page hit errors, as a card that floats over the page. Details shows the first one: its
 * message, its line in `app.html`, and the named functions that led to it. [onFix] asks the LLM to
 * fix the errors kept.
 */
@Composable
fun ErrorBar(
    errors: PageErrors,
    onDismiss: () -> Unit,
    onFix: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shadowElevation = 6.dp,
    ) {
        Column(Modifier.padding(start = 16.dp, top = 4.dp, end = 4.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_error), contentDescription = null)
                Text(
                    pluralStringResource(R.plurals.app_error_headline, errors.count, errors.count),
                    Modifier.weight(1f).padding(start = 12.dp),
                    style = MaterialTheme.typography.bodyLarge,
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        painterResource(R.drawable.ic_close),
                        stringResource(R.string.app_error_dismiss),
                    )
                }
            }
            if (expanded) {
                HorizontalDivider(
                    Modifier.padding(top = 4.dp, end = 12.dp),
                    color = LocalContentColor.current.copy(alpha = 0.2f),
                )
                ErrorDetails(
                    errors.first,
                    Modifier.heightIn(max = 280.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(top = 12.dp, end = 12.dp, bottom = 12.dp),
                )
            }
            Row(Modifier.align(Alignment.End)) {
                val colors =
                    ButtonDefaults.textButtonColors(contentColor = LocalContentColor.current)
                if (!expanded) {
                    TextButton(onClick = { expanded = true }, colors = colors) {
                        Text(stringResource(R.string.app_error_details))
                    }
                }
                TextButton(onClick = onFix, colors = colors) {
                    Text(stringResource(R.string.app_error_fix))
                }
            }
        }
    }
}

@Composable
private fun ErrorDetails(error: PageError, modifier: Modifier = Modifier) {
    SelectionContainer(modifier) {
        Column {
            Text(
                error.message,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
            if (error.line != null && error.column != null) {
                Text(
                    stringResource(R.string.app_error_place, error.line, error.column),
                    Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            if (error.stack != null) {
                Text(
                    error.stack,
                    Modifier.padding(top = 12.dp)
                        .fillMaxWidth()
                        .background(
                            LocalContentColor.current.copy(alpha = 0.08f),
                            MaterialTheme.shapes.small,
                        )
                        .padding(12.dp),
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Preview(name = "Error bar", widthDp = 380)
@Composable
private fun ErrorBarPreview() {
    val error =
        PageError(
            "Uncaught TypeError: Cannot read properties of null (reading 'boom')",
            10,
            58,
            "at document.getElementById.onclick",
        )
    AnyTheme { ErrorBar(PageErrors(listOf(error, error), count = 2), {}, {}) }
}
