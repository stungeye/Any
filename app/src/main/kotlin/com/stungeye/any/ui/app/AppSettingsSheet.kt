package com.stungeye.any.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.stungeye.any.R
import com.stungeye.any.apps.HostGrant
import com.stungeye.any.apps.TokenCounts
import com.stungeye.llm.SavedModelId

/**
 * What the user let the app [appName] use: its model, which can be changed, and its hosts. Then
 * About this app, with its [spec] and the [tokens] its last make or change used, if it has them.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSettingsSheet(
    settings: AppSettings,
    appName: String,
    spec: String?,
    tokens: TokenCounts?,
    onChooseModel: (SavedModelId) -> Unit,
    onRemoveHost: (String) -> Unit,
    onSetHomeNetwork: (String, Boolean) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Fully open, so the hosts below the model are in sight.
    ModalBottomSheet(
        onDismissRequest = onClose,
        modifier = modifier,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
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
            Text(
                stringResource(R.string.app_settings_hosts),
                Modifier.padding(top = 16.dp, bottom = 8.dp).semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            if (settings.hosts.isEmpty()) {
                Text(stringResource(R.string.app_settings_no_hosts, appName))
            }
            settings.hosts.forEach { (host, grant) ->
                HostRow(host, grant, onRemoveHost, onSetHomeNetwork)
            }
            val tokensLine = tokens?.let { tokensText(it) }
            if (spec != null || tokensLine != null) {
                Text(
                    stringResource(R.string.app_settings_about),
                    Modifier.padding(top = 16.dp, bottom = 8.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            if (spec != null) {
                SelectionContainer { Text(spec, style = MaterialTheme.typography.bodyMedium) }
            }
            if (tokensLine != null) {
                Text(
                    tokensLine,
                    Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Says the counts that are known, or null if none is. */
@Composable
private fun tokensText(tokens: TokenCounts): String? {
    val input = tokens.input
    val output = tokens.output
    return when {
        input != null && output != null ->
            pluralStringResource(R.plurals.app_settings_tokens, input, input, output)
        input != null -> pluralStringResource(R.plurals.app_settings_tokens_in, input, input)
        output != null -> pluralStringResource(R.plurals.app_settings_tokens_out, output, output)
        else -> null
    }
}

/**
 * The host and the user's answer read as one item; Remove is its own. An allowed host has a Home
 * network switch below.
 */
@Composable
private fun HostRow(
    host: String,
    grant: HostGrant,
    onRemove: (String) -> Unit,
    onSetHomeNetwork: (String, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        HostAnswerRow(host, grant, onRemove)
        if (grant.allowed) {
            // Named for its host, so TalkBack tells one host's switch from another's.
            val label = stringResource(R.string.app_settings_home_network_for, host)
            Row(
                Modifier.fillMaxWidth()
                    .toggleable(grant.homeNetwork, role = Role.Switch) {
                        onSetHomeNetwork(host, it)
                    }
                    .semantics { contentDescription = label }
                    .heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.app_settings_home_network), Modifier.weight(1f))
                Switch(checked = grant.homeNetwork, onCheckedChange = null)
            }
        }
    }
}

@Composable
private fun HostAnswerRow(host: String, grant: HostGrant, onRemove: (String) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
            Text(host, style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(
                    if (grant.allowed) R.string.app_settings_host_allowed
                    else R.string.app_settings_host_denied
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = { onRemove(host) }) {
            Icon(
                painterResource(R.drawable.ic_close),
                stringResource(R.string.app_settings_remove_host, host),
            )
        }
    }
}
