package com.stungeye.any.ui.model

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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stungeye.any.R
import com.stungeye.any.ui.common.BackTopBar
import com.stungeye.any.ui.common.ChoiceList
import com.stungeye.any.ui.common.DeleteDialog
import com.stungeye.any.ui.common.FormField
import com.stungeye.any.ui.theme.AnyTheme
import com.stungeye.llm.Effort
import com.stungeye.llm.LlmError
import com.stungeye.llm.Provider
import com.stungeye.llm.ProviderId
import com.stungeye.llm.ProviderType
import com.stungeye.llm.SavedModel
import com.stungeye.llm.SavedModelId
import com.stungeye.llm.SavedModelProblem
import com.stungeye.llm.StopReason

@Composable
fun ModelRoute(viewModel: ModelViewModel, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    if (state == ModelUiState.Done) LaunchedEffect(Unit) { onClose() }
    ModelScreen(
        state = state,
        onBack = onClose,
        onNameChange = viewModel::changeName,
        onProviderChange = viewModel::changeProvider,
        onProviderModelIdChange = viewModel::changeProviderModelId,
        onEffortChange = viewModel::changeEffort,
        onTokenLimitChange = viewModel::changeTokenLimit,
        onSave = viewModel::save,
        onAskToDelete = viewModel::askToDelete,
        onAnswerYes = viewModel::answerYes,
        onAnswerNo = viewModel::answerNo,
        onTest = viewModel::test,
        onStopTest = viewModel::stopTest,
        modifier = modifier,
    )
}

@Composable
fun ModelScreen(
    state: ModelUiState,
    onBack: () -> Unit,
    onNameChange: (String) -> Unit,
    onProviderChange: (ProviderId) -> Unit,
    onProviderModelIdChange: (String) -> Unit,
    onEffortChange: (Effort) -> Unit,
    onTokenLimitChange: (String) -> Unit,
    onSave: () -> Unit,
    onAskToDelete: () -> Unit,
    onAnswerYes: () -> Unit,
    onAnswerNo: () -> Unit,
    onTest: () -> Unit,
    onStopTest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Leaving would not stop the save, but Settings could show the model as it was before.
    BackHandler(enabled = state.isBusy) {}
    Scaffold(
        modifier = modifier,
        topBar = { BackTopBar(stringResource(state.title), onBack, backEnabled = !state.isBusy) },
    ) { innerPadding ->
        val bodyModifier =
            Modifier.padding(innerPadding).consumeWindowInsets(innerPadding).imePadding()
        when (state) {
            ModelUiState.Loading,
            ModelUiState.Done -> {}
            ModelUiState.LoadFailed ->
                Text(
                    text = stringResource(R.string.settings_load_failed),
                    modifier = bodyModifier.padding(16.dp),
                )
            is ModelUiState.Form -> {
                Column(
                    modifier = bodyModifier.verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    NameAndProvider(state, onNameChange, onProviderChange)
                    ModelSettings(
                        state,
                        onProviderModelIdChange,
                        onEffortChange,
                        onTokenLimitChange,
                    )
                    FormButtons(state, onSave, onAskToDelete)
                    if (state.saved != null) TestSection(state, onTest, onStopTest)
                }
                if (state.askingToDelete) {
                    DeleteDialog(
                        title =
                            stringResource(
                                R.string.model_delete_question,
                                state.saved?.name.orEmpty(),
                            ),
                        explanation = stringResource(R.string.model_delete_explanation),
                        onYes = onAnswerYes,
                        onNo = onAnswerNo,
                    )
                }
            }
        }
    }
}

@Composable
private fun NameAndProvider(
    form: ModelUiState.Form,
    onNameChange: (String) -> Unit,
    onProviderChange: (ProviderId) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        FormField(
            value = form.name,
            onValueChange = onNameChange,
            label = R.string.model_name,
            error =
                R.string.model_name_empty.takeIf { SavedModelProblem.NAME_EMPTY in form.problems },
            enabled = !form.isBusy,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        SectionTitle(R.string.model_provider)
        if (form.saved == null) {
            ChoiceList(
                choices = form.providers,
                picked = form.provider,
                label = { it.name },
                onPick = { onProviderChange(it.id) },
                enabled = !form.isBusy,
            )
        } else {
            Text(form.provider.name)
        }
    }
}

