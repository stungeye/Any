package com.stungeye.any.ui.model

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.stungeye.any.R
import com.stungeye.llm.LlmError
import com.stungeye.llm.StopReason

/** Test and Stop for a saved model, then the reply and how it ended. */
@Composable
fun TestSection(
    form: ModelUiState.Form,
    onTest: () -> Unit,
    onStopTest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (form.hasUnsavedChanges) {
            Text(
                text = stringResource(R.string.model_test_unsaved),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        val test = form.test
        if (test?.isRunning == true) {
            OutlinedButton(onClick = onStopTest, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.model_test_stop))
            }
        } else {
            OutlinedButton(
                onClick = onTest,
                enabled = form.canTest,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.model_test))
            }
        }
        if (test == null) return@Column
        if (test.reply.isNotEmpty()) Text(test.reply)
        test.end?.let { end ->
            // Announced once, when the reply ends, rather than at each streamed word.
            Column(
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                EndText(end)
            }
        }
    }
}

@Composable
private fun EndText(end: TestEnd) {
    when (end) {
        is TestEnd.Finished -> Text(finishedText(end), style = MaterialTheme.typography.bodySmall)
        TestEnd.Stopped ->
            Text(
                stringResource(R.string.model_test_stopped),
                style = MaterialTheme.typography.bodySmall,
            )
        is TestEnd.Failed -> {
            Text(stringResource(end.error.message), color = MaterialTheme.colorScheme.error)
            end.providerMessage?.let {
                Text(
                    text = stringResource(R.string.model_test_provider_says, it),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun finishedText(end: TestEnd.Finished): String {
    if (end.stopReason == StopReason.CONTENT_FILTER) {
        return stringResource(R.string.model_test_filtered)
    }
    val input = end.inputTokens
    val output = end.outputTokens
    return if (input != null && output != null) {
        stringResource(R.string.model_test_done_tokens, input, output)
    } else {
        stringResource(R.string.model_test_done)
    }
}

private val LlmError.message: Int
    @StringRes
    get() =
        when (this) {
            LlmError.NO_KEY -> R.string.llm_error_no_key
            LlmError.BAD_KEY -> R.string.llm_error_bad_key
            LlmError.RATE_LIMIT -> R.string.llm_error_rate_limit
            LlmError.OFFLINE -> R.string.llm_error_offline
            LlmError.TIMEOUT -> R.string.llm_error_timeout
            LlmError.REJECTED -> R.string.llm_error_rejected
            LlmError.OUT_OF_TOKENS -> R.string.llm_error_out_of_tokens
            LlmError.OTHER -> R.string.llm_error_other
        }
