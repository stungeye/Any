package com.stungeye.any.ui.generate

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.stungeye.any.apps.AppId
import com.stungeye.any.generator.Generator
import com.stungeye.any.generator.MakeFailure
import com.stungeye.any.runtime.PageError
import com.stungeye.any.testing.FakeAppStore
import com.stungeye.any.testing.FakeLlm
import com.stungeye.any.testing.MainDispatcherRule
import com.stungeye.any.testing.NEW_APP_REPLY
import com.stungeye.any.testing.testApp
import com.stungeye.any.testing.testModel
import com.stungeye.any.testing.testProvider
import com.stungeye.llm.LlmError
import com.stungeye.llm.LlmEvent
import com.stungeye.llm.LlmMessage
import com.stungeye.llm.LlmRole
import com.stungeye.llm.SavedModelId
import com.stungeye.llm.StopReason
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GenerateViewModelTest {

    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    private val llm = FakeLlm().apply { add(testProvider()) }
    private val store = FakeAppStore()
    private val viewModels = ViewModelStore()

    @Test
    fun state_beforeTheSettingsAreRead_isLoading() = runWithViewModels {
        assertEquals(GenerateUiState.Loading, newViewModel().state.value)
    }

    @Test
    fun state_withUnreadableSettings_isLoadFailed() = runWithViewModels {
        llm.readFails = true

        assertEquals(GenerateUiState.LoadFailed, loaded().state.value)
    }

    @Test
    fun form_withNoSavedModels_hasNoneToPick_andCannotMake() = runWithViewModels {
        val viewModel = loaded()
        viewModel.changeDescription("A focus timer.")

        val form = viewModel.form()
        assertEquals(emptyList<Any>(), form.models)
        assertEquals(null, form.picked)
        assertFalse(form.canMake)
    }

    @Test
    fun form_picksTheDefaultModel_toStart() = runWithViewModels {
        llm.addModel(testModel(id = "m1", name = "Fast"))
        llm.addModel(testModel(id = "m2", name = "Smart"))
        llm.snapshot.value = llm.snapshot.value.copy(defaultModelId = SavedModelId("m2"))

        val form = loaded().form()

        assertEquals(listOf("Fast", "Smart"), form.models.map { it.name })
        assertEquals(SavedModelId("m2"), form.picked)
    }

    @Test
    fun form_withNoDefault_picksTheFirstModel() = runWithViewModels {
        llm.addModel(testModel(id = "m1"))
        llm.addModel(testModel(id = "m2"))
        llm.snapshot.value = llm.snapshot.value.copy(defaultModelId = null)

        assertEquals(SavedModelId("m1"), loaded().form().picked)
    }

    @Test
    fun pickModel_changesThePickedModel() = runWithViewModels {
        llm.addModel(testModel(id = "m1"))
        llm.addModel(testModel(id = "m2"))
        val viewModel = loaded()

        viewModel.pickModel(SavedModelId("m2"))

        assertEquals(SavedModelId("m2"), viewModel.form().picked)
    }

    @Test
    fun make_withABlankDescription_doesNothing() = runWithViewModels {
        llm.addModel(testModel())
        val viewModel = loaded()
        viewModel.changeDescription("  ")

        viewModel.make()
        runCurrent()

        assertFalse(viewModel.form().isMaking)
        assertEquals(0, llm.requests.size)
    }

    @Test
    fun make_sendsTheDescription_toThePickedModel() = runWithViewModels {
        llm.addModel(testModel(id = "m1"))
        llm.addModel(testModel(id = "m2"))
        val viewModel = ready()
        viewModel.pickModel(SavedModelId("m2"))

        viewModel.make()
        runCurrent()

        val request = llm.requests.single()
        assertEquals(SavedModelId("m2"), request.modelId)
        assertEquals(listOf(LlmMessage(LlmRole.USER, "A focus timer.")), request.messages)
    }

    @Test
    fun making_showsAboutAQuarterOfTheCharactersAsTokens() = runWithViewModels {
        val viewModel = ready(model = true)

        viewModel.make()
        llm.replies.send(LlmEvent.Text("a".repeat(41)))
        runCurrent()

        assertEquals(10, viewModel.form().progress?.tokens)
    }

    @Test
    fun making_showsTheTimeTaken_whileNothingComes() = runWithViewModels {
        val viewModel = ready(model = true)

        viewModel.make()
        runCurrent()
        advanceTimeBy(3_500)

        assertEquals(MakeProgress(tokens = 0, seconds = 3), viewModel.form().progress)
    }

    @Test
    fun make_whenTheAppIsSaved_isMade_withItsId() = runWithViewModels {
        val viewModel = ready(model = true)

        viewModel.make()
        reply(NEW_APP_REPLY)
        runCurrent()

        assertEquals(GenerateUiState.Made(store.apps.keys.single()), viewModel.state.value)
    }

    @Test
    fun make_whenCutOff_saysWhy_andKeepsTheDescription() = runWithViewModels {
        val viewModel = ready(model = true)

        viewModel.make()
        llm.replies.send(LlmEvent.Failed(LlmError.OUT_OF_TOKENS, null))
        runCurrent()

        val form = viewModel.form()
        assertEquals(MakeEnd.Failed(MakeFailure.CutOff), form.ended)
        assertEquals("A focus timer.", form.description)
        assertFalse(form.isMaking)
        assertTrue(form.canMake)
    }

    @Test
    fun make_again_clearsTheLastEnd() = runWithViewModels {
        val viewModel = ready(model = true)
        viewModel.make()
        llm.replies.send(LlmEvent.Failed(LlmError.OFFLINE, null))
        runCurrent()

        viewModel.make()
        runCurrent()

        assertEquals(null, viewModel.form().ended)
        assertTrue(viewModel.form().isMaking)
    }

    @Test
    fun stop_endsTheCall_savesNothing_andSaysStopped() = runWithViewModels {
        val viewModel = ready(model = true)
        viewModel.make()
        runCurrent()

        viewModel.stop()
        reply(NEW_APP_REPLY)
        runCurrent()

        assertEquals(0, llm.openCalls)
        assertEquals(emptyMap<Any, Any>(), store.apps)
        assertEquals(MakeEnd.Stopped, viewModel.form().ended)
        assertFalse(viewModel.form().isMaking)
    }

    @Test
    fun back_whileIdle_closes() = runWithViewModels {
        val viewModel = ready(model = true)

        viewModel.back()

        assertEquals(GenerateUiState.Closed, viewModel.state.value)
    }

    @Test
    fun back_whileMaking_asksToStop_andKeepsMaking() = runWithViewModels {
        val viewModel = ready(model = true)
        viewModel.make()
        runCurrent()

        viewModel.back()
        runCurrent()

        assertTrue(viewModel.form().askingToStop)
        assertTrue(viewModel.form().isMaking)
        assertEquals(1, llm.openCalls)
    }

    @Test
    fun keepMaking_closesTheQuestion() = runWithViewModels {
        val viewModel = ready(model = true)
        viewModel.make()
        viewModel.back()

        viewModel.keepMaking()

        assertFalse(viewModel.form().askingToStop)
        assertTrue(viewModel.form().isMaking)
    }

    @Test
    fun stopAndLeave_endsTheCall_andCloses() = runWithViewModels {
        val viewModel = ready(model = true)
        viewModel.make()
        runCurrent()
        viewModel.back()

        viewModel.stopAndLeave()
        runCurrent()

        assertEquals(0, llm.openCalls)
        assertEquals(GenerateUiState.Closed, viewModel.state.value)
    }

    @Test
    fun leaving_endsTheCall() = runWithViewModels {
        val viewModel = ready(model = true)
        viewModel.make()
        runCurrent()

        viewModels.clear()
        runCurrent()

        assertEquals(0, llm.openCalls)
    }

    /**
     * Like [runTest], but clears the ViewModels when [body] ends, as leaving the screen does, so
     * the clock of an app still being made stops and the test can end.
     */
    @Test
    fun form_forANewApp_isNotAChange() = runWithViewModels {
        assertFalse(loaded().form().changing)
    }

    @Test
    fun form_forAChange_saysSo() = runWithViewModels {
        assertTrue(loaded(changing = AppId("a1")).form().changing)
    }

    @Test
    fun make_forAChange_changesTheApp_andEndsWithIt() = runWithViewModels {
        llm.addModel(testModel())
        store.apps[AppId("a1")] = testApp(id = "a1", html = "<main><button>0</button></main>")
        val viewModel = loaded(changing = AppId("a1")).apply { changeDescription("Start at 1.") }

        viewModel.make()
        reply("<spec-md># Tally</spec-md><edit><find>0</find><replace>1</replace></edit>")
        runCurrent()

        assertEquals(GenerateUiState.Made(AppId("a1")), viewModel.state.value)
        assertEquals("<main><button>1</button></main>", store.apps.getValue(AppId("a1")).html)
        assertTrue("Start at 1." in llm.requests.single().messages.single().text)
    }

    @Test
    fun form_forAFix_saysHowManyErrors() = runWithViewModels {
        val form = loaded(changing = AppId("a1"), errors = listOf(ERROR, ERROR)).form()

        assertTrue(form.changing)
        assertEquals(2, form.errorsToFix)
    }

    @Test
    fun make_forAFix_withNoNote_sendsTheErrors_andFixesTheApp() = runWithViewModels {
        llm.addModel(testModel())
        store.apps[AppId("a1")] = testApp(id = "a1", html = "<main><button>0</button></main>")
        val viewModel = loaded(changing = AppId("a1"), errors = listOf(ERROR))
        assertTrue(viewModel.form().canMake)

        viewModel.make()
        reply("<spec-md># Tally</spec-md><edit><find>0</find><replace>1</replace></edit>")
        runCurrent()

        assertEquals(GenerateUiState.Made(AppId("a1")), viewModel.state.value)
        val text = llm.requests.single().messages.single().text
        assertTrue(text, "Error 1: ${ERROR.message}" in text)
    }

    private fun runWithViewModels(body: suspend TestScope.() -> Unit) = runTest {
        try {
            body()
        } finally {
            viewModels.clear()
        }
    }

    private fun TestScope.newViewModel(
        changing: AppId? = null,
        errors: List<PageError> = emptyList(),
    ): GenerateViewModel {
        val generator =
            Generator(
                llm.client,
                store,
                { "The system prompt." },
                dispatcher = Dispatchers.Unconfined,
            )
        val factory = viewModelFactory {
            initializer {
                GenerateViewModel(
                    llm.settings,
                    generator,
                    changing,
                    errors,
                    testScheduler.timeSource,
                )
            }
        }
        return ViewModelProvider.create(viewModels, factory)[GenerateViewModel::class]
    }

    private fun TestScope.loaded(
        changing: AppId? = null,
        errors: List<PageError> = emptyList(),
    ): GenerateViewModel = newViewModel(changing, errors).also { runCurrent() }

    /** Loaded, with a description typed, and a saved model if [model]. */
    private fun TestScope.ready(model: Boolean = false): GenerateViewModel {
        if (model) llm.addModel(testModel())
        return loaded().apply { changeDescription("A focus timer.") }
    }

    private fun GenerateViewModel.form() = state.value as GenerateUiState.Form

    private suspend fun reply(text: String) {
        llm.replies.send(LlmEvent.Text(text))
        llm.replies.send(LlmEvent.Done(StopReason.END, null, null))
    }

    private companion object {
        val ERROR = PageError("Uncaught Error: boom", 3, 5, "at add", "at add (app.html:3:5)")
    }
}
