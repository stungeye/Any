package com.stungeye.any.ui.settings

import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stungeye.any.R
import com.stungeye.any.apps.GitHubFolder
import com.stungeye.any.apps.SavedRepo
import com.stungeye.any.ui.common.BackTopBar
import com.stungeye.any.ui.model.label
import com.stungeye.any.ui.theme.AnyTheme
import com.stungeye.llm.Effort
import com.stungeye.llm.ProviderId
import com.stungeye.llm.SavedModelId

@Composable
fun SettingsRoute(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onAddProvider: () -> Unit,
    onOpenProvider: (ProviderId) -> Unit,
    onAddModel: () -> Unit,
    onOpenModel: (SavedModelId) -> Unit,
    onOpenSharedRepo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SettingsScreen(
        state = state,
        onBack = onBack,
        onAddProvider = onAddProvider,
        onOpenProvider = onOpenProvider,
        onAddModel = onAddModel,
        onOpenModel = onOpenModel,
        onChooseDefault = viewModel::chooseDefault,
        onOpenSharedRepo = onOpenSharedRepo,
        modifier = modifier,
    )
}

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onBack: () -> Unit,
    onAddProvider: () -> Unit,
    onOpenProvider: (ProviderId) -> Unit,
    onAddModel: () -> Unit,
    onOpenModel: (SavedModelId) -> Unit,
    onChooseDefault: (SavedModelId) -> Unit,
    onOpenSharedRepo: () -> Unit,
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
                SettingsContent(
                    content = state,
                    onAddProvider = onAddProvider,
                    onOpenProvider = onOpenProvider,
                    onAddModel = onAddModel,
                    onOpenModel = onOpenModel,
                    onChooseDefault = onChooseDefault,
                    onOpenSharedRepo = onOpenSharedRepo,
                    innerPadding = innerPadding,
                )
        }
    }
}

@Composable
private fun SettingsContent(
    content: SettingsUiState.Content,
    onAddProvider: () -> Unit,
    onOpenProvider: (ProviderId) -> Unit,
    onAddModel: () -> Unit,
    onOpenModel: (SavedModelId) -> Unit,
    onChooseDefault: (SavedModelId) -> Unit,
    onOpenSharedRepo: () -> Unit,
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
        item { Heading(R.string.settings_providers) }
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
        // A model needs a provider, so there is nothing to offer before one.
        if (content.providers.isNotEmpty()) {
            item { Heading(R.string.settings_models) }
            items(content.models, key = { it.id.value }) { model ->
                ModelRow(
                    model = model,
                    onClick = { onOpenModel(model.id) },
                    onChooseDefault = { onChooseDefault(model.id) },
                )
            }
            if (content.defaultNotChosen) {
                item {
                    Text(
                        text = stringResource(R.string.settings_default_not_chosen),
                        modifier =
                            Modifier.padding(horizontal = 16.dp).semantics {
                                liveRegion = LiveRegionMode.Polite
                            },
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            item {
                Button(onClick = onAddModel, modifier = Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.settings_add_model))
                }
            }
        }
        item {
            HorizontalDivider()
            SharedRepoRow(content.sharedRepo, onClick = onOpenSharedRepo)
        }
    }
}

@Composable
private fun Heading(@StringRes text: Int, modifier: Modifier = Modifier) {
    Text(
        text = stringResource(text),
        modifier = modifier.padding(16.dp).semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
    )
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

@Composable
private fun ModelRow(
    model: ModelItem,
    onClick: () -> Unit,
    onChooseDefault: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val defaultLabel = stringResource(R.string.settings_default_model, model.name)
    ListItem(
        modifier = modifier.clickable(role = Role.Button, onClick = onClick),
        leadingContent = {
            RadioButton(
                selected = model.isDefault,
                onClick = onChooseDefault,
                modifier = Modifier.semantics { contentDescription = defaultLabel },
            )
        },
        supportingContent = {
            Text(
                stringResource(
                    R.string.settings_model_details,
                    model.providerName,
                    stringResource(model.effort.label),
                )
            )
        },
    ) {
        Text(model.name)
    }
}

@Composable
private fun SharedRepoRow(
    sharedRepo: SavedRepo,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ListItem(
        modifier = modifier.clickable(role = Role.Button, onClick = onClick),
        supportingContent = {
            Column {
                Text(
                    sharedRepo.folder?.url ?: stringResource(R.string.settings_shared_repo_not_set)
                )
                if (sharedRepo.hasToken) {
                    Text(stringResource(R.string.token_saved))
                } else if (sharedRepo.folder != null) {
                    Text(stringResource(R.string.settings_shared_repo_no_token))
                }
            }
        },
    ) {
        Text(stringResource(R.string.settings_shared_repo))
    }
}

private val previewProviders =
    listOf(
        ProviderItem(ProviderId("1"), "Claude", hasKey = true),
        ProviderItem(ProviderId("2"), "Gemini", hasKey = false),
    )

private val previewModels =
    listOf(
        ModelItem(SavedModelId("m1"), "Deep", "Claude", Effort.MAX, isDefault = true),
        ModelItem(SavedModelId("m2"), "Fast", "Gemini", Effort.MODEL_DEFAULT, isDefault = false),
    )

@Preview(name = "Providers and models")
@Preview(
    name = "Providers and models, dark",
    uiMode = Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL,
)
@Composable
private fun SettingsScreenPreview() {
    SettingsScreenPreview(
        SettingsUiState.Content(
            previewProviders,
            startedOver = false,
            models = previewModels,
            sharedRepo =
                SavedRepo(GitHubFolder("owner", "repo", "main", listOf("apps")), hasToken = true),
        )
    )
}

@Preview(name = "Empty, started over")
@Composable
private fun SettingsScreenEmptyPreview() {
    SettingsScreenPreview(SettingsUiState.Content(emptyList(), startedOver = true))
}

@Preview(name = "Load failed")
@Composable
private fun SettingsScreenLoadFailedPreview() {
    SettingsScreenPreview(SettingsUiState.LoadFailed)
}

@Composable
private fun SettingsScreenPreview(state: SettingsUiState) {
    AnyTheme { SettingsScreen(state, {}, {}, {}, {}, {}, {}, {}) }
}
