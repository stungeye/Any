package com.stungeye.any.ui.app

import com.stungeye.any.apps.AppGrants
import com.stungeye.any.apps.AppId
import com.stungeye.any.apps.HostGrant
import com.stungeye.any.runtime.BridgeAnswer
import com.stungeye.any.runtime.FetchClient
import com.stungeye.any.runtime.FetchResult
import com.stungeye.any.runtime.NetworkLock
import com.stungeye.any.runtime.PageDialog
import com.stungeye.any.runtime.PageError
import com.stungeye.any.testing.FakeAppStore
import com.stungeye.any.testing.FakeLlm
import com.stungeye.any.testing.MainDispatcherRule
import com.stungeye.any.testing.testApp
import com.stungeye.any.testing.testModel
import com.stungeye.any.testing.testProvider
import com.stungeye.llm.LlmEvent
import com.stungeye.llm.SavedModel
import com.stungeye.llm.StopReason
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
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
class AppViewModelTest {

    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    private val store = FakeAppStore()
    private val llm = FakeLlm()
    private val fetched = mutableListOf<String>()
    private val fetchedOnHomeNetwork = mutableListOf<Boolean>()
    private val fetch = FetchClient { request, homeNetwork ->
        fetched += request.url
        fetchedOnHomeNetwork += homeNetwork
        FetchResult.Done(200, emptyMap(), "")
    }

    @Test
    fun state_beforeTheAppIsRead_isLoading() = runTest {
        store.save(testApp(id = "a1"))

        assertEquals(AppUiState.Loading, viewModel().state.value)
    }

    @Test
    fun state_onceRead_runsTheApp() = runTest {
        val app = testApp(id = "a1")
        store.save(app)

        val viewModel = viewModel()
        runCurrent()

        assertEquals(AppUiState.Running(app), viewModel.state.value)
    }

    @Test
    fun state_ofAnAppWithAPreviousVersion_canUndo() = runTest {
        store.save(OLD)
        store.save(NEW)

        val viewModel = viewModel()
        runCurrent()

        assertEquals(AppUiState.Running(NEW, canUndo = true), viewModel.state.value)
    }

    @Test
    fun askToUndo_asksFirst_andCancelUndoStopsAsking() = runTest {
        val viewModel = changed()

        viewModel.askToUndo()
        assertTrue(viewModel.running().askingToUndo)

        viewModel.cancelUndo()
        assertFalse(viewModel.running().askingToUndo)
        assertEquals(NEW, store.apps.getValue(AppId("a1")))
    }

    @Test
    fun confirmUndo_putsThePreviousVersionBack_andRunsIt() = runTest {
        val viewModel = changed()
        viewModel.askToUndo()

        viewModel.confirmUndo()
        runCurrent()

        assertEquals(AppUiState.Running(OLD), viewModel.state.value)
        assertEquals(OLD, store.apps.getValue(AppId("a1")))
    }

    @Test
    fun confirmUndo_whenItFails_keepsRunningTheApp() = runTest {
        val viewModel = changed()
        store.undoFailure = IOException("disk full")
        viewModel.askToUndo()

        viewModel.confirmUndo()
        runCurrent()

        assertEquals(AppUiState.Running(NEW, canUndo = true), viewModel.state.value)
    }

    @Test
    fun state_whenTheAppCannotBeRead_saysSo() = runTest {
        val viewModel = viewModel(id = "missing")
        runCurrent()

        assertEquals(AppUiState.CouldNotOpen, viewModel.state.value)
    }

    @Test
    fun state_untilTheNetworkIsLocked_isLoading() = runTest {
        store.save(testApp(id = "a1"))
        val lock = CompletableDeferred<Boolean>()

        val viewModel = viewModel { lock.await() }
        runCurrent()

        assertEquals(AppUiState.Loading, viewModel.state.value)
    }

    @Test
    fun state_whenTheNetworkCannotBeLocked_saysSo() = runTest {
        store.save(testApp(id = "a1"))

        val viewModel = viewModel { false }
        runCurrent()

        assertEquals(AppUiState.CannotKeepOffline, viewModel.state.value)
    }

    // WebView throws while it is disabled or mid-update.
    @Test
    fun state_whenWebViewIsNotAvailable_saysSo() = runTest {
        store.save(testApp(id = "a1"))

        val viewModel = viewModel { throw AndroidLikeRuntimeException() }
        runCurrent()

        assertEquals(AppUiState.WebViewUnavailable, viewModel.state.value)
    }

