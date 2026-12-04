package com.stungeye.any.ui.app

import com.stungeye.any.apps.AppId
import com.stungeye.any.runtime.NetworkLock
import com.stungeye.any.runtime.PageDialog
import com.stungeye.any.runtime.PageError
import com.stungeye.any.testing.FakeAppStore
import com.stungeye.any.testing.MainDispatcherRule
import com.stungeye.any.testing.testApp
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModelTest {

    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    private val store = FakeAppStore()

    @Test
    fun state_beforeTheAppIsRead_isLoading() = runTest {
        store.save(testApp(id = "a1"))

        assertEquals(AppUiState.Loading, AppViewModel(AppId("a1"), store, LOCKED).state.value)
    }

    @Test
    fun state_onceRead_runsTheApp() = runTest {
        val app = testApp(id = "a1")
        store.save(app)

        val viewModel = AppViewModel(AppId("a1"), store, LOCKED)
        runCurrent()

        assertEquals(AppUiState.Running(app), viewModel.state.value)
    }

    @Test
    fun state_whenTheAppCannotBeRead_saysSo() = runTest {
        val viewModel = AppViewModel(AppId("missing"), store, LOCKED)
        runCurrent()

        assertEquals(AppUiState.CouldNotOpen, viewModel.state.value)
    }

    @Test
    fun state_untilTheNetworkIsLocked_isLoading() = runTest {
        store.save(testApp(id = "a1"))
        val lock = CompletableDeferred<Boolean>()

        val viewModel = AppViewModel(AppId("a1"), store) { lock.await() }
        runCurrent()

        assertEquals(AppUiState.Loading, viewModel.state.value)
    }

    @Test
    fun state_whenTheNetworkCannotBeLocked_saysSo() = runTest {
        store.save(testApp(id = "a1"))

        val viewModel = AppViewModel(AppId("a1"), store) { false }
        runCurrent()

        assertEquals(AppUiState.CannotKeepOffline, viewModel.state.value)
    }

    @Test
    fun onDialog_showsIt() = runTest {
        val viewModel = running()

        viewModel.onDialog(PageDialog.Confirm("Keep?")) {}

        assertEquals(PageDialog.Confirm("Keep?"), viewModel.running().dialog)
    }

    @Test
    fun answerDialog_answersThePage_andClosesTheDialog() = runTest {
        val viewModel = running()
        val answers = mutableListOf<String?>()
        viewModel.onDialog(PageDialog.Prompt("Name?", "Jo")) { answers += it }

        viewModel.answerDialog("Sam")

        assertEquals(listOf<String?>("Sam"), answers)
        assertNull(viewModel.running().dialog)
    }

    @Test
    fun answerDialog_answersOnlyOnce() = runTest {
        val viewModel = running()
        val answers = mutableListOf<String?>()
        viewModel.onDialog(PageDialog.Alert("Hi")) { answers += it }

        viewModel.answerDialog("")
        viewModel.answerDialog(null)

        assertEquals(listOf<String?>(""), answers)
    }

    @Test
    fun onDialog_whileOneIsOpen_cancelsTheFirst() = runTest {
        val viewModel = running()
        val answers = mutableListOf<String?>()
        viewModel.onDialog(PageDialog.Confirm("First?")) { answers += it }

        viewModel.onDialog(PageDialog.Confirm("Second?")) {}

        assertEquals(listOf<String?>(null), answers)
        assertEquals(PageDialog.Confirm("Second?"), viewModel.running().dialog)
    }

    @Test
    fun onError_showsIt() = runTest {
        val viewModel = running()

        viewModel.onError(ERROR)

        assertEquals(PageErrors(ERROR, count = 1), viewModel.running().errors)
    }

    @Test
    fun onError_again_keepsTheFirst_andCountsThem() = runTest {
        val viewModel = running()

        viewModel.onError(ERROR)
        viewModel.onError(ERROR.copy(message = "Later"))

        assertEquals(PageErrors(ERROR, count = 2), viewModel.running().errors)
    }

    @Test
    fun dismissErrors_hidesThem_andTheNextErrorCountsFromOne() = runTest {
        val viewModel = running()
        viewModel.onError(ERROR)

        viewModel.dismissErrors()
        assertNull(viewModel.running().errors)

        viewModel.onError(ERROR.copy(message = "Later"))
        assertEquals(
            PageErrors(ERROR.copy(message = "Later"), count = 1),
            viewModel.running().errors,
        )
    }

    @Test
    fun onError_beforeTheAppRuns_isIgnored() = runTest {
        val app = testApp(id = "a1")
        store.save(app)
        val viewModel = AppViewModel(AppId("a1"), store, LOCKED)

        viewModel.onError(ERROR)
        runCurrent()

        assertEquals(AppUiState.Running(app), viewModel.state.value)
    }

    @Test
    fun onClosed_cancelsAnOpenDialog_andClearsDialogAndErrors() = runTest {
        val viewModel = running()
        val answers = mutableListOf<String?>()
        viewModel.onDialog(PageDialog.Confirm("Keep?")) { answers += it }
        viewModel.onError(ERROR)

        viewModel.onClosed()

        assertEquals(listOf<String?>(null), answers)
        assertNull(viewModel.running().dialog)
        assertNull(viewModel.running().errors)
    }

    @Test
    fun onCrash_saysTheAppStopped() = runTest {
        val viewModel = running()

        viewModel.onCrash()

        assertEquals(AppUiState.Stopped, viewModel.state.value)
    }

    @Test
    fun onCrash_withADialogOpen_dropsIt() = runTest {
        val viewModel = running()
        val answers = mutableListOf<String?>()
        viewModel.onDialog(PageDialog.Alert("Hi")) { answers += it }

        viewModel.onCrash()
        viewModel.answerDialog("")

        assertEquals(emptyList<String?>(), answers)
    }

    private suspend fun TestScope.running(): AppViewModel {
        store.save(testApp(id = "a1"))
        val viewModel = AppViewModel(AppId("a1"), store, LOCKED)
        runCurrent()
        return viewModel
    }

    private fun AppViewModel.running() = state.value as AppUiState.Running

    private companion object {
        val LOCKED = NetworkLock { true }
        val ERROR = PageError("Uncaught Error: boom", line = 3, column = 5, stack = null)
    }
}
