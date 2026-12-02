package com.stungeye.any.ui.provider

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stungeye.any.R
import com.stungeye.any.ui.common.BackTopBar
import com.stungeye.any.ui.theme.AnyTheme
import com.stungeye.llm.Provider
import com.stungeye.llm.ProviderId
import com.stungeye.llm.ProviderProblem
import com.stungeye.llm.ProviderType
import kotlinx.coroutines.flow.drop

@Composable
fun ProviderRoute(
    viewModel: ProviderViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    if (state == ProviderUiState.Done) LaunchedEffect(Unit) { onClose() }
    ProviderScreen(
        state = state,
        onBack = onClose,
        onNameChange = viewModel::changeName,
        onTypeChange = viewModel::changeType,
        onBaseUrlChange = viewModel::changeBaseUrl,
        onKeyChange = viewModel::changeKey,
        onSave = viewModel::save,
        onAsk = viewModel::ask,
        onAnswerYes = viewModel::answerYes,
        onAnswerNo = viewModel::answerNo,
        modifier = modifier,
    )
}

@Composable
fun ProviderScreen(
    state: ProviderUiState,
    onBack: () -> Unit,
    onNameChange: (String) -> Unit,
    onTypeChange: (ProviderType) -> Unit,
    onBaseUrlChange: (String) -> Unit,
    onKeyChange: (TypedKey) -> Unit,
    onSave: () -> Unit,
    onAsk: (ProviderQuestion) -> Unit,
    onAnswerYes: () -> Unit,
    onAnswerNo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Leaving would cancel the save, and Settings could show the key as it was before.
    BackHandler(enabled = state.isBusy) {}
    Scaffold(
        modifier = modifier,
        topBar = { BackTopBar(stringResource(state.title), onBack, backEnabled = !state.isBusy) },
    ) { innerPadding ->
        val bodyModifier =
            Modifier.padding(innerPadding).consumeWindowInsets(innerPadding).imePadding()
        when (state) {
            ProviderUiState.Loading,
            ProviderUiState.Done -> {}
            ProviderUiState.LoadFailed ->
                Text(
                    text = stringResource(R.string.settings_load_failed),
                    modifier = bodyModifier.padding(16.dp),
                )
            is ProviderUiState.Form -> {
                Column(
                    modifier = bodyModifier.verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    ProviderFields(state, onNameChange, onTypeChange, onBaseUrlChange)
                    KeyFields(state, onKeyChange, onAsk)
                    FormButtons(state, onSave, onAsk)
                }
                state.asking?.let { question ->
                    QuestionDialog(
                        question,
                        state.saved?.name.orEmpty(),
                        onAnswerYes,
                        onAnswerNo,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProviderFields(
    form: ProviderUiState.Form,
    onNameChange: (String) -> Unit,
    onTypeChange: (ProviderType) -> Unit,
    onBaseUrlChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        FormField(
            value = form.name,
            onValueChange = onNameChange,
            label = R.string.provider_name,
            error =
                R.string.provider_name_empty.takeIf {
                    ProviderProblem.NAME_EMPTY in form.problems
                },
            enabled = !form.isBusy,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        )
        Text(stringResource(R.string.provider_type), style = MaterialTheme.typography.titleSmall)
        if (form.saved == null) {
            TypePicker(form.type, onTypeChange, enabled = !form.isBusy)
        } else {
            Text(stringResource(form.type.label))
        }
        FormField(
            value = form.baseUrl,
            onValueChange = onBaseUrlChange,
            label = R.string.provider_base_url,
            error = form.problems.firstNotNullOfOrNull { it.baseUrlError },
            hint = R.string.provider_base_url_hint,
            enabled = !form.isBusy,
            keyboardOptions =
                KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri),
        )
    }
}

@Composable
private fun TypePicker(
    picked: ProviderType,
    onPick: (ProviderType) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.selectableGroup()) {
        ProviderType.entries.forEach { type ->
            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .selectable(
                            selected = type == picked,
                            enabled = enabled,
                            role = Role.RadioButton,
                            onClick = { onPick(type) },
                        )
                        .heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = type == picked, onClick = null, enabled = enabled)
                Text(stringResource(type.label))
            }
        }
    }
}

@Composable
private fun KeyFields(
    form: ProviderUiState.Form,
    onKeyChange: (TypedKey) -> Unit,
    onAsk: (ProviderQuestion) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (form.hasKey) {
            Text(stringResource(R.string.provider_key_saved))
        } else if (form.saved != null) {
            Text(stringResource(R.string.key_needed))
        }
        KeyField(
            key = form.key,
            onKeyChange = onKeyChange,
            label = if (form.hasKey) R.string.provider_new_key else R.string.provider_key,
            error = R.string.provider_key_blank.takeIf { form.keyIsBlank },
            enabled = !form.isBusy,
        )
        if (form.hasKey) {
            TextButton(
                onClick = { onAsk(ProviderQuestion.DELETE_KEY) },
                enabled = !form.isBusy,
            ) {
                Text(stringResource(R.string.provider_delete_key))
            }
        }
    }
}

