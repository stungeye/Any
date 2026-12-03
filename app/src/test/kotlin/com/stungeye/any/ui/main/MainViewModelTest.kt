package com.stungeye.any.ui.main

import com.stungeye.any.apps.AppId
import com.stungeye.any.testing.FakeAppStore
import com.stungeye.any.testing.MainDispatcherRule
import com.stungeye.any.testing.testApp
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
        assertEquals(MainUiState.Loading, MainViewModel(store, copySamples = {}).state.value)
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

    private fun TestScope.loaded(copySamples: suspend () -> Unit = {}) =
        MainViewModel(store, copySamples).also { runCurrent() }

    private fun contentOf(viewModel: MainViewModel) = viewModel.state.value as MainUiState.Content

    private fun appsIn(viewModel: MainViewModel) = contentOf(viewModel).apps

    private fun item(id: String, name: String, description: String = "Count things with one tap.") =
        AppItem(AppId(id), name, description)
}