@Composable
private fun ModelSettings(
    form: ModelUiState.Form,
    onProviderModelIdChange: (String) -> Unit,
    onEffortChange: (Effort) -> Unit,
    onTokenLimitChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        FormField(
            value = form.providerModelId,
            onValueChange = onProviderModelIdChange,
            label = R.string.model_provider_model_id,
            error =
                R.string.model_provider_model_id_empty.takeIf {
                    SavedModelProblem.PROVIDER_MODEL_ID_EMPTY in form.problems
                },
            hint = R.string.model_provider_model_id_hint,
            enabled = !form.isBusy,
            keyboardOptions =
                KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii),
        )
        SectionTitle(R.string.model_effort)
        ChoiceList(
            choices = form.effortChoices,
            picked = form.effort,
            label = { stringResource(it.label) },
            onPick = onEffortChange,
            enabled = !form.isBusy,
        )
        FormField(
            value = form.tokenLimit,
            onValueChange = onTokenLimitChange,
            label = R.string.model_token_limit,
            error =
                R.string.model_token_limit_not_positive.takeIf {
                    SavedModelProblem.TOKEN_LIMIT_NOT_POSITIVE in form.problems
                },
            hint = R.string.model_token_limit_hint,
            enabled = !form.isBusy,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
    }
}

@Composable
private fun SectionTitle(@StringRes text: Int, modifier: Modifier = Modifier) {
    Text(
        text = stringResource(text),
        modifier = modifier,
        style = MaterialTheme.typography.titleSmall,
    )
}

@Composable
private fun FormButtons(
    form: ModelUiState.Form,
    onSave: () -> Unit,
    onAskToDelete: () -> Unit,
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
        if (form.saved != null) {
            TextButton(
                onClick = onAskToDelete,
                enabled = !form.isBusy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.model_delete),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

private val ModelUiState.title: Int
    @StringRes
    get() =
        when (this) {
            is ModelUiState.Form -> if (saved == null) R.string.model_add else R.string.model_edit
            ModelUiState.Loading,
            ModelUiState.LoadFailed,
            ModelUiState.Done -> R.string.model_title
        }

private val ModelFailure.message: Int
    @StringRes
    get() =
        when (this) {
            ModelFailure.NOT_SAVED -> R.string.model_not_saved
            ModelFailure.NOT_DELETED -> R.string.model_not_deleted
        }

private val previewGemini =
    Provider(ProviderId("1"), "Gemini", ProviderType.OPENAI_COMPATIBLE, "https://example.com/v1")
private val previewClaude =
    Provider(ProviderId("2"), "Claude", ProviderType.CLAUDE, "https://api.anthropic.com/v1")

@Preview(name = "Add")
@Composable
private fun ModelScreenAddPreview() {
    ModelScreenPreview(
        ModelUiState.Form(
            providers = listOf(previewGemini, previewClaude),
            provider = previewGemini,
        )
    )
}

@Preview(name = "Edit, failed")
@Preview(
    name = "Edit, dark",
    uiMode = Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL,
)
@Composable
private fun ModelScreenEditPreview() {
    val model =
        SavedModel(SavedModelId("m1"), previewClaude.id, "claude-opus", "Deep", Effort.MAX, 32_000)
    ModelScreenPreview(
        ModelUiState.Form(
            providers = listOf(previewClaude),
            provider = previewClaude,
            saved = model,
            name = model.name,
            providerModelId = model.providerModelId,
            effort = model.effort,
            tokenLimit = model.tokenLimit.toString(),
            failure = ModelFailure.NOT_SAVED,
        )
    )
}

@Preview(name = "Testing")
@Composable
private fun ModelScreenTestingPreview() {
    ModelScreenPreview(previewSaved.copy(test = TestRun(reply = "Hello! How can I")))
}

@Preview(name = "Test done")
@Composable
private fun ModelScreenTestDonePreview() {
    val end = TestEnd.Finished(StopReason.END, 12, 30)
    ModelScreenPreview(previewSaved.copy(test = TestRun("Hello! How can I help today?", end)))
}

@Preview(name = "Test failed")
@Composable
private fun ModelScreenTestFailedPreview() {
    val end = TestEnd.Failed(LlmError.REJECTED, "Model not found.")
    ModelScreenPreview(previewSaved.copy(test = TestRun(end = end)))
}

@Preview(name = "Unsaved changes")
@Composable
private fun ModelScreenUnsavedPreview() {
    ModelScreenPreview(previewSaved.copy(name = "Fast, changed"))
}

private val previewSaved: ModelUiState.Form
    get() {
        val model =
            SavedModel(
                SavedModelId("m1"),
                previewGemini.id,
                "gemini-flash",
                "Fast",
                Effort.LOW,
                16_000,
            )
        return ModelUiState.Form(
            providers = listOf(previewGemini),
            provider = previewGemini,
            saved = model,
            name = model.name,
            providerModelId = model.providerModelId,
            effort = model.effort,
            tokenLimit = model.tokenLimit.toString(),
        )
    }

@Preview(name = "Invalid")
@Composable
private fun ModelScreenInvalidPreview() {
    ModelScreenPreview(
        ModelUiState.Form(
            providers = listOf(previewGemini),
            provider = previewGemini,
            tokenLimit = "",
            problems = SavedModelProblem.entries.toSet(),
        )
    )
}

@Composable
private fun ModelScreenPreview(state: ModelUiState) {
    AnyTheme { ModelScreen(state, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}) }
}
