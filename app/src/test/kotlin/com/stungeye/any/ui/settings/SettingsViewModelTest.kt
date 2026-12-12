package com.stungeye.any.ui.settings

import com.stungeye.any.apps.SavedRepo
import com.stungeye.any.testing.FakeLlm
import com.stungeye.any.testing.FakeSharedRepo
import com.stungeye.any.testing.MainDispatcherRule
import com.stungeye.any.testing.TEST_KEY
import com.stungeye.any.testing.TEST_REPO
import com.stungeye.any.testing.TEST_TOKEN
import com.stungeye.any.testing.testModel
import com.stungeye.any.testing.testProvider
import com.stungeye.llm.Effort
import com.stungeye.llm.ProviderId
import com.stungeye.llm.ProviderType
import com.stungeye.llm.SavedModelId
import com.stungeye.llm.SettingsSnapshot
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    private val llm = FakeLlm()
    private val sharedRepo = FakeSharedRepo()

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

    // Models

    @Test
    fun state_listsModelsInOrder_withTheirProviderAndEffort_andTheDefault() = runTest {
        llm.add(testProvider(id = "p1", name = "Gemini"))
        llm.add(testProvider(id = "p2", name = "Claude", type = ProviderType.CLAUDE))
        llm.addModel(testModel(id = "m1", providerId = "p1", name = "Fast"))
        llm.addModel(testModel(id = "m2", providerId = "p2", name = "Deep", effort = Effort.MAX))
        val viewModel = viewModel()

        watch(viewModel)

        assertEquals(
            listOf(
                ModelItem(SavedModelId("m1"), "Fast", "Gemini", Effort.MODEL_DEFAULT, true),
                ModelItem(SavedModelId("m2"), "Deep", "Claude", Effort.MAX, false),
            ),
            contentOf(viewModel).models,
        )
    }

    @Test
    fun chooseDefault_makesThatModelTheDefault() = runTest {
        llm.add(testProvider())
        llm.addModel(testModel(id = "m1"))
        llm.addModel(testModel(id = "m2"))
        val viewModel = viewModel()
        watch(viewModel)

        viewModel.chooseDefault(SavedModelId("m2"))
        runCurrent()

        assertEquals(SavedModelId("m2"), llm.snapshot.value.defaultModelId)
        assertEquals(listOf(false, true), contentOf(viewModel).models.map { it.isDefault })
    }

    @Test
    fun chooseDefault_whenItCannotBeStored_saysSo() = runTest {
        llm.add(testProvider())
        llm.addModel(testModel(id = "m1"))
        llm.addModel(testModel(id = "m2"))
        llm.chooseDefaultFails = true
        val viewModel = viewModel()
        watch(viewModel)

        viewModel.chooseDefault(SavedModelId("m2"))
        runCurrent()

        assertTrue(contentOf(viewModel).defaultNotChosen)
        assertEquals(listOf(true, false), contentOf(viewModel).models.map { it.isDefault })
    }

    @Test
    fun chooseDefault_afterAFailure_clearsItWhenTheScreenComesBack() = runTest {
        llm.add(testProvider())
        llm.addModel(testModel(id = "m1"))
        llm.chooseDefaultFails = true
        val viewModel = viewModel()
        val watching = watch(viewModel)
        viewModel.chooseDefault(SavedModelId("m1"))
        runCurrent()
        watching.cancel()
        runCurrent()

        watch(viewModel)

        assertFalse(contentOf(viewModel).defaultNotChosen)
    }

    @Test
    fun chooseDefault_again_clearsTheOldFailure() = runTest {
        llm.add(testProvider())
        llm.addModel(testModel(id = "m1"))
        llm.chooseDefaultFails = true
        val viewModel = viewModel()
        watch(viewModel)
        viewModel.chooseDefault(SavedModelId("m1"))
        runCurrent()

        llm.chooseDefaultFails = false
        viewModel.chooseDefault(SavedModelId("m1"))
        runCurrent()

        assertFalse(contentOf(viewModel).defaultNotChosen)
    }

    // Shared repo

    @Test
    fun state_showsTheSharedRepo_andReadsItAgainWhenTheScreenComesBack() = runTest {
        val viewModel = viewModel()
        watch(viewModel).cancel()
        runCurrent()

        sharedRepo.folder = TEST_REPO
        sharedRepo.token = TEST_TOKEN
        watch(viewModel)

        assertEquals(SavedRepo(TEST_REPO, hasToken = true), contentOf(viewModel).sharedRepo)
    }

    private fun viewModel() = SettingsViewModel(llm.settings, llm.keys, sharedRepo)

    /** Collects the state, as the screen does while it is showing. */
    private fun TestScope.watch(viewModel: SettingsViewModel) =
        backgroundScope.launch { viewModel.state.collect {} }.also { runCurrent() }

    private fun contentOf(viewModel: SettingsViewModel) =
        viewModel.state.value as SettingsUiState.Content

    private fun providersIn(viewModel: SettingsViewModel) = contentOf(viewModel).providers

    private companion object {
        val EMPTY = SettingsUiState.Content(emptyList(), startedOver = false)
    }
}
