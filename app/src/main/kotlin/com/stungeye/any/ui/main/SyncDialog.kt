package com.stungeye.any.ui.main

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.stungeye.any.R
import com.stungeye.any.apps.FailedApp
import com.stungeye.any.apps.ImportProblem
import com.stungeye.any.apps.SyncProblem
import com.stungeye.any.apps.SyncResult
import com.stungeye.any.ui.theme.AnyTheme

/** [onClose] also stops a sync that is still running. Back does the same. */
@Composable
fun SyncDialog(sync: SyncState, onClose: () -> Unit, modifier: Modifier = Modifier) {
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(onClick = onClose) {
                Text(stringResource(if (sync is SyncState.Done) R.string.ok else R.string.cancel))
            }
        },
        modifier = modifier,
        // So a second tap on the Sync button does not stop the sync.
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(stringResource(R.string.main_sync)) },
        text = {
            when (sync) {
                SyncState.Running -> {
                    val syncing = stringResource(R.string.sync_running)
                    LinearProgressIndicator(
                        Modifier.fillMaxWidth().semantics { contentDescription = syncing }
                    )
                }
                is SyncState.Done -> ResultText(sync.result)
            }
        },
    )
}

@Composable
private fun ResultText(result: SyncResult, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        result.stopped?.let {
            Text(stringResource(syncProblemText(it)), color = MaterialTheme.colorScheme.error)
        }
        if (result.isUpToDate) Text(stringResource(R.string.sync_up_to_date))
        Group(R.string.sync_installed, result.installed)
        Group(R.string.sync_updated, result.updated)
        Group(R.string.sync_skipped, result.skipped, R.string.sync_skipped_explanation)
        Group(R.string.sync_failed, result.failed.map { failedText(it) })
        if (result.gone > 0) {
            Text(pluralStringResource(R.plurals.sync_gone, result.gone, result.gone))
        }
    }
}

/** A heading with one line for each app, or nothing if there are none. */
@Composable
private fun Group(
    @StringRes heading: Int,
    apps: List<String>,
    @StringRes explanation: Int? = null,
) {
    if (apps.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(heading),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleSmall,
        )
        apps.forEach { Text(it) }
        if (explanation != null) {
            Text(stringResource(explanation), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun failedText(app: FailedApp): String {
    val reason =
        when (app.problem) {
            // The folder was found by its app.json.
            ImportProblem.NOT_FOUND -> R.string.sync_html_missing
            else -> importProblemText(app.problem)
        }
    return stringResource(R.string.sync_failed_app, app.name, stringResource(reason))
}

@StringRes
private fun syncProblemText(problem: SyncProblem): Int =
    when (problem) {
        SyncProblem.NO_REPO -> R.string.sync_no_repo
        SyncProblem.TOKEN_REFUSED -> R.string.sync_token_refused
        SyncProblem.NOT_FOUND -> R.string.sync_not_found
        SyncProblem.NO_APPS -> R.string.sync_no_apps
        SyncProblem.TOO_MANY_FILES -> R.string.sync_too_many_files
        SyncProblem.OFFLINE -> R.string.import_offline
        SyncProblem.GITHUB_ERROR -> R.string.sync_github_error
    }

@Preview(name = "Syncing")
@Composable
private fun SyncDialogRunningPreview() {
    AnyTheme { SyncDialog(SyncState.Running, {}) }
}

@Preview(name = "Up to date")
@Composable
private fun SyncDialogUpToDatePreview() {
    AnyTheme { SyncDialog(SyncState.Done(SyncResult()), {}) }
}

@Preview(name = "Synced")
@Composable
private fun SyncDialogResultPreview() {
    val result =
        SyncResult(
            installed = listOf("Timer"),
            updated = listOf("Tally", "Weather"),
            skipped = listOf("To-do"),
            failed = listOf(FailedApp("tools/broken", ImportProblem.BAD_MANIFEST)),
            gone = 1,
        )
    AnyTheme { SyncDialog(SyncState.Done(result), {}) }
}

@Preview(name = "Stopped")
@Composable
private fun SyncDialogStoppedPreview() {
    val result = SyncResult(stopped = SyncProblem.TOKEN_REFUSED)
    AnyTheme { SyncDialog(SyncState.Done(result), {}) }
}
