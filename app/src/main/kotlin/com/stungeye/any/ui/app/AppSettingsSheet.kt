package com.stungeye.any.ui.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.stungeye.any.R
import com.stungeye.llm.SavedModelId

/** What the user let the app [appName] use: for now, its model, which can be changed. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSettingsSheet(
    settings: AppSettings,
    appName: String,
    onChooseModel: (SavedModelId) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ModalBottomSheet(onDismissRequest = onClose, modifier = modifier) {
        Column(
            Modifier.verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp)
        ) {
            Text(
                stringResource(R.string.app_settings),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                stringResource(R.string.app_settings_model),
                Modifier.padding(top = 16.dp, bottom = 8.dp).semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            if (settings.models.isEmpty()) {
                Text(stringResource(R.string.app_settings_no_models))
            } else {
                // A model that was deleted counts as none.
                if (settings.models.none { it.id == settings.model }) {
                    Text(stringResource(R.string.app_settings_model_not_chosen, appName))
                }
                ModelChoices(settings.models, settings.model, onChooseModel)
            }
        }
    }
}
