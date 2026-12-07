package com.stungeye.any.ui.generate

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stungeye.any.R
import com.stungeye.any.apps.AppId
import com.stungeye.any.generator.MakeFailure
import com.stungeye.any.generator.ReplyProblem
import com.stungeye.any.ui.common.BackTopBar
import com.stungeye.any.ui.common.ChoiceList
import com.stungeye.any.ui.common.message
import com.stungeye.any.ui.theme.AnyTheme
import com.stungeye.llm.Effort
import com.stungeye.llm.LlmError
import com.stungeye.llm.ProviderId
import com.stungeye.llm.SavedModel
import com.stungeye.llm.SavedModelId

/** [onMade] gives way to the app made or changed. */
@Composable
fun GenerateRoute(
    viewModel: GenerateViewModel,
    onClose: () -> Unit,
    onMade: (AppId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    when (val now = state) {
        GenerateUiState.Closed -> LaunchedEffect(Unit) { onClose() }
        is GenerateUiState.Made -> LaunchedEffect(Unit) { onMade(now.id) }
        else -> {}
    }
    GenerateScreen(
        state = state,
        onBack = viewModel::back,
        onDescriptionChange = viewModel::changeDescription,
        onPickModel = viewModel::pickModel,
        onMake = viewModel::make,
        onStop = viewModel::stop,
        onKeepMaking = viewModel::keepMaking,
        onStopAndLeave = viewModel::stopAndLeave,
        modifier = modifier,
    )
}

/** [onBack] is for the back arrow, and for system Back while making, which asks first. */
@Composable
fun GenerateScreen(
    state: GenerateUiState,
    onBack: () -> Unit,
    onDescriptionChange: (String) -> Unit,
    onPickModel: (SavedModelId) -> Unit,
    onMake: () -> Unit,
    onStop: () -> Unit,
    onKeepMaking: () -> Unit,
    onStopAndLeave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val form = state as? GenerateUiState.Form
    BackHandler(enabled = form?.isMaking == true, onBack = onBack)
    Scaffold(
        modifier = modifier,
        topBar = {
            // Blank until the form shows whether it makes or changes an app.
            BackTopBar(form?.let { stringResource(it.words.title) }.orEmpty(), onBack)
        },
    ) { innerPadding ->
        val bodyModifier =
            Modifier.padding(innerPadding).consumeWindowInsets(innerPadding).imePadding()
        when (state) {
            GenerateUiState.Loading,
            GenerateUiState.Closed,
            is GenerateUiState.Made -> {}
            GenerateUiState.LoadFailed ->
                Text(
                    text = stringResource(R.string.settings_load_failed),
                    modifier = bodyModifier.padding(16.dp),
                )
            is GenerateUiState.Form -> {
                FormBody(
                    form = state,
                    onDescriptionChange = onDescriptionChange,
                    onPickModel = onPickModel,
                    onMake = onMake,
                    onStop = onStop,
                    modifier = bodyModifier,
                )
                if (state.askingToStop) StopDialog(state.words, onStopAndLeave, onKeepMaking)
            }
        }
    }
}

@Composable
private fun FormBody(
    form: GenerateUiState.Form,
    onDescriptionChange: (String) -> Unit,
    onPickModel: (SavedModelId) -> Unit,
    onMake: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (form.errorsToFix > 0) {
            Text(
                pluralStringResource(R.plurals.fix_errors, form.errorsToFix, form.errorsToFix),
                style = MaterialTheme.typography.titleSmall,
            )
        }
        OutlinedTextField(
            value = form.description,
            onValueChange = onDescriptionChange,
            modifier = Modifier.fillMaxWidth(),
            enabled = !form.isMaking,
            label = { Text(stringResource(form.words.description)) },
            supportingText = { Text(stringResource(form.words.hint)) },
            minLines = 4,
        )
        Text(stringResource(R.string.generate_model), style = MaterialTheme.typography.titleSmall)
        if (form.picked == null) {
            Text(stringResource(R.string.generate_no_models))
        } else {
            ChoiceList(
                choices = form.models.map { it.id },
                picked = form.picked,
                label = { id -> form.models.first { it.id == id }.name },
                onPick = onPickModel,
                enabled = !form.isMaking,
            )
        }
        val progress = form.progress
        if (progress == null) {
            Button(onClick = onMake, enabled = form.canMake, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(form.words.make))
            }
        } else {
            Text(progressText(progress))
            OutlinedButton(onClick = onStop, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.generate_stop))
            }
        }
        form.ended?.let { ended ->
            // Announced once, when the try ends.
            Column(
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                EndText(ended)
            }
        }
    }
}

@Composable
private fun progressText(progress: MakeProgress): String =
    if (progress.tokens == 0) {
        stringResource(R.string.generate_waiting, progress.time)
    } else {
        pluralStringResource(
            R.plurals.generate_progress,
            progress.tokens,
            progress.tokens,
            progress.time,
        )
    }

