package com.stungeye.any.ui.app

import com.stungeye.any.apps.AppId
import com.stungeye.any.testing.FakeAppStore
import com.stungeye.any.testing.MainDispatcherRule
import com.stungeye.any.testing.testApp
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModelTest {

    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    private val store = FakeAppStore()

    @Test
    fun state_beforeTheAppIsRead_isLoading() = runTest {
        store.save(testApp(id = "a1"))

        assertEquals(AppUiState.Loading, AppViewModel(AppId("a1"), store).state.value)
    }

    @Test
    fun state_onceRead_runsTheApp() = runTest {
        val app = testApp(id = "a1")
        store.save(app)

        val viewModel = AppViewModel(AppId("a1"), store)
        runCurrent()

        assertEquals(AppUiState.Running(app), viewModel.state.value)
    }

    @Test
    fun state_whenTheAppCannotBeRead_saysSo() = runTest {
        val viewModel = AppViewModel(AppId("missing"), store)
        runCurrent()

        assertEquals(AppUiState.CouldNotOpen, viewModel.state.value)
    }
}