@Composable
private fun KeyField(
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
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        label = { Text(stringResource(label)) },
        supportingText = error?.let { { Text(stringResource(it)) } },
        isError = error != null,
        // At once, because rotation or Save may come right after the last edit.
        inputTransformation = { onKeyChange(TypedKey(asCharSequence().toString())) },
        textObfuscationMode = TextObfuscationMode.Hidden,
    )
}

@Composable
private fun FormButtons(
    form: ProviderUiState.Form,
    onSave: () -> Unit,
    onAsk: (ProviderQuestion) -> Unit,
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
                onClick = { onAsk(ProviderQuestion.DELETE_PROVIDER) },
                enabled = !form.isBusy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.provider_delete),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun FormField(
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

@Composable
private fun QuestionDialog(
    question: ProviderQuestion,
    providerName: String,
    onYes: () -> Unit,
    onNo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AlertDialog(
        onDismissRequest = onNo,
        confirmButton = {
            TextButton(onClick = onYes) { Text(stringResource(R.string.delete)) }
        },
        modifier = modifier,
        dismissButton = {
            TextButton(onClick = onNo) { Text(stringResource(R.string.cancel)) }
        },
        title = { Text(stringResource(question.title, providerName)) },
        text = { Text(stringResource(question.explanation)) },
    )
}

private val ProviderUiState.title: Int
    @StringRes
    get() =
        when (this) {
            is ProviderUiState.Form ->
                if (saved == null) R.string.provider_add else R.string.provider_edit
            ProviderUiState.Loading,
            ProviderUiState.LoadFailed,
            ProviderUiState.Done -> R.string.provider_title
        }

private val ProviderType.label: Int
    @StringRes
    get() =
        when (this) {
            ProviderType.OPENAI_COMPATIBLE -> R.string.provider_type_openai_compatible
            ProviderType.OPENROUTER -> R.string.provider_type_openrouter
            ProviderType.CLAUDE -> R.string.provider_type_claude
        }

/** Null if the problem is not with the base URL. */
private val ProviderProblem.baseUrlError: Int?
    @StringRes
    get() =
        when (this) {
            ProviderProblem.NAME_EMPTY -> null
            ProviderProblem.BASE_URL_EMPTY -> R.string.provider_base_url_empty
            ProviderProblem.BASE_URL_NOT_HTTPS -> R.string.provider_base_url_not_https
            ProviderProblem.BASE_URL_HAS_EXTRAS -> R.string.provider_base_url_has_extras
        }

private val ProviderFailure.message: Int
    @StringRes
    get() =
        when (this) {
            ProviderFailure.PROVIDER_NOT_SAVED -> R.string.provider_not_saved
            ProviderFailure.KEY_NOT_SAVED -> R.string.provider_key_not_saved
            ProviderFailure.PROVIDER_NOT_DELETED -> R.string.provider_not_deleted
            ProviderFailure.KEY_NOT_DELETED -> R.string.provider_key_not_deleted
        }

private val ProviderQuestion.title: Int
    @StringRes
    get() =
        when (this) {
            ProviderQuestion.DELETE_PROVIDER -> R.string.provider_delete_question
            ProviderQuestion.DELETE_KEY -> R.string.provider_delete_key_question
        }

private val ProviderQuestion.explanation: Int
    @StringRes
    get() =
        when (this) {
            ProviderQuestion.DELETE_PROVIDER -> R.string.provider_delete_explanation
            ProviderQuestion.DELETE_KEY -> R.string.provider_delete_key_explanation
        }

@Preview(name = "Add")
@Composable
private fun ProviderScreenAddPreview() {
    ProviderScreenPreview(ProviderUiState.Form())
}

@Preview(name = "Edit, key saved, failed")
@Preview(
    name = "Edit, dark",
    uiMode = Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL,
)
@Composable
private fun ProviderScreenEditPreview() {
    val provider =
        Provider(ProviderId("1"), "Claude", ProviderType.CLAUDE, "https://api.anthropic.com/v1")
    ProviderScreenPreview(
        ProviderUiState.Form(
            saved = provider,
            name = provider.name,
            type = provider.type,
            baseUrl = provider.baseUrl,
            hasKey = true,
            failure = ProviderFailure.PROVIDER_NOT_SAVED,
        )
    )
}

@Preview(name = "Invalid")
@Composable
private fun ProviderScreenInvalidPreview() {
    ProviderScreenPreview(
        ProviderUiState.Form(
            problems = setOf(ProviderProblem.NAME_EMPTY, ProviderProblem.BASE_URL_EMPTY),
            keyIsBlank = true,
        )
    )
}

@Composable
private fun ProviderScreenPreview(state: ProviderUiState) {
    AnyTheme { ProviderScreen(state, {}, {}, {}, {}, {}, {}, {}, {}, {}) }
}
