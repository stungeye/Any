package com.stungeye.any

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.stungeye.any.apps.AppGrantsStore
import com.stungeye.any.apps.AppId
import com.stungeye.any.apps.AppStore
import com.stungeye.any.apps.AssetReader
import com.stungeye.any.apps.ImportResult
import com.stungeye.any.apps.SharedRepo
import com.stungeye.any.apps.SyncResult
import com.stungeye.any.generator.Generator
import com.stungeye.any.runtime.FetchClient
import com.stungeye.any.runtime.NetworkLock
import com.stungeye.any.ui.app.AppRoute
import com.stungeye.any.ui.app.AppViewModel
import com.stungeye.any.ui.generate.GenerateRoute
import com.stungeye.any.ui.generate.GenerateViewModel
import com.stungeye.any.ui.main.MainRoute
import com.stungeye.any.ui.main.MainViewModel
import com.stungeye.any.ui.model.ModelRoute
import com.stungeye.any.ui.model.ModelViewModel
import com.stungeye.any.ui.provider.ProviderRoute
import com.stungeye.any.ui.provider.ProviderViewModel
import com.stungeye.any.ui.settings.SettingsRoute
import com.stungeye.any.ui.settings.SettingsViewModel
import com.stungeye.any.ui.sharedrepo.SharedRepoRoute
import com.stungeye.any.ui.sharedrepo.SharedRepoViewModel
import com.stungeye.llm.ApiKeys
import com.stungeye.llm.LlmClient
import com.stungeye.llm.LlmSettings

@Composable
fun MainNavigation(
    llmSettings: LlmSettings,
    apiKeys: ApiKeys,
    llmClient: LlmClient,
    apps: AppStore,
    appGrants: AppGrantsStore,
    copySamples: suspend () -> Unit,
    wipeAppData: suspend (AppId) -> Unit,
    importApp: suspend (String) -> ImportResult,
    syncApps: suspend () -> SyncResult,
    fetchClient: FetchClient,
    networkLock: NetworkLock,
    assets: AssetReader,
    generator: Generator,
    sharedRepo: SharedRepo,
) {
    val backStack = rememberNavBackStack(Main)

    NavDisplay(
        backStack = backStack,
        onBack = { backStack.removeLastOrNull() },
        entryDecorators =
            listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                // Gives each destination its own ViewModels, cleared when it is left.
                rememberViewModelStoreNavEntryDecorator(),
            ),
        entryProvider =
            entryProvider {
                entry<Main> {
                    val viewModel = viewModel {
                        MainViewModel(apps, copySamples, wipeAppData, importApp, syncApps)
                    }
                    // No other screen may be open while a sync runs, so none can change an app
                    // then. Checked at each tap, because the Sync dialog and the next screen both
                    // take a moment to show.
                    val open = { to: NavKey ->
                        if (!viewModel.isSyncing) backStack.open(from = Main, to = to)
                    }
                    MainRoute(
                        viewModel = viewModel,
                        onSync = { if (backStack.lastOrNull() == Main) viewModel.sync() },
                        onOpenSettings = { open(Settings) },
                        onNewApp = { open(NewApp.create()) },
                        onOpenApp = { open(OpenApp.of(it)) },
                    )
                }
                entry<OpenApp> { key ->
                    AppRoute(
                        viewModel =
                            viewModel {
                                AppViewModel(
                                    key.id,
                                    apps,
                                    appGrants,
                                    llmClient,
                                    llmSettings,
                                    fetchClient,
                                    networkLock,
                                )
                            },
                        assets = assets,
                        onBack = { backStack.remove(key) },
                        onChangeApp = { backStack.open(from = key, to = ChangeApp.of(key)) },
                        onFixErrors = { errors ->
                            backStack.open(from = key, to = ChangeApp.of(key, errors))
                        },
                    )
                }
                entry<NewApp> { key ->
                    GenerateRoute(
                        viewModel = viewModel { GenerateViewModel(llmSettings, generator) },
                        onClose = { backStack.remove(key) },
                        onMade = { backStack.replace(key, OpenApp.of(it)) },
                    )
                }
                entry<ChangeApp> { key ->
                    GenerateRoute(
                        viewModel =
                            viewModel {
                                GenerateViewModel(
                                    llmSettings,
                                    generator,
                                    changing = key.app.id,
                                    errors = key.errors,
                                )
                            },
                        onClose = { backStack.remove(key) },
                        // A new opening of the app, so it loads the new version.
                        onMade = { id ->
                            backStack.remove(key)
                            backStack.replace(key.app, OpenApp.of(id))
                        },
                    )
                }
                entry<Settings> { key ->
                    SettingsRoute(
                        viewModel =
                            viewModel { SettingsViewModel(llmSettings, apiKeys, sharedRepo) },
                        onBack = { backStack.remove(key) },
                        onAddProvider = { backStack.open(from = key, to = EditProvider.adding()) },
                        onOpenProvider = {
                            backStack.open(from = key, to = EditProvider.editing(it))
                        },
                        onAddModel = { backStack.open(from = key, to = EditModel.adding()) },
                        onOpenModel = { backStack.open(from = key, to = EditModel.editing(it)) },
                        onOpenSharedRepo = {
                            backStack.open(from = key, to = EditSharedRepo.create())
                        },
                    )
                }
                entry<EditProvider> { key ->
                    ProviderRoute(
                        viewModel =
                            viewModel {
                                ProviderViewModel(key.id, key.isNew, llmSettings, apiKeys)
                            },
                        onClose = { backStack.remove(key) },
                    )
                }
                entry<EditSharedRepo> { key ->
                    SharedRepoRoute(
                        viewModel = viewModel { SharedRepoViewModel(sharedRepo) },
                        onClose = { backStack.remove(key) },
                    )
                }
                entry<EditModel> { key ->
                    ModelRoute(
                        viewModel =
                            viewModel { ModelViewModel(key.id, key.isNew, llmSettings, llmClient) },
                        onClose = { backStack.remove(key) },
                    )
                }
            },
    )
}

/** Only while [from] is on top, so a second tap while a screen opens changes nothing. */
internal fun MutableList<NavKey>.open(from: NavKey, to: NavKey) {
    if (lastOrNull() == from) add(to)
}

/** Puts [to] in place of [from], so Back from [to] skips it. Only while [from] is on the stack. */
internal fun MutableList<NavKey>.replace(from: NavKey, to: NavKey) {
    val index = indexOf(from)
    if (index >= 0) set(index, to)
}