    @Test
    fun onWebViewUnavailable_whileRunning_saysSo() = runTest {
        val viewModel = running()

        viewModel.onWebViewUnavailable()

        assertEquals(AppUiState.WebViewUnavailable, viewModel.state.value)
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

        assertEquals(PageErrors(listOf(ERROR), count = 1), viewModel.running().errors)
    }

    @Test
    fun onError_again_keepsEach_inOrder_andCountsThem() = runTest {
        val viewModel = running()
        val later = ERROR.copy(message = "Later")

        viewModel.onError(ERROR)
        viewModel.onError(later)

        assertEquals(PageErrors(listOf(ERROR, later), count = 2), viewModel.running().errors)
        assertEquals(ERROR, viewModel.running().errors?.first)
    }

    @Test
    fun onError_pastTwenty_keepsTheFirstTwenty_andCountsThemAll() = runTest {
        val viewModel = running()
        val errors = (1..25).map { ERROR.copy(message = "Error $it") }

        errors.forEach(viewModel::onError)

        assertEquals(PageErrors(errors.take(20), count = 25), viewModel.running().errors)
    }

    @Test
    fun dismissErrors_hidesThem_andTheNextErrorCountsFromOne() = runTest {
        val viewModel = running()
        viewModel.onError(ERROR)

        viewModel.dismissErrors()
        assertNull(viewModel.running().errors)

        viewModel.onError(ERROR.copy(message = "Later"))
        assertEquals(
            PageErrors(listOf(ERROR.copy(message = "Later")), count = 1),
            viewModel.running().errors,
        )
    }

