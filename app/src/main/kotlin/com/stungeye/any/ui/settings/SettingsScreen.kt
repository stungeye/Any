package com.stungeye.any.ui.settings

import android.content.res.Configuration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stungeye.any.R
import com.stungeye.any.ui.common.BackTopBar
import com.stungeye.any.ui.theme.AnyTheme
import com.stungeye.llm.ProviderId

@Composable
fun SettingsRoute(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onAddProvider: () -> Unit,
    onOpenProvider: (ProviderId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SettingsScreen(state, onBack, onAddProvider, onOpenProvider, modifier)
}

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onBack: () -> Unit,
    onAddProvider: () -> Unit,
    onOpenProvider: (ProviderId) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = { BackTopBar(stringResource(R.string.settings_title), onBack) },
    ) { innerPadding ->
        when (state) {
            SettingsUiState.Loading -> {}
            SettingsUiState.LoadFailed ->
                Text(
                    text = stringResource(R.string.settings_load_failed),
                    modifier = Modifier.padding(innerPadding).padding(16.dp),
                )
            is SettingsUiState.Content ->
                SettingsContent(state, onAddProvider, onOpenProvider, innerPadding)
        }
    }
}

@Composable
private fun SettingsContent(
    content: SettingsUiState.Content,
    onAddProvider: () -> Unit,
    onOpenProvider: (ProviderId) -> Unit,
    innerPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    LazyColumn(modifier = modifier.fillMaxSize(), contentPadding = innerPadding) {
        if (content.startedOver) {
            item {
                Text(
                    text = stringResource(R.string.settings_started_over),
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        item {
            Text(
                text = stringResource(R.string.settings_providers),
                modifier = Modifier.padding(16.dp).semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
        }
        if (content.providers.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.settings_no_providers),
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }
        items(content.providers, key = { it.id.value }) { provider ->
            ProviderRow(provider, onClick = { onOpenProvider(provider.id) })
        }
        item {
            Button(onClick = onAddProvider, modifier = Modifier.padding(16.dp)) {
                Text(stringResource(R.string.settings_add_provider))
            }
        }
    }
}

@Composable
private fun ProviderRow(
    provider: ProviderItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val keyStatus = if (provider.hasKey) R.string.key_saved else R.string.key_needed
    ListItem(
        modifier = modifier.clickable(role = Role.Button, onClick = onClick),
        supportingContent = { Text(stringResource(keyStatus)) },
    ) {
        Text(provider.name)
    }
}

private val previewProviders =
    listOf(
        ProviderItem(ProviderId("1"), "Claude", hasKey = true),
        ProviderItem(ProviderId("2"), "Gemini", hasKey = false),
    )

@Preview(name = "Providers")
@Preview(
    name = "Providers, dark",
    uiMode = Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL,
)
@Composable
private fun SettingsScreenPreview() {
    AnyTheme {
        SettingsScreen(SettingsUiState.Content(previewProviders, startedOver = false), {}, {}, {})
    }
}

@Preview(name = "Empty, started over")
@Composable
private fun SettingsScreenEmptyPreview() {
    AnyTheme {
        SettingsScreen(SettingsUiState.Content(emptyList(), startedOver = true), {}, {}, {})
    }
}

@Preview(name = "Load failed")
@Composable
private fun SettingsScreenLoadFailedPreview() {
    AnyTheme { SettingsScreen(SettingsUiState.LoadFailed, {}, {}, {}) }
}
