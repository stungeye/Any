package com.stungeye.any.ui.sharedrepo

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stungeye.any.R
import com.stungeye.any.apps.GitHubFolder
import com.stungeye.any.apps.SavedRepo
import com.stungeye.any.ui.common.BackTopBar
import com.stungeye.any.ui.common.DeleteDialog
import com.stungeye.any.ui.common.FormField
import com.stungeye.any.ui.common.KeyField
import com.stungeye.any.ui.common.TypedKey
import com.stungeye.any.ui.theme.AnyTheme

@Composable
fun SharedRepoRoute(
    viewModel: SharedRepoViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    if (state == SharedRepoUiState.Done) LaunchedEffect(Unit) { onClose() }
    SharedRepoScreen(
        state = state,
        onBack = onClose,
        onUrlChange = viewModel::changeUrl,
        onTokenChange = viewModel::changeToken,
        onSave = viewModel::save,
        onAsk = viewModel::ask,
        onAnswerYes = viewModel::answerYes,
        onAnswerNo = viewModel::answerNo,
        modifier = modifier,
    )
}

@Composable
fun SharedRepoScreen(
    state: SharedRepoUiState,
    onBack: () -> Unit,
    onUrlChange: (String) -> Unit,
    onTokenChange: (TypedKey) -> Unit,
    onSave: () -> Unit,
    onAsk: (SharedRepoQuestion) -> Unit,
    onAnswerYes: () -> Unit,
    onAnswerNo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Settings would show the token as it was before the save, which goes on.
    BackHandler(enabled = state.isBusy) {}
    Scaffold(
        modifier = modifier,
        topBar = {
            BackTopBar(
                stringResource(R.string.shared_repo_title),
                onBack,
                backEnabled = !state.isBusy,
            )
        },
    ) { innerPadding ->
        when (state) {
            SharedRepoUiState.Loading,
            SharedRepoUiState.Done -> {}
            is SharedRepoUiState.Form -> {
                Column(
                    modifier =
                        Modifier.padding(innerPadding)
                            .consumeWindowInsets(innerPadding)
                            .imePadding()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    FormField(
                        value = state.url,
                        onValueChange = onUrlChange,
                        label = R.string.shared_repo_url,
                        error =
                            R.string.import_not_a_github_folder.takeIf { state.urlIsNotAFolder },
                        hint = R.string.shared_repo_url_hint,
                        enabled = !state.isBusy,
                        keyboardOptions =
                            KeyboardOptions(
                                autoCorrectEnabled = false,
                                keyboardType = KeyboardType.Uri,
                            ),
                    )
                    TokenFields(state, onTokenChange, onAsk)
                    FormButtons(state, onSave, onAsk)
                }
                state.asking?.let { question ->
                    DeleteDialog(
                        title = stringResource(question.title),
                        explanation = stringResource(question.explanation),
                        onYes = onAnswerYes,
                        onNo = onAnswerNo,
                        confirm = question.confirm,
                    )
                }
            }
        }
    }
}

@Composable
private fun TokenFields(
    form: SharedRepoUiState.Form,
    onTokenChange: (TypedKey) -> Unit,
    onAsk: (SharedRepoQuestion) -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasToken = form.saved.hasToken
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(if (hasToken) R.string.token_saved else R.string.shared_repo_token_hint)
        )
        KeyField(
            key = form.token,
            onKeyChange = onTokenChange,
            label = if (hasToken) R.string.shared_repo_new_token else R.string.shared_repo_token,
            error =
                when {
                    form.tokenIsBlank -> R.string.shared_repo_token_blank
                    form.tokenHasSpace -> R.string.shared_repo_token_has_space
                    else -> null
                },
            enabled = !form.isBusy,
        )
        if (hasToken) {
            TextButton(
                onClick = { onAsk(SharedRepoQuestion.DELETE_TOKEN) },
                enabled = !form.isBusy,
            ) {
                Text(stringResource(R.string.shared_repo_delete_token))
            }
        }
    }
}

@Composable
private fun FormButtons(
    form: SharedRepoUiState.Form,
    onSave: () -> Unit,
    onAsk: (SharedRepoQuestion) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        form.failure?.let { failure ->
            Text(
                text = stringResource(failure.message),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = MaterialTheme.colorScheme.error,
            )
        }
        Button(onClick = onSave, enabled = !form.isBusy, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.save))
        }
        if (form.saved.folder != null) {
            TextButton(
                onClick = { onAsk(SharedRepoQuestion.REMOVE_REPO) },
                enabled = !form.isBusy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.shared_repo_remove),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

private val SharedRepoFailure.message: Int
    @StringRes
    get() =
        when (this) {
            SharedRepoFailure.REPO_NOT_SAVED -> R.string.shared_repo_not_saved
            SharedRepoFailure.TOKEN_NOT_SAVED -> R.string.shared_repo_token_not_saved
            SharedRepoFailure.REPO_NOT_REMOVED -> R.string.shared_repo_not_removed
            SharedRepoFailure.TOKEN_NOT_DELETED -> R.string.shared_repo_token_not_deleted
        }

private val SharedRepoQuestion.title: Int
    @StringRes
    get() =
        when (this) {
            SharedRepoQuestion.REMOVE_REPO -> R.string.shared_repo_remove_question
            SharedRepoQuestion.DELETE_TOKEN -> R.string.shared_repo_delete_token_question
        }

private val SharedRepoQuestion.explanation: Int
    @StringRes
    get() =
        when (this) {
            SharedRepoQuestion.REMOVE_REPO -> R.string.shared_repo_remove_explanation
            SharedRepoQuestion.DELETE_TOKEN -> R.string.shared_repo_delete_token_explanation
        }

private val SharedRepoQuestion.confirm: Int
    @StringRes
    get() =
        when (this) {
            SharedRepoQuestion.REMOVE_REPO -> R.string.remove
            SharedRepoQuestion.DELETE_TOKEN -> R.string.delete
        }

@Preview(name = "Not set")
@Composable
private fun SharedRepoScreenNotSetPreview() {
    SharedRepoScreenPreview(SharedRepoUiState.Form())
}

@Preview(name = "Saved, failed")
@Preview(
    name = "Saved, dark",
    uiMode = Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL,
)
@Composable
private fun SharedRepoScreenSavedPreview() {
    val folder = GitHubFolder("owner", "repo", "main", listOf("apps"))
    SharedRepoScreenPreview(
        SharedRepoUiState.Form(
            saved = SavedRepo(folder, hasToken = true),
            url = folder.url,
            failure = SharedRepoFailure.REPO_NOT_SAVED,
        )
    )
}

@Preview(name = "Invalid")
@Composable
private fun SharedRepoScreenInvalidPreview() {
    SharedRepoScreenPreview(SharedRepoUiState.Form(urlIsNotAFolder = true, tokenHasSpace = true))
}

@Composable
private fun SharedRepoScreenPreview(state: SharedRepoUiState) {
    AnyTheme { SharedRepoScreen(state, {}, {}, {}, {}, {}, {}, {}) }
}