    @Test
    fun onError_beforeTheAppRuns_isIgnored() = runTest {
        val app = testApp(id = "a1")
        store.save(app)
        val viewModel = viewModel()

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

    @Test
    fun onBridgeCall_runsIt_andRepliesToThePage() = runTest {
        val viewModel = withModels(assigned = FAST)
        val replies = mutableListOf<String>()

        viewModel.onBridgeCall(LLM_CALL) { replies += it }
        llm.replies.send(LlmEvent.Text("Hi"))
        llm.replies.send(LlmEvent.Done(StopReason.END, 1, 1))
        runCurrent()

        assertEquals(
            listOf(BridgeAnswer.Text(1, "Hi").toJson(), BridgeAnswer.LlmDone(1, "Hi").toJson()),
            replies,
        )
    }

    @Test
    fun askForModel_showsTheQuestion_andAnswerQuestionAnswersIt() = runTest {
        val viewModel = running()
        val answer = async { viewModel.askForModel(listOf(FAST, SMART), SMART.id) }
        runCurrent()

        assertEquals(
            BridgeQuestion.Model(listOf(FAST, SMART), SMART.id),
            viewModel.running().question,
        )

        viewModel.answerShown(QuestionAnswer.UseModel(FAST.id))
        runCurrent()

        assertEquals(FAST.id, answer.await())
        assertNull(viewModel.running().question)
    }

    @Test
    fun tellNoModels_showsTheNotice_untilItIsDismissed() = runTest {
        val viewModel = running()
        val told = async { viewModel.tellNoModels() }
        runCurrent()

        assertEquals(BridgeQuestion.NoModels, viewModel.running().question)
        assertFalse(told.isCompleted)

        viewModel.answerShown(QuestionAnswer.Dismissed)
        runCurrent()

        assertTrue(told.isCompleted)
        assertNull(viewModel.running().question)
    }

    @Test
    fun questions_showOneAtATime_inTheOrderAsked() = runTest {
        val viewModel = running()
        val first = async { viewModel.askForModel(listOf(FAST), FAST.id) }
        val second = async { viewModel.tellNoModels() }
        runCurrent()

        assertEquals(BridgeQuestion.Model(listOf(FAST), FAST.id), viewModel.running().question)

        viewModel.answerShown(QuestionAnswer.UseModel(FAST.id))
        runCurrent()

        assertEquals(FAST.id, first.await())
        assertEquals(BridgeQuestion.NoModels, viewModel.running().question)
        assertFalse(second.isCompleted)

        viewModel.answerShown(QuestionAnswer.Dismissed)
        runCurrent()
        assertTrue(second.isCompleted)
    }

    @Test
    fun answerQuestion_withNoneOpen_doesNothing() = runTest {
        val viewModel = running()

        viewModel.answerQuestion(BridgeQuestion.NoModels, QuestionAnswer.Dismissed)

        assertNull(viewModel.running().question)
    }

    // Such as a second tap on Allow, which lands before the next question is drawn.
    @Test
    fun answerQuestion_forAQuestionNoLongerShown_doesNothing() = runTest {
        val viewModel = running()
        backgroundScope.async { viewModel.askForHost("a.example") }
        val second = backgroundScope.async { viewModel.askForHost("b.example") }
        runCurrent()
        val first = checkNotNull(viewModel.running().question)

        viewModel.answerQuestion(first, ALLOW)
        viewModel.answerQuestion(first, ALLOW)
        runCurrent()

        assertEquals(BridgeQuestion.Host("b.example"), viewModel.running().question)
        assertFalse(second.isCompleted)
    }

    // The screen may still hold an earlier copy, if it missed a state between two equal questions.
    @Test
    fun answerQuestion_withAnEqualCopyOfTheQuestionShown_answersIt() = runTest {
        val viewModel = running()
        val answer = async { viewModel.askForHost("a.example") }
        runCurrent()

        viewModel.answerQuestion(BridgeQuestion.Host("a.example"), QuestionAnswer.DenyHost)
        runCurrent()

        assertEquals(DENIED, answer.await())
    }

    @Test
    fun answerQuestion_forAHost_whenItCannotBeSaved_isNotShownInAppSettings() = runTest {
        val viewModel = running()
        viewModel.openAppSettings()
        viewModel.onBridgeCall(FETCH_CALL) {}
        runCurrent()
        store.updateGrantsFailure = IOException("made-up failure")

        viewModel.answerShown(ALLOW)
        runCurrent()

        assertEquals(emptyMap<String, HostGrant>(), viewModel.running().settings?.hosts)
    }

    @Test
    fun onClosed_cancelsEveryCallAndQuestion() = runTest {
        val viewModel = withModels()
        val replies = mutableListOf<String>()
        viewModel.onBridgeCall(LLM_CALL) { replies += it }
        runCurrent()
        assertTrue(viewModel.running().question is BridgeQuestion.Model)

        viewModel.onClosed()
        runCurrent()

        assertNull(viewModel.running().question)
        assertEquals(emptyList<String>(), replies)
    }

    @Test
    fun onClosed_cancelsACallUnderWay() = runTest {
        val viewModel = withModels(assigned = FAST)
        viewModel.onBridgeCall(LLM_CALL) {}
        runCurrent()
        assertEquals(1, llm.openCalls)

        viewModel.onClosed()
        runCurrent()

        assertEquals(0, llm.openCalls)
    }

    @Test
    fun onBridgeCall_afterThePageReloads_stillRuns() = runTest {
        val viewModel = withModels(assigned = FAST)
        viewModel.onClosed()
        val replies = mutableListOf<String>()

        viewModel.onBridgeCall(LLM_CALL) { replies += it }
        llm.replies.send(LlmEvent.Done(StopReason.END, 1, 1))
        runCurrent()

        assertEquals(listOf(BridgeAnswer.LlmDone(1, "").toJson()), replies)
    }

    @Test
    fun answerQuestion_withAModel_showsItInAppSettings() = runTest {
        val viewModel = withModels()
        viewModel.openAppSettings()
        viewModel.onBridgeCall(LLM_CALL) {}
        runCurrent()

        viewModel.answerShown(QuestionAnswer.UseModel(SMART.id))
        runCurrent()

        assertEquals(AppSettings(listOf(FAST, SMART), SMART.id), viewModel.running().settings)
    }

    @Test
    fun onCrash_cancelsEveryCall() = runTest {
        val viewModel = withModels(assigned = FAST)
        viewModel.onBridgeCall(LLM_CALL) {}
        runCurrent()

        viewModel.onCrash()
        runCurrent()

        assertEquals(0, llm.openCalls)
    }

    @Test
    fun openAppSettings_showsTheSavedModels_andTheAppsModel() = runTest {
        val viewModel = withModels(assigned = SMART)

        viewModel.openAppSettings()
        runCurrent()

        assertEquals(AppSettings(listOf(FAST, SMART), SMART.id), viewModel.running().settings)
    }

    @Test
    fun chooseModel_savesIt_andShowsIt() = runTest {
        val viewModel = withModels()
        viewModel.openAppSettings()
        runCurrent()

        viewModel.chooseModel(FAST.id)
        runCurrent()

        assertEquals(AppGrants(model = FAST.id), store.readGrants(AppId("a1")))
        assertEquals(AppSettings(listOf(FAST, SMART), FAST.id), viewModel.running().settings)
    }

    @Test
    fun closeAppSettings_hidesThem() = runTest {
        val viewModel = withModels()
        viewModel.openAppSettings()
        runCurrent()

        viewModel.closeAppSettings()

        assertNull(viewModel.running().settings)
    }

    @Test
    fun openAppSettings_whenTheSettingsCannotBeRead_staysClosed() = runTest {
        val viewModel = withModels()
        llm.readFails = true

        viewModel.openAppSettings()
        runCurrent()

        assertNull(viewModel.running().settings)
    }

    @Test
    fun askForHost_showsTheQuestion_andAllowAnswersIt() = runTest {
        val viewModel = running()
        val answer = async { viewModel.askForHost("api.example.com") }
        runCurrent()

        assertEquals(BridgeQuestion.Host("api.example.com"), viewModel.running().question)

        viewModel.answerShown(ALLOW)
        runCurrent()

        assertEquals(ALLOWED, answer.await())
        assertNull(viewModel.running().question)
    }

    @Test
    fun askForHost_allowOnTheHomeNetwork_answersWithTheMark() = runTest {
        val viewModel = running()
        val answer = async { viewModel.askForHost("frame.example") }
        runCurrent()

        viewModel.answerShown(QuestionAnswer.AllowHost(homeNetwork = true))
        runCurrent()

        assertEquals(HostGrant(allowed = true, homeNetwork = true), answer.await())
    }

    @Test
    fun askForHost_denyAnswersDeny_andDismissingAnswersNull() = runTest {
        val viewModel = running()
        val denied = async { viewModel.askForHost("a.example") }
        val dismissed = async { viewModel.askForHost("b.example") }
        runCurrent()

        viewModel.answerShown(QuestionAnswer.DenyHost)
        runCurrent()
        viewModel.answerShown(QuestionAnswer.Dismissed)
        runCurrent()

        assertEquals(DENIED, denied.await())
        assertNull(dismissed.await())
    }

    @Test
    fun onBridgeCall_fetch_toANewHost_asksForIt_thenFetches() = runTest {
        val viewModel = running()
        val replies = mutableListOf<String>()

        viewModel.onBridgeCall(FETCH_CALL) { replies += it }
        runCurrent()
        assertEquals(BridgeQuestion.Host("api.example.com"), viewModel.running().question)
        viewModel.answerShown(ALLOW)
        runCurrent()

        assertEquals(listOf("https://api.example.com/a"), fetched)
        assertEquals(listOf(BridgeAnswer.FetchDone(1, 200, emptyMap(), "").toJson()), replies)
    }

    @Test
    fun openAppSettings_showsTheHosts_byName() = runTest {
        val viewModel = running()
        store.updateGrants(AppId("a1")) {
            AppGrants(hosts = mapOf("b.example" to DENIED, "a.example" to ALLOWED))
        }

        viewModel.openAppSettings()
        runCurrent()

        assertEquals(
            listOf("a.example" to ALLOWED, "b.example" to DENIED),
            viewModel.running().settings?.hosts?.toList(),
        )
    }

    @Test
    fun answerQuestion_forAHost_showsItInAppSettings() = runTest {
        val viewModel = running()
        viewModel.openAppSettings()
        viewModel.onBridgeCall(FETCH_CALL) {}
        runCurrent()

        viewModel.answerShown(QuestionAnswer.DenyHost)
        runCurrent()

        assertEquals(mapOf("api.example.com" to DENIED), viewModel.running().settings?.hosts)
    }

    @Test
    fun removeHost_forgetsIt_andTakesItOffTheSheet() = runTest {
        val viewModel = running()
        store.updateGrants(AppId("a1")) {
            AppGrants(hosts = mapOf("a.example" to ALLOWED, "b.example" to DENIED))
        }
        viewModel.openAppSettings()
        runCurrent()

        viewModel.removeHost("a.example")
        runCurrent()

        assertEquals(mapOf("b.example" to DENIED), store.readGrants(AppId("a1")).hosts)
        assertEquals(mapOf("b.example" to DENIED), viewModel.running().settings?.hosts)
    }

    @Test
    fun setHomeNetwork_savesTheMark_andShowsItOnTheSheet() = runTest {
        val viewModel = running()
        store.updateGrants(AppId("a1")) {
            AppGrants(hosts = mapOf("a.example" to ALLOWED, "b.example" to DENIED))
        }
        viewModel.openAppSettings()
        runCurrent()

        viewModel.setHomeNetwork("a.example", true)
        runCurrent()

        val marked = mapOf("a.example" to ALLOWED.copy(homeNetwork = true), "b.example" to DENIED)
        assertEquals(marked, store.readGrants(AppId("a1")).hosts)
        assertEquals(marked, viewModel.running().settings?.hosts)

        viewModel.setHomeNetwork("a.example", false)
        runCurrent()

        assertEquals(ALLOWED, store.readGrants(AppId("a1")).hosts["a.example"])
    }

    @Test
    fun setHomeNetwork_forAHostNoLongerSaved_addsNothing() = runTest {
        val viewModel = running()
        viewModel.openAppSettings()
        runCurrent()

        viewModel.setHomeNetwork("a.example", true)
        runCurrent()

        assertEquals(emptyMap<String, HostGrant>(), store.readGrants(AppId("a1")).hosts)
    }

    @Test
    fun setHomeNetwork_forADeniedHost_changesNothing() = runTest {
        val viewModel = running()
        store.updateGrants(AppId("a1")) { AppGrants(hosts = mapOf("a.example" to DENIED)) }

        viewModel.setHomeNetwork("a.example", true)
        runCurrent()

        assertEquals(mapOf("a.example" to DENIED), store.readGrants(AppId("a1")).hosts)
    }

    @Test
    fun setHomeNetwork_isUsedByTheNextCall() = runTest {
        val viewModel = running()
        store.updateGrants(AppId("a1")) { AppGrants(hosts = mapOf("api.example.com" to ALLOWED)) }

        viewModel.setHomeNetwork("api.example.com", true)
        runCurrent()
        viewModel.onBridgeCall(FETCH_CALL) {}
        runCurrent()

        assertEquals(listOf(true), fetchedOnHomeNetwork)
    }

    private suspend fun TestScope.withModels(assigned: SavedModel? = null): AppViewModel {
        llm.add(testProvider())
        llm.addModel(FAST)
        llm.addModel(SMART)
        val viewModel = running()
        if (assigned != null) store.updateGrants(AppId("a1")) { AppGrants(model = assigned.id) }
        return viewModel
    }

    private suspend fun TestScope.running(): AppViewModel {
        store.save(testApp(id = "a1"))
        val viewModel = viewModel()
        runCurrent()
        return viewModel
    }

    private fun AppViewModel.running() = state.value as AppUiState.Running

    /** Running [NEW], which replaced [OLD]. */
    private fun TestScope.changed(): AppViewModel {
        store.apps[AppId("a1")] = NEW
        store.previous[AppId("a1")] = OLD
        val viewModel = viewModel()
        runCurrent()
        return viewModel
    }

    private fun AppViewModel.answerShown(answer: QuestionAnswer) =
        answerQuestion(checkNotNull(running().question), answer)

    private fun viewModel(id: String = "a1", lock: NetworkLock = LOCKED) =
        AppViewModel(AppId(id), store, store, llm.client, llm.settings, fetch, lock)

    /** Like the `AndroidRuntimeException` WebView throws, which is a [RuntimeException]. */
    private class AndroidLikeRuntimeException : RuntimeException("WebView is updating")

    private companion object {
        val LOCKED = NetworkLock { true }
        val OLD = testApp(id = "a1", html = "<main>old</main>")
        val NEW = testApp(id = "a1", name = "Tally 2", html = "<main>new</main>")
        val ERROR = PageError("Uncaught Error: boom", line = 3, column = 5, stack = null)
        val FAST = testModel(id = "m1", name = "Fast")
        val SMART = testModel(id = "m2", name = "Smart")
        val ALLOWED = HostGrant(allowed = true)
        val DENIED = HostGrant(allowed = false)
        val ALLOW = QuestionAnswer.AllowHost(homeNetwork = false)
        const val FETCH_CALL = """{"id":1,"kind":"fetch","url":"https://api.example.com/a"}"""
        const val LLM_CALL = """{"id":1,"kind":"llm","messages":[{"role":"user","text":"Hi"}]}"""
    }
}
