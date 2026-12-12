package com.stungeye.any.ui.main

import android.content.res.Configuration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stungeye.any.R
import com.stungeye.any.apps.AppId
import com.stungeye.any.apps.ImportProblem
import com.stungeye.any.ui.common.DeleteDialog
import com.stungeye.any.ui.theme.AnyTheme

@Composable
fun MainRoute(
    viewModel: MainViewModel,
    onSync: () -> Unit,
    onOpenSettings: () -> Unit,
    onNewApp: () -> Unit,
    onOpenApp: (AppId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Each time the list shows again, since another screen may have saved an app.
    LaunchedEffect(viewModel) { viewModel.refresh() }
    MainScreen(
        state = state,
        onOpenSettings = onOpenSettings,
        onNewApp = onNewApp,
        onOpenApp = onOpenApp,
        onAskToDelete = viewModel::askToDelete,
        onCancelDelete = viewModel::cancelDelete,
        onConfirmDelete = viewModel::confirmDelete,
        onOpenImport = viewModel::openImport,
        onImport = viewModel::import,
        onCancelImport = viewModel::cancelImport,
        onImportedShown = viewModel::importedShown,
        onSync = onSync,
        onCloseSync = viewModel::closeSync,
        modifier = modifier,
    )
}

@Composable
fun MainScreen(
    state: MainUiState,
    onOpenSettings: () -> Unit,
    onNewApp: () -> Unit,
    onOpenApp: (AppId) -> Unit,
    onAskToDelete: (AppId) -> Unit,
    onCancelDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
    onOpenImport: () -> Unit,
    onImport: (String) -> Unit,
    onCancelImport: () -> Unit,
    onImportedShown: () -> Unit,
    onSync: () -> Unit,
    onCloseSync: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val imported = (state as? MainUiState.Content)?.imported
    val importedText = imported?.let {
        stringResource(
            if (it.isUpdate) R.string.main_import_updated else R.string.main_imported,
            it.name,
        )
    }
    LaunchedEffect(imported) {
        if (importedText != null) {
            snackbarHostState.showSnackbar(importedText)
            onImportedShown()
        }
    }
    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(onClick = onNewApp) {
                Icon(painterResource(R.drawable.ic_add), stringResource(R.string.main_new_app))
            }
        },
        topBar = {
            MainTopBar(
                onSync = onSync,
                onOpenImport = onOpenImport,
                onOpenSettings = onOpenSettings,
            )
        },
    ) { innerPadding ->
        when (state) {
            MainUiState.Loading -> {}
            is MainUiState.Content -> {
                AppList(
                    apps = state.apps,
                    onOpenApp = onOpenApp,
                    onAskToDelete = onAskToDelete,
                    contentPadding = innerPadding,
                )
                state.askingToDelete?.let { app ->
                    DeleteDialog(
                        title = stringResource(R.string.main_delete_question, app.name),
                        explanation = stringResource(R.string.main_delete_explanation),
                        onYes = onConfirmDelete,
                        onNo = onCancelDelete,
                    )
                }
                state.importForm?.let { form ->
                    ImportDialog(form = form, onImport = onImport, onCancel = onCancelImport)
                }
                state.sync?.let { SyncDialog(sync = it, onClose = onCloseSync) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainTopBar(
    onSync: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CenterAlignedTopAppBar(
        modifier = modifier,
        title = { Text(stringResource(R.string.app_name)) },
        actions = {
            IconButton(onClick = onSync) {
                Icon(painterResource(R.drawable.ic_sync), stringResource(R.string.main_sync))
            }
            IconButton(onClick = onOpenImport) {
                Icon(
                    painterResource(R.drawable.ic_import),
                    stringResource(R.string.main_import),
                )
            }
            IconButton(onClick = onOpenSettings) {
                Icon(
                    painterResource(R.drawable.ic_settings),
                    stringResource(R.string.main_open_settings),
                )
            }
        },
    )
}

@Composable
private fun AppList(
    apps: List<AppItem>,
    onOpenApp: (AppId) -> Unit,
    onAskToDelete: (AppId) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    if (apps.isEmpty()) {
        Box(
            modifier = modifier.fillMaxSize().padding(contentPadding),
            contentAlignment = Alignment.Center,
        ) {
            Text(stringResource(R.string.main_no_apps))
        }
        return
    }
    LazyColumn(modifier = modifier, contentPadding = contentPadding) {
        items(apps, key = { it.id.value }) { app ->
            AppRow(app, onOpen = { onOpenApp(app.id) }, onDelete = { onAskToDelete(app.id) })
        }
    }
}

@Composable
private fun AppRow(
    app: AppItem,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ListItem(
        // Merged, so TalkBack reads the name and description as one row.
        modifier = modifier.semantics(mergeDescendants = true) {}.clickable(onClick = onOpen),
        supportingContent = { Text(app.description) },
        trailingContent = { RowMenu(app.name, onDelete) },
    ) {
        Text(app.name)
    }
}

@Composable
private fun RowMenu(appName: String, onDelete: () -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        IconButton(onClick = { open = true }) {
            Icon(
                painterResource(R.drawable.ic_more),
                stringResource(R.string.main_app_options, appName),
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.delete)) },
                onClick = {
                    open = false
                    onDelete()
                },
            )
        }
    }
}

@Composable
private fun PreviewScreen(state: MainUiState) {
    AnyTheme { MainScreen(state, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}) }
}

@Preview(name = "Light", showSystemUi = true)
@Preview(
    name = "Dark",
    showSystemUi = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL,
)
@Composable
private fun MainScreenPreview() {
    val apps =
        listOf(
            AppItem(AppId("a1"), "Grid Flip", "Tap a tile to flip it and its neighbours."),
            AppItem(AppId("a2"), "Tally", "Count things with one tap."),
        )
    PreviewScreen(MainUiState.Content(apps))
}

@Preview(name = "Empty", showSystemUi = true)
@Composable
private fun MainScreenEmptyPreview() {
    PreviewScreen(MainUiState.Content(emptyList()))
}

@Preview(name = "Asking to delete", showSystemUi = true)
@Composable
private fun MainScreenAskingPreview() {
    val tally = AppItem(AppId("a1"), "Tally", "Count things with one tap.")
    PreviewScreen(MainUiState.Content(listOf(tally), askingToDelete = tally))
}

@Preview(name = "Import failed", showSystemUi = true)
@Composable
private fun MainScreenImportFailedPreview() {
    val form = ImportForm(problem = ImportProblem.NOT_FOUND)
    PreviewScreen(MainUiState.Content(emptyList(), importForm = form))
}

@Preview(name = "Importing", showSystemUi = true)
@Composable
private fun MainScreenImportingPreview() {
    val form = ImportForm(inProgress = true)
    PreviewScreen(MainUiState.Content(emptyList(), importForm = form))
}
