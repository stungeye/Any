package com.stungeye.any.ui.main

import com.stungeye.any.apps.AppId
import com.stungeye.any.apps.ImportProblem
import com.stungeye.any.apps.ImportResult
import com.stungeye.any.testing.FakeAppStore
import com.stungeye.any.testing.MainDispatcherRule
import com.stungeye.any.testing.testApp
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelTest {

    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    private val store = FakeAppStore()

    @Test
    fun state_beforeTheAppsAreListed_isLoading() = runTest {
        assertEquals(
            MainUiState.Loading,
            MainViewModel(store, copySamples = {}, wipeAppData = {}, importApp = { error("") })
                .state
                .value,
        )
    }

    @Test
    fun state_listsTheStoredApps_withNameAndDescription() = runTest {
        store.save(testApp(id = "a1", name = "Tally", description = "Counts"))
        store.save(testApp(id = "a2", name = "To-do", description = "Lists"))

        val viewModel = loaded()

        assertEquals(
            MainUiState.Content(
                listOf(item("a1", "Tally", "Counts"), item("a2", "To-do", "Lists"))
            ),
            viewModel.state.value,
        )
    }

    @Test
    fun state_withNoApps_isAnEmptyList() = runTest {
        assertEquals(MainUiState.Content(emptyList()), loaded().state.value)
    }

    @Test
    fun state_listsTheSamples_copiedBeforeListing() = runTest {
        val viewModel = loaded(copySamples = { store.save(testApp(name = "Sample")) })

        assertEquals(listOf("Sample"), appsIn(viewModel).map { it.name })
    }

    @Test
    fun state_whenTheSamplesCannotBeCopied_stillListsTheApps() = runTest {
        store.save(testApp(name = "Tally"))

        val viewModel = loaded(copySamples = { throw IOException("disk full") })

        assertEquals(listOf("Tally"), appsIn(viewModel).map { it.name })
    }

    @Test
    fun askToDelete_asksAboutThatApp() = runTest {
        store.save(testApp(id = "a1", name = "Tally", description = "Counts"))
        val viewModel = loaded()

        viewModel.askToDelete(AppId("a1"))

        assertEquals(item("a1", "Tally", "Counts"), contentOf(viewModel).askingToDelete)
    }

    @Test
    fun cancelDelete_stopsAsking_andKeepsTheApp() = runTest {
        store.save(testApp(id = "a1"))
        val viewModel = loaded()
        viewModel.askToDelete(AppId("a1"))

        viewModel.cancelDelete()
        runCurrent()

        assertEquals(null, contentOf(viewModel).askingToDelete)
        assertEquals(listOf(AppId("a1")), store.apps.keys.toList())
    }

    @Test
    fun confirmDelete_deletesTheApp_andStopsAsking() = runTest {
        store.save(testApp(id = "a1", name = "Tally"))
        store.save(testApp(id = "a2", name = "To-do"))
        val viewModel = loaded()
        viewModel.askToDelete(AppId("a1"))

        viewModel.confirmDelete()
        runCurrent()

        assertEquals(listOf(AppId("a2")), store.apps.keys.toList())
        assertEquals(MainUiState.Content(listOf(item("a2", "To-do"))), viewModel.state.value)
    }

    // If Any stops halfway, the app is still listed, so its data is never left without an app.
    @Test
    fun confirmDelete_wipesTheAppsSavedData_whileItsFilesAreStillThere() = runTest {
        store.save(testApp(id = "a1"))
        val wiped = mutableListOf<Pair<AppId, Boolean>>()
        val viewModel = loaded(wipeAppData = { wiped += it to (it in store.apps) })
        viewModel.askToDelete(AppId("a1"))

        viewModel.confirmDelete()
        runCurrent()

        assertEquals(listOf(AppId("a1") to true), wiped)
        assertEquals(emptyList<AppId>(), store.apps.keys.toList())
    }

    // While its data is wiped, the app cannot be opened, or deleted a second time.
    @Test
    fun confirmDelete_takesTheAppOffTheList_whileItsDataIsWiped() = runTest {
        store.save(testApp(id = "a1", name = "Tally"))
        store.save(testApp(id = "a2", name = "To-do"))
        val wipe = CompletableDeferred<Unit>()
        val viewModel = loaded(wipeAppData = { wipe.await() })
        viewModel.askToDelete(AppId("a1"))

        viewModel.confirmDelete()
        runCurrent()

        assertEquals(listOf("To-do"), appsIn(viewModel).map { it.name })
        assertEquals(listOf(AppId("a1"), AppId("a2")), store.apps.keys.toList())
    }

    @Test
    fun confirmDelete_whenAnEarlierDeleteFinishes_keepsTheLaterAppOffTheList() = runTest {
        store.save(testApp(id = "a1", name = "Tally"))
        store.save(testApp(id = "a2", name = "To-do"))
        val wipes =
            mapOf(AppId("a1") to CompletableDeferred<Unit>(), AppId("a2") to CompletableDeferred())
        val viewModel = loaded(wipeAppData = { wipes.getValue(it).await() })
        viewModel.askToDelete(AppId("a1"))
        viewModel.confirmDelete()
        viewModel.askToDelete(AppId("a2"))
        viewModel.confirmDelete()
        runCurrent()

        wipes.getValue(AppId("a1")).complete(Unit)
        runCurrent()

        assertEquals(emptyList<AppItem>(), appsIn(viewModel))
        assertEquals(listOf(AppId("a2")), store.apps.keys.toList())
    }

    // An app's ID is never reused, so data a failed wipe leaves cannot be reached.
    @Test
    fun confirmDelete_whenTheWipeFails_stillDeletesTheApp() = runTest {
        store.save(testApp(id = "a1"))
        val viewModel = loaded(wipeAppData = { throw IllegalStateException("No WebView") })
        viewModel.askToDelete(AppId("a1"))

        viewModel.confirmDelete()
        runCurrent()

        assertEquals(emptyList<AppId>(), store.apps.keys.toList())
        assertEquals(MainUiState.Content(emptyList()), viewModel.state.value)
    }

    @Test
    fun openImport_showsAnEmptyImportForm() = runTest {
        val viewModel = loaded()

        viewModel.openImport()

        assertEquals(ImportForm(), contentOf(viewModel).importForm)
    }

    @Test
    fun import_importsTheTypedUrl() = runTest {
        val urls = mutableListOf<String>()
        val viewModel =
            loaded(
                importApp = {
                    urls += it
                    imported(it)
                }
            )
        viewModel.openImport()

        viewModel.import(URL)
        runCurrent()

        assertEquals(listOf(URL), urls)
    }

    @Test
    fun import_whileWaiting_showsProgress() = runTest {
        val viewModel = loaded(importApp = { awaitCancellation() })
        viewModel.openImport()

        viewModel.import(URL)
        runCurrent()

        assertEquals(ImportForm(inProgress = true), contentOf(viewModel).importForm)
    }

    @Test
    fun import_aSecondTimeWhileWaiting_doesNothing() = runTest {
        var calls = 0
        val viewModel =
            loaded(
                importApp = {
                    calls++
                    awaitCancellation()
                }
            )
        viewModel.openImport()

        viewModel.import(URL)
        viewModel.import(URL)
        runCurrent()

        assertEquals(1, calls)
    }

    @Test
    fun import_thatWorks_closesTheForm_listsTheApp_andSaysWhichAppWasImported() = runTest {
        val viewModel = loaded(importApp = { imported(it) })
        viewModel.openImport()

        viewModel.import(URL)
        runCurrent()

        val content = contentOf(viewModel)
        assertEquals(null, content.importForm)
        assertEquals(listOf("Tally"), content.apps.map { it.name })
        assertEquals(ImportDone("Tally", isUpdate = false), content.imported)
    }

    @Test
    fun import_thatUpdatesAnApp_saysItWasUpdated() = runTest {
        val viewModel = loaded(importApp = { imported(it, isUpdate = true) })
        viewModel.openImport()

        viewModel.import(URL)
        runCurrent()

        assertEquals(ImportDone("Tally", isUpdate = true), contentOf(viewModel).imported)
    }

    @Test
    fun import_thatFails_keepsTheFormOpen_withTheProblem() = runTest {
        val viewModel = loaded(importApp = { ImportResult.Failed(ImportProblem.NOT_FOUND) })
        viewModel.openImport()

        viewModel.import(URL)
        runCurrent()

        assertEquals(ImportForm(problem = ImportProblem.NOT_FOUND), contentOf(viewModel).importForm)
    }

    @Test
    fun import_tryingAgain_hidesTheLastProblem_whileWaiting() = runTest {
        var result: suspend () -> ImportResult = { ImportResult.Failed(ImportProblem.OFFLINE) }
        val viewModel = loaded(importApp = { result() })
        viewModel.openImport()
        viewModel.import(URL)
        runCurrent()
        result = { awaitCancellation() }

        viewModel.import(URL)
        runCurrent()

        assertEquals(ImportForm(inProgress = true), contentOf(viewModel).importForm)
    }

    @Test
    fun cancelImport_closesTheForm() = runTest {
        val viewModel = loaded()
        viewModel.openImport()

        viewModel.cancelImport()

        assertEquals(null, contentOf(viewModel).importForm)
    }

    // The app may be saved by the time the import stops, so the list is read again.
    @Test
    fun cancelImport_whileWaiting_stopsTheImport_andListsWhatWasSaved() = runTest {
        val viewModel =
            loaded(
                importApp = {
                    store.save(testApp(name = "Tally"))
                    awaitCancellation()
                }
            )
        viewModel.openImport()
        viewModel.import(URL)
        runCurrent()

        viewModel.cancelImport()
        runCurrent()

        val content = contentOf(viewModel)
        assertEquals(null, content.importForm)
        assertEquals(null, content.imported)
        assertEquals(listOf("Tally"), content.apps.map { it.name })
    }

    @Test
    fun importedShown_clearsTheMessage() = runTest {
        val viewModel = loaded(importApp = { imported(it) })
        viewModel.openImport()
        viewModel.import(URL)
        runCurrent()

        viewModel.importedShown()

        assertEquals(null, contentOf(viewModel).imported)
    }

    @Test
    fun confirmDelete_thatFinishesWhileImporting_keepsTheImportForm() = runTest {
        store.save(testApp(id = "a1"))
        val viewModel = loaded(importApp = { awaitCancellation() })
        viewModel.askToDelete(AppId("a1"))
        viewModel.confirmDelete()
        viewModel.openImport()
        viewModel.import(URL)

        runCurrent()

        assertEquals(ImportForm(inProgress = true), contentOf(viewModel).importForm)
        assertEquals(emptyList<AppItem>(), appsIn(viewModel))
    }

    // Such as an app made on the New app screen, which leaves this screen's ViewModel alive.
    @Test
    fun refresh_listsTheAppsSavedSinceTheLastList() = runTest {
        val viewModel = loaded()
        store.save(testApp(id = "a1", name = "Tally"))

        viewModel.refresh()
        runCurrent()

        assertEquals(listOf(item("a1", "Tally")), appsIn(viewModel))
    }

    @Test
    fun refresh_beforeTheSamplesAreCopied_listsOnlyAfter() = runTest {
        val copied = CompletableDeferred<Unit>()
        val viewModel =
            MainViewModel(store, { copied.await() }, wipeAppData = {}, importApp = { error("") })

        viewModel.refresh()
        runCurrent()
        assertEquals(MainUiState.Loading, viewModel.state.value)

        store.save(testApp(id = "a1", name = "Sample"))
        copied.complete(Unit)
        runCurrent()
        assertEquals(listOf(item("a1", "Sample")), appsIn(viewModel))
    }

    private fun TestScope.loaded(
        copySamples: suspend () -> Unit = {},
        wipeAppData: suspend (AppId) -> Unit = {},
        importApp: suspend (String) -> ImportResult = { error("Not expected") },
    ) = MainViewModel(store, copySamples, wipeAppData, importApp).also { runCurrent() }

    /** Saves an app named Tally, as an import would. */
    private suspend fun imported(url: String, isUpdate: Boolean = false): ImportResult {
        val app = testApp(name = "Tally", sourceUrl = url)
        store.save(app)
        return ImportResult.Imported(app.info, isUpdate)
    }

    private fun contentOf(viewModel: MainViewModel) = viewModel.state.value as MainUiState.Content

    private fun appsIn(viewModel: MainViewModel) = contentOf(viewModel).apps

    private fun item(id: String, name: String, description: String = "Count things with one tap.") =
        AppItem(AppId(id), name, description)

    private companion object {
        const val URL = "https://github.com/owner/repo/tree/main/tally"
    }
}
