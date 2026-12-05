package com.stungeye.any.ui.model

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.stungeye.any.testing.FakeLlm
import com.stungeye.any.testing.MainDispatcherRule
import com.stungeye.any.testing.testModel
import com.stungeye.any.testing.testProvider
import com.stungeye.llm.Effort
import com.stungeye.llm.LlmError
import com.stungeye.llm.LlmEvent
import com.stungeye.llm.LlmMessage
import com.stungeye.llm.LlmRequest
import com.stungeye.llm.LlmRole
import com.stungeye.llm.ProviderType
import com.stungeye.llm.SavedModel
import com.stungeye.llm.SavedModelId
import com.stungeye.llm.SavedModelProblem
import com.stungeye.llm.StopReason
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ModelViewModelTest {

    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    private val llm = FakeLlm()
    private val gemini = testProvider(id = "p1", name = "Gemini")
    private val claude = testProvider(id = "p2", name = "Claude", type = ProviderType.CLAUDE)
    private val fast = testModel(id = "m1", providerId = "p1", name = "Fast")

    // Opening

    @Test
    fun newModel_beforeProvidersAreRead_isLoading() = runTest {
        llm.add(gemini)

        val viewModel = ModelViewModel(NEW_ID, isNew = true, llm.settings, llm.client)

        assertEquals(ModelUiState.Loading, viewModel.state.value)
    }

    @Test
    fun newModel_offersEverySavedProvider_andPicksTheFirst() = runTest {
        llm.add(gemini)
        llm.add(claude)

        val form = adding().form

        assertEquals(listOf(gemini, claude), form.providers)
        assertEquals(gemini, form.provider)
    }

    @Test
    fun newModel_startsEmpty_withModelDefaultEffort_andTheUsualTokenLimit() = runTest {
        llm.add(gemini)

        val form = adding().form

        assertEquals("", form.name)
        assertEquals("", form.providerModelId)
        assertEquals(Effort.MODEL_DEFAULT, form.effort)
        assertEquals("16000", form.tokenLimit)
        assertNull(form.saved)
    }

    @Test
    fun newModel_withNoProviders_isDone() = runTest {
        assertEquals(ModelUiState.Done, adding().state.value)
    }

    @Test
    fun newModel_whenSettingsCannotBeRead_isLoadFailed() = runTest {
        llm.readFails = true

        assertEquals(ModelUiState.LoadFailed, adding().state.value)
    }

    @Test
    fun savedModel_fillsInTheForm() = runTest {
        llm.add(gemini)
        val model = fast.copy(effort = Effort.HIGH, tokenLimit = 2000)
        llm.addModel(model)

        val form = editing().form

        assertEquals(
            ModelUiState.Form(
                providers = listOf(gemini),
                provider = gemini,
                saved = model,
                name = model.name,
                providerModelId = model.providerModelId,
                effort = Effort.HIGH,
                tokenLimit = "2000",
            ),
            form,
        )
    }

    // Only a hand-edited file, or a later change to the type's choices, can hold one.
    @Test
    fun savedModel_withAnEffortItsTypeLacks_opensWithModelDefault_asAnUnsavedChange() = runTest {
        llm.add(claude)
        llm.addModel(testModel(id = "m1", providerId = "p2", effort = Effort.NONE))

        val form = editing().form

        assertEquals(Effort.MODEL_DEFAULT, form.effort)
        assertTrue(form.hasUnsavedChanges)
    }

    @Test
    fun savedModel_withAnEffortItsTypeLacks_savesModelDefault() = runTest {
        llm.add(claude)
        llm.addModel(testModel(id = "m1", providerId = "p2", effort = Effort.NONE))
        val viewModel = editing()

        save(viewModel)

        assertEquals(Effort.MODEL_DEFAULT, llm.snapshot.value.models.single().effort)
        assertEquals(ModelUiState.Done, viewModel.state.value)
    }

    @Test
    fun savedModel_offersOnlyItsOwnProvider() = runTest {
        llm.add(gemini)
        llm.add(claude)
        llm.addModel(fast)

        assertEquals(listOf(gemini), editing().form.providers)
    }

    @Test
    fun savedModel_noLongerThere_isDone() = runTest {
        llm.add(gemini)

        assertEquals(ModelUiState.Done, editing().state.value)
    }

    // Typing

    @Test
    fun typing_changesTheForm() = runTest {
        llm.add(gemini)
        val viewModel = adding()

        viewModel.changeName("Fast")
        viewModel.changeProviderModelId("gemini-flash")
        viewModel.changeEffort(Effort.LOW)
        viewModel.changeTokenLimit("2000")

        assertEquals("Fast", viewModel.form.name)
        assertEquals("gemini-flash", viewModel.form.providerModelId)
        assertEquals(Effort.LOW, viewModel.form.effort)
        assertEquals("2000", viewModel.form.tokenLimit)
    }

    @Test
    fun effortChoices_followTheProvidersType() = runTest {
        llm.add(gemini)
        llm.add(claude)
        val viewModel = adding()
        assertEquals(Effort.entries, viewModel.form.effortChoices)

        viewModel.changeProvider(claude.id)

        assertEquals(ProviderType.CLAUDE.effortChoices, viewModel.form.effortChoices)
    }

    @Test
    fun pickingAProvider_thatLacksTheEffort_goesBackToModelDefault() = runTest {
        llm.add(gemini)
        llm.add(claude)
        val viewModel = adding()
        viewModel.changeEffort(Effort.MINIMAL)

        viewModel.changeProvider(claude.id)

        assertEquals(claude, viewModel.form.provider)
        assertEquals(Effort.MODEL_DEFAULT, viewModel.form.effort)
    }

    @Test
    fun pickingAProvider_thatHasTheEffort_keepsIt() = runTest {
        llm.add(gemini)
        llm.add(claude)
        val viewModel = adding()
        viewModel.changeEffort(Effort.HIGH)

        viewModel.changeProvider(claude.id)

        assertEquals(Effort.HIGH, viewModel.form.effort)
    }

    @Test
    fun pickingAnEffort_theProviderLacks_doesNothing() = runTest {
        llm.add(claude)
        val viewModel = adding()

        viewModel.changeEffort(Effort.NONE)

        assertEquals(Effort.MODEL_DEFAULT, viewModel.form.effort)
    }

    @Test
    fun savedModel_keepsItsProvider() = runTest {
        llm.add(gemini)
        llm.add(claude)
        llm.addModel(fast)
        val viewModel = editing()

        viewModel.changeProvider(claude.id)

        assertEquals(gemini, viewModel.form.provider)
    }

    // Saving

    @Test
    fun save_newModel_storesIt_trimmed_andIsDone() = runTest {
        llm.add(gemini)
        llm.add(claude)
        val viewModel = adding()
        viewModel.changeProvider(claude.id)
        viewModel.changeName(" Deep ")
        viewModel.changeProviderModelId(" claude-opus\n")
        viewModel.changeEffort(Effort.MAX)
        viewModel.changeTokenLimit(" 32000 ")

        save(viewModel)

        assertEquals(
            listOf(SavedModel(NEW_ID, claude.id, "claude-opus", "Deep", Effort.MAX, 32_000)),
            llm.snapshot.value.models,
        )
        assertEquals(ModelUiState.Done, viewModel.state.value)
    }

    @Test
    fun save_savedModel_replacesIt_inItsPlace() = runTest {
        llm.add(gemini)
        llm.addModel(fast)
        llm.addModel(testModel(id = "m2", name = "Other"))
        val viewModel = editing()
        viewModel.changeName("Faster")

        save(viewModel)

        assertEquals(listOf("Faster", "Other"), llm.snapshot.value.models.map { it.name })
    }

    // A new model can be saved before Android kills the app, and its form reopens with isNew.
    @Test
    fun newModel_alreadyStored_opensAsSaved_withItsProviderFixed() = runTest {
        llm.add(gemini)
        llm.add(claude)
        val onClaude = fast.copy(providerId = claude.id)
        llm.addModel(onClaude)
        val viewModel = ModelViewModel(fast.id, isNew = true, llm.settings, llm.client)
        runCurrent()
        assertEquals(onClaude, viewModel.form.saved)

        viewModel.changeProvider(gemini.id)
        viewModel.changeName("Again")
        save(viewModel)

        assertEquals(listOf(onClaude.copy(name = "Again")), llm.snapshot.value.models)
        assertEquals(ModelUiState.Done, viewModel.state.value)
    }

    // Invalid input

    @Test
    fun save_withEmptyFields_saysWhy_andStoresNothing() = runTest {
        llm.add(gemini)
        val viewModel = adding()
        viewModel.changeTokenLimit("0")

        save(viewModel)

        assertEquals(SavedModelProblem.entries.toSet(), viewModel.form.problems)
        assertEquals(0, llm.changes)
    }

    @Test
    fun save_withATokenLimitThatIsNotANumber_saysWhy() = runTest {
        llm.add(gemini)
        val viewModel = addingValid()
        viewModel.changeTokenLimit("16,000")

        save(viewModel)

        assertEquals(setOf(SavedModelProblem.TOKEN_LIMIT_NOT_POSITIVE), viewModel.form.problems)
        assertEquals(0, llm.changes)
    }

    @Test
    fun changingAField_clearsOnlyItsProblem() = runTest {
        llm.add(gemini)
        val viewModel = adding()
        viewModel.changeTokenLimit("")
        save(viewModel)

        viewModel.changeName("Fast")
        assertEquals(
            setOf(
                SavedModelProblem.PROVIDER_MODEL_ID_EMPTY,
                SavedModelProblem.TOKEN_LIMIT_NOT_POSITIVE,
            ),
            viewModel.form.problems,
        )
        viewModel.changeProviderModelId("gemini-flash")
        assertEquals(setOf(SavedModelProblem.TOKEN_LIMIT_NOT_POSITIVE), viewModel.form.problems)
        viewModel.changeTokenLimit("1")
        assertEquals(emptySet<SavedModelProblem>(), viewModel.form.problems)
    }

    @Test
    fun save_whenItCannotBeStored_saysSo_andKeepsWhatWasTyped() = runTest {
        llm.add(gemini)
        llm.saveModelFails = true
        val viewModel = addingValid()

        save(viewModel)

        assertEquals(ModelFailure.NOT_SAVED, viewModel.form.failure)
        assertEquals("Fast", viewModel.form.name)
        assertFalse(viewModel.form.isBusy)
    }

    @Test
    fun save_again_clearsTheOldFailure() = runTest {
        llm.add(gemini)
        llm.saveModelFails = true
        val viewModel = addingValid()
        save(viewModel)

        viewModel.changeName("")
        save(viewModel)

        assertNull(viewModel.form.failure)
    }

    // While busy

    @Test
    fun whileSaving_isBusy_andASecondSaveDoesNothing() = runTest {
        llm.add(gemini)
        llm.gate = CompletableDeferred()
        val viewModel = addingValid()
        save(viewModel)
        assertTrue(viewModel.form.isBusy)

        save(viewModel)

        assertEquals(1, llm.changes)
    }

    @Test
    fun whileSaving_typingDoesNothing() = runTest {
        llm.add(gemini)
        llm.gate = CompletableDeferred()
        val viewModel = addingValid()
        save(viewModel)
        val before = viewModel.form

        viewModel.changeName("Other")
        viewModel.changeProviderModelId("other")
        viewModel.changeEffort(Effort.HIGH)
        viewModel.changeTokenLimit("1")

        assertEquals(before, viewModel.form)
    }

    // Deleting

    @Test
    fun delete_asksFirst() = runTest {
        llm.add(gemini)
        llm.addModel(fast)
        val viewModel = editing()

        viewModel.askToDelete()
        runCurrent()

        assertTrue(viewModel.form.askingToDelete)
        assertEquals(listOf(fast), llm.snapshot.value.models)
    }

    @Test
    fun delete_answerNo_deletesNothing() = runTest {
        llm.add(gemini)
        llm.addModel(fast)
        val viewModel = editing()

        viewModel.askToDelete()
        viewModel.answerNo()
        runCurrent()

        assertFalse(viewModel.form.askingToDelete)
        assertEquals(0, llm.changes)
    }

    @Test
    fun delete_answerYes_deletesIt_andIsDone() = runTest {
        llm.add(gemini)
        llm.addModel(fast)
        llm.addModel(testModel(id = "m2"))
        val viewModel = editing()

        viewModel.askToDelete()
        viewModel.answerYes()
        runCurrent()

        assertEquals(listOf("m2"), llm.snapshot.value.models.map { it.id.value })
        assertEquals(ModelUiState.Done, viewModel.state.value)
    }

    @Test
    fun delete_whenItFails_saysSo() = runTest {
        llm.add(gemini)
        llm.addModel(fast)
        llm.deleteModelFails = true
        val viewModel = editing()

        viewModel.askToDelete()
        viewModel.answerYes()
        runCurrent()

        assertEquals(ModelFailure.NOT_DELETED, viewModel.form.failure)
        assertFalse(viewModel.form.isBusy)
        assertFalse(viewModel.form.askingToDelete)
    }

    @Test
    fun answerYes_withoutAsking_deletesNothing() = runTest {
        llm.add(gemini)
        llm.addModel(fast)
        val viewModel = editing()

        viewModel.answerYes()
        runCurrent()

        assertEquals(0, llm.changes)
    }

    // Testing

    @Test
    fun test_isOnlyForASavedModel() = runTest {
        llm.add(gemini)
        val viewModel = addingValid()
        assertFalse(viewModel.form.canTest)

        viewModel.test()
        runCurrent()

        assertEquals(emptyList<LlmRequest>(), llm.requests)
    }

    @Test
    fun test_sendsTheTestPrompt_toTheSavedModel() = runTest {
        testing()

        val user = LlmMessage(LlmRole.USER, ModelViewModel.TEST_PROMPT)
        assertEquals(listOf(LlmRequest(fast.id, system = "", listOf(user))), llm.requests)
    }

    @Test
    fun test_streamsTheReply() = runTest {
        val viewModel = testing()

        reply(LlmEvent.Text("Hel"), LlmEvent.Text("lo"))

        assertEquals(TestRun(reply = "Hello"), viewModel.form.test)
    }

    @Test
    fun test_whenDone_saysSo_withTheTokenCounts() = runTest {
        val viewModel = testing()

        reply(LlmEvent.Text("Hello"), LlmEvent.Done(StopReason.END, 12, 30))

        assertEquals(
            TestRun("Hello", TestEnd.Finished(StopReason.END, 12, 30)),
            viewModel.form.test,
        )
        assertEquals(0, llm.openCalls)
    }

    @Test
    fun test_whenItFails_keepsTheReply_andSaysWhy_forEachError() = runTest {
        llm.add(gemini)
        llm.addModel(fast)
        val viewModel = editing()

        LlmError.entries.forEach { error ->
            viewModel.test()
            runCurrent()
            reply(LlmEvent.Text("Part"), LlmEvent.Failed(error, "The provider's words"))

            assertEquals(
                TestRun("Part", TestEnd.Failed(error, "The provider's words")),
                viewModel.form.test,
            )
        }
    }

    @Test
    fun test_again_startsAFreshReply() = runTest {
        val viewModel = testing()
        reply(LlmEvent.Text("Hello"), LlmEvent.Done(StopReason.END, null, null))

        viewModel.test()
        runCurrent()

        assertEquals(TestRun(), viewModel.form.test)
        assertEquals(2, llm.requests.size)
    }

    @Test
    fun whileTesting_aSecondTestDoesNothing() = runTest {
        val viewModel = testing()

        viewModel.test()
        runCurrent()

        assertEquals(1, llm.requests.size)
        assertFalse(viewModel.form.canTest)
    }

    @Test
    fun stop_cancelsTheCall_keepsTheReply_andSaysStopped() = runTest {
        val viewModel = testing()
        reply(LlmEvent.Text("Hel"))

        viewModel.stopTest()
        runCurrent()

        assertEquals(TestRun("Hel", TestEnd.Stopped), viewModel.form.test)
        assertEquals(0, llm.openCalls)
    }

    @Test
    fun stop_afterTheReplyEnded_changesNothing() = runTest {
        val viewModel = testing()
        reply(LlmEvent.Done(StopReason.END, 1, 2))

        viewModel.stopTest()
        runCurrent()

        assertEquals(TestRun(end = TestEnd.Finished(StopReason.END, 1, 2)), viewModel.form.test)
    }

    @Test
    fun leaving_cancelsTheCall() = runTest {
        llm.add(gemini)
        llm.addModel(fast)
        val store = ViewModelStore()
        val factory = viewModelFactory {
            initializer { ModelViewModel(fast.id, isNew = false, llm.settings, llm.client) }
        }
        val viewModel = ViewModelProvider.create(store, factory)[ModelViewModel::class]
        runCurrent()
        viewModel.test()
        runCurrent()
        assertEquals(1, llm.openCalls)

        store.clear()
        runCurrent()

        assertEquals(0, llm.openCalls)
    }

    @Test
    fun canTest_aSavedModel_untilTheFormIsChanged() = runTest {
        llm.add(gemini)
        llm.addModel(fast)
        val viewModel = editing()
        assertTrue(viewModel.form.canTest)
        assertFalse(viewModel.form.hasUnsavedChanges)

        viewModel.changeName("Faster")
        assertFalse(viewModel.form.canTest)
        assertTrue(viewModel.form.hasUnsavedChanges)

        // Save would store the same model.
        viewModel.changeName(" Fast ")
        assertTrue(viewModel.form.canTest)
    }

    @Test
    fun test_withUnsavedChanges_doesNothing() = runTest {
        llm.add(gemini)
        llm.addModel(fast)
        val viewModel = editing()
        viewModel.changeEffort(Effort.HIGH)

        viewModel.test()
        runCurrent()

        assertEquals(0, llm.requests.size)
        assertNull(viewModel.form.test)
    }

    @Test
    fun aFailedSave_keepsWhatTheTestDidMeanwhile() = runTest {
        val viewModel = testing()
        viewModel.changeName("Faster")
        llm.saveModelFails = true
        val gate = CompletableDeferred<Unit>().also { llm.gate = it }
        save(viewModel)

        reply(LlmEvent.Text("Hi"), LlmEvent.Done(StopReason.END, 1, 2))
        gate.complete(Unit)
        runCurrent()

        assertEquals(TestRun("Hi", TestEnd.Finished(StopReason.END, 1, 2)), viewModel.form.test)
        assertEquals(ModelFailure.NOT_SAVED, viewModel.form.failure)
        assertEquals("Faster", viewModel.form.name)
        assertFalse(viewModel.form.isBusy)
    }

    @Test
    fun aFailedDelete_keepsAStopTappedMeanwhile() = runTest {
        val viewModel = testing()
        reply(LlmEvent.Text("Hel"))
        llm.deleteModelFails = true
        val gate = CompletableDeferred<Unit>().also { llm.gate = it }
        viewModel.askToDelete()
        viewModel.answerYes()
        runCurrent()

        viewModel.stopTest()
        gate.complete(Unit)
        runCurrent()

        assertEquals(TestRun("Hel", TestEnd.Stopped), viewModel.form.test)
        assertEquals(ModelFailure.NOT_DELETED, viewModel.form.failure)
        assertEquals(0, llm.openCalls)
    }

    @Test
    fun whileSaving_cannotTest() = runTest {
        llm.add(gemini)
        llm.addModel(fast)
        llm.gate = CompletableDeferred()
        val viewModel = editing()

        save(viewModel)

        assertTrue(viewModel.form.isBusy)
        assertFalse(viewModel.form.canTest)
    }

    private fun TestScope.adding() =
        ModelViewModel(NEW_ID, isNew = true, llm.settings, llm.client).also { runCurrent() }

    private fun TestScope.addingValid() =
        adding().apply {
            changeName("Fast")
            changeProviderModelId("gemini-flash")
        }

    private fun TestScope.editing() =
        ModelViewModel(fast.id, isNew = false, llm.settings, llm.client).also { runCurrent() }

    private fun TestScope.save(viewModel: ModelViewModel) {
        viewModel.save()
        runCurrent()
    }

    /** A saved model, with Test tapped. */
    private fun TestScope.testing(): ModelViewModel {
        llm.add(gemini)
        llm.addModel(fast)
        return editing().apply {
            test()
            runCurrent()
        }
    }

    private suspend fun TestScope.reply(vararg events: LlmEvent) {
        events.forEach { llm.replies.send(it) }
        runCurrent()
    }

    private val ModelViewModel.form
        get() = state.value as ModelUiState.Form

    private companion object {
        val NEW_ID = SavedModelId("new")
    }
}
