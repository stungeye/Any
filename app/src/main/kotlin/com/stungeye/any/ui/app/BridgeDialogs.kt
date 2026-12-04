package com.stungeye.any.ui.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import com.stungeye.any.R
import com.stungeye.any.ui.common.ChoiceList
import com.stungeye.any.ui.theme.AnyTheme
import com.stungeye.llm.Effort
import com.stungeye.llm.ProviderId
import com.stungeye.llm.SavedModel
import com.stungeye.llm.SavedModelId

/** What a call through the bridge asks the user, for the app [appName]. */
@Composable
fun BridgeQuestionDialog(
    question: BridgeQuestion,
    appName: String,
    onAnswer: (QuestionAnswer) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (question) {
        is BridgeQuestion.Model -> ModelQuestionDialog(question, appName, onAnswer, modifier)
        BridgeQuestion.NoModels ->
            AlertDialog(
                onDismissRequest = { onAnswer(QuestionAnswer.Dismissed) },
                confirmButton = {
                    TextButton(onClick = { onAnswer(QuestionAnswer.Dismissed) }) {
                        Text(stringResource(R.string.ok))
                    }
                },
                text = { Text(stringResource(R.string.bridge_no_models, appName)) },
                modifier = modifier,
            )
        is BridgeQuestion.Host ->
            AlertDialog(
                onDismissRequest = { onAnswer(QuestionAnswer.Dismissed) },
                confirmButton = {
                    TextButton(onClick = { onAnswer(QuestionAnswer.AllowHost) }) {
                        Text(stringResource(R.string.bridge_allow))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { onAnswer(QuestionAnswer.DenyHost) }) {
                        Text(stringResource(R.string.bridge_deny))
                    }
                },
                title = {
                    Text(stringResource(R.string.bridge_host_question, appName, question.host))
                },
                text = { Text(stringResource(R.string.bridge_host_question_detail)) },
                modifier = modifier,
            )
    }
}

/** The list scrolls, so every model can be reached at the largest font. */
@Composable
private fun ModelQuestionDialog(
    question: BridgeQuestion.Model,
    appName: String,
    onAnswer: (QuestionAnswer) -> Unit,
    modifier: Modifier = Modifier,
) {
    var picked by rememberSaveable(question) { mutableStateOf(question.picked?.value) }
    AlertDialog(
        onDismissRequest = { onAnswer(QuestionAnswer.Dismissed) },
        confirmButton = {
            TextButton(
                onClick = { picked?.let { onAnswer(QuestionAnswer.UseModel(SavedModelId(it))) } },
                enabled = picked != null,
            ) {
                Text(stringResource(R.string.bridge_use))
            }
        },
        dismissButton = {
            TextButton(onClick = { onAnswer(QuestionAnswer.Dismissed) }) {
                Text(stringResource(R.string.cancel))
            }
        },
        title = { Text(stringResource(R.string.bridge_model_question, appName)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                ModelChoices(question.models, picked?.let(::SavedModelId), { picked = it.value })
            }
        },
        modifier = modifier,
    )
}

/** The saved models as radio buttons, with [picked] selected, if it is one of them. */
@Composable
fun ModelChoices(
    models: List<SavedModel>,
    picked: SavedModelId?,
    onPick: (SavedModelId) -> Unit,
    modifier: Modifier = Modifier,
) {
    ChoiceList(
        choices = models,
        picked = models.find { it.id == picked },
        label = { it?.name.orEmpty() },
        onPick = { it?.let { model -> onPick(model.id) } },
        enabled = true,
        modifier = modifier,
    )
}

@Preview(name = "Model question")
@Composable
private fun ModelQuestionPreview() {
    val models =
        listOf("Fast", "Smart").map {
            SavedModel(SavedModelId(it), ProviderId("p1"), it, it, Effort.MODEL_DEFAULT, 16_000)
        }
    AnyTheme {
        BridgeQuestionDialog(BridgeQuestion.Model(models, models.first().id), "Chat", {})
    }
}

@Preview(name = "Host question")
@Composable
private fun HostQuestionPreview() {
    AnyTheme { BridgeQuestionDialog(BridgeQuestion.Host("api.open-meteo.com"), "Weather", {}) }
}