@Composable
private fun EndText(ended: MakeEnd) {
    when (ended) {
        MakeEnd.Stopped -> Text(stringResource(R.string.generate_stopped))
        is MakeEnd.Failed -> {
            val failure = ended.failure
            Text(stringResource(failure.message), color = MaterialTheme.colorScheme.error)
            if (failure is MakeFailure.CallFailed && failure.providerMessage != null) {
                Text(
                    text =
                        stringResource(R.string.model_test_provider_says, failure.providerMessage),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun StopDialog(words: FormWords, onStopAndLeave: () -> Unit, onKeepMaking: () -> Unit) {
    AlertDialog(
        onDismissRequest = onKeepMaking,
        confirmButton = {
            TextButton(onClick = onStopAndLeave) {
                Text(stringResource(R.string.generate_stop_and_leave))
            }
        },
        dismissButton = {
            TextButton(onClick = onKeepMaking) {
                Text(stringResource(words.keepGoing))
            }
        },
        title = { Text(stringResource(words.stopQuestion)) },
        text = { Text(stringResource(words.stopExplanation)) },
    )
}

/** The words that differ between making an app, changing one, and fixing one. */
private class FormWords(
    @StringRes val title: Int,
    @StringRes val description: Int,
    @StringRes val hint: Int,
    @StringRes val make: Int,
    @StringRes val stopQuestion: Int,
    @StringRes val stopExplanation: Int,
    @StringRes val keepGoing: Int,
)

private val makeWords =
    FormWords(
        title = R.string.generate_title,
        description = R.string.generate_description,
        hint = R.string.generate_description_hint,
        make = R.string.generate_make,
        stopQuestion = R.string.generate_stop_question,
        stopExplanation = R.string.generate_stop_explanation,
        keepGoing = R.string.generate_keep_making,
    )

private val changeWords =
    FormWords(
        title = R.string.change_title,
        description = R.string.change_description,
        hint = R.string.change_description_hint,
        make = R.string.change_make,
        stopQuestion = R.string.change_stop_question,
        stopExplanation = R.string.change_stop_explanation,
        keepGoing = R.string.change_keep_changing,
    )

private val fixWords =
    FormWords(
        title = R.string.fix_title,
        description = R.string.fix_note,
        hint = R.string.fix_note_hint,
        make = R.string.fix_make,
        stopQuestion = R.string.fix_stop_question,
        stopExplanation = R.string.change_stop_explanation,
        keepGoing = R.string.fix_keep_fixing,
    )

private val GenerateUiState.Form.words: FormWords
    get() =
        when {
            errorsToFix > 0 -> fixWords
            changing -> changeWords
            else -> makeWords
        }

private val MakeFailure.message: Int
    @StringRes
    get() =
        when (this) {
            is MakeFailure.CallFailed -> error.message
            MakeFailure.CutOff -> R.string.generate_cut_off
            MakeFailure.Refused -> R.string.generate_refused
            is MakeFailure.BadReply ->
                when (problem) {
                    ReplyProblem.MISSING_PART -> R.string.generate_missing_part
                    ReplyProblem.BAD_APP_JSON -> R.string.generate_bad_app_json
                    ReplyProblem.WHOLE_PAGE -> R.string.generate_whole_page
                    ReplyProblem.HTML_TOO_BIG -> R.string.generate_html_too_big
                }
            MakeFailure.NotSaved -> R.string.generate_not_saved
            MakeFailure.NotRead -> R.string.generate_not_read
            MakeFailure.EditsFailed -> R.string.generate_edits_failed
        }

private val previewModels =
    listOf(
        SavedModel(
            SavedModelId("m1"),
            ProviderId("p1"),
            "gemini-flash",
            "Fast",
            Effort.MODEL_DEFAULT,
            16_000,
        ),
        SavedModel(
            SavedModelId("m2"),
            ProviderId("p1"),
            "gemini-pro",
            "Smart",
            Effort.MODEL_DEFAULT,
            16_000,
        ),
    )

private val previewForm =
    GenerateUiState.Form(
        previewModels,
        SavedModelId("m1"),
        description = "A tea timer that chimes.",
    )

@Composable
private fun Preview(state: GenerateUiState) {
    AnyTheme { GenerateScreen(state, {}, {}, {}, {}, {}, {}, {}) }
}

@Preview(name = "Ready", showSystemUi = true)
@Preview(
    name = "Ready, dark",
    showSystemUi = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL,
)
@Composable
private fun ReadyPreview() = Preview(previewForm)

@Preview(name = "Change", showSystemUi = true)
@Composable
private fun ChangePreview() =
    Preview(previewForm.copy(changing = true, description = "Add a pause button."))

@Preview(name = "Fix", showSystemUi = true)
@Composable
private fun FixPreview() =
    Preview(previewForm.copy(changing = true, errorsToFix = 3, description = ""))

@Preview(name = "No models", showSystemUi = true)
@Composable
private fun NoModelsPreview() = Preview(GenerateUiState.Form(emptyList(), picked = null))

@Preview(name = "Making", showSystemUi = true)
@Composable
private fun MakingPreview() =
    Preview(previewForm.copy(progress = MakeProgress(tokens = 312, seconds = 42)))

@Preview(name = "Asking to stop", showSystemUi = true)
@Composable
private fun AskingToStopPreview() =
    Preview(previewForm.copy(progress = MakeProgress(seconds = 9), askingToStop = true))

@Preview(name = "Cut off", showSystemUi = true)
@Composable
private fun CutOffPreview() = Preview(previewForm.copy(ended = MakeEnd.Failed(MakeFailure.CutOff)))

@Preview(name = "Call failed", showSystemUi = true)
@Composable
private fun CallFailedPreview() =
    Preview(
        previewForm.copy(
            ended = MakeEnd.Failed(MakeFailure.CallFailed(LlmError.REJECTED, "Model not found."))
        )
    )
