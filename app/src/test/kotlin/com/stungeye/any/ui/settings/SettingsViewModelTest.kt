package com.stungeye.any.ui.settings

import com.stungeye.any.testing.FakeLlm
import com.stungeye.any.testing.MainDispatcherRule
import com.stungeye.any.testing.TEST_KEY
import com.stungeye.any.testing.testProvider
import com.stungeye.llm.ProviderId
import com.stungeye.llm.SettingsSnapshot
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    private val llm = FakeLlm()

    @Test
    fun state_beforeTheSettingsAreRead_isLoading() = runTest {
        assertEquals(SettingsUiState.Loading, viewModel().state.value)
    }

    @Test
    fun state_withNoProviders_isEmptyContent() = runTest {
        val viewModel = viewModel()

        watch(viewModel)

        assertEquals(EMPTY, viewModel.state.value)
    }

    @Test
    fun state_listsProvidersInOrder_andWhetherEachHasAKey() = runTest {
        llm.add(testProvider(id = "p1", name = "Gemini"), key = TEST_KEY)
        llm.add(testProvider(id = "p2", name = "Claude"))
        val viewModel = viewModel()

        watch(viewModel)

        assertEquals(
            listOf(
                ProviderItem(ProviderId("p1"), "Gemini", hasKey = true),
                ProviderItem(ProviderId("p2"), "Claude", hasKey = false),
            ),
            providersIn(viewModel),
        )
    }

    @Test
    fun state_whenAProviderIsAdded_listsIt() = runTest {
        val viewModel = viewModel()
        watch(viewModel)

        llm.add(testProvider(name = "Gemini"))
        runCurrent()

        assertEquals(listOf("Gemini"), providersIn(viewModel).map { it.name })
    }

    // Saving a key does not change the settings, so only coming back can show it.
    @Test
    fun state_whenTheScreenComesBack_checksKeysAgain() = runTest {
        llm.add(testProvider())
        val viewModel = viewModel()
        watch(viewModel).cancel()
        runCurrent()

        llm.savedKeys[ProviderId("p1")] = TEST_KEY
        watch(viewModel)

        assertEquals(listOf(true), providersIn(viewModel).map { it.hasKey })
    }

    // Rather than show the list as it was, which may be out of date.
    @Test
    fun state_whenTheScreenIsLeft_goesBackToLoading() = runTest {
        llm.add(testProvider())
        val viewModel = viewModel()
        watch(viewModel).cancel()

        runCurrent()

        assertEquals(SettingsUiState.Loading, viewModel.state.value)
    }

    @Test
    fun state_whenSettingsStartedOver_saysSo() = runTest {
        llm.snapshot.value = SettingsSnapshot(startedOver = true)
        val viewModel = viewModel()

        watch(viewModel)

        assertEquals(EMPTY.copy(startedOver = true), viewModel.state.value)
    }

    @Test
    fun state_whenSettingsCannotBeRead_isLoadFailed() = runTest {
        llm.readFails = true
        val viewModel = viewModel()

        watch(viewModel)

        assertEquals(SettingsUiState.LoadFailed, viewModel.state.value)
    }

    @Test
    fun state_afterAFailedRead_readsAgainWhenTheScreenComesBack() = runTest {
        llm.readFails = true
        val viewModel = viewModel()
        watch(viewModel).cancel()
        runCurrent()

        llm.readFails = false
        watch(viewModel)

        assertEquals(EMPTY, viewModel.state.value)
    }

    private fun viewModel() = SettingsViewModel(llm.settings, llm.keys)

    /** Collects the state, as the screen does while it is showing. */
    private fun TestScope.watch(viewModel: SettingsViewModel) =
        backgroundScope.launch { viewModel.state.collect {} }.also { runCurrent() }

    private fun providersIn(viewModel: SettingsViewModel) =
        (viewModel.state.value as SettingsUiState.Content).providers

    private companion object {
        val EMPTY = SettingsUiState.Content(emptyList(), startedOver = false)
    }
}
