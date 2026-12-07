package com.stungeye.any.ui.app

import android.content.Context
import android.webkit.WebView
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stungeye.any.apps.AssetReader
import com.stungeye.any.apps.HostGrant
import com.stungeye.any.apps.TokenCounts
import com.stungeye.any.runtime.AppRequests
import com.stungeye.any.runtime.PageDialog
import com.stungeye.any.runtime.PageError
import com.stungeye.any.runtime.PageListener
import com.stungeye.any.runtime.newAppWebView
import com.stungeye.any.testing.testApp
import com.stungeye.any.testing.testModel
import com.stungeye.any.ui.theme.AnyTheme
import com.stungeye.llm.SavedModelId
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppScreenTest {

    @get:Rule val composeTestRule = createComposeRule()

    private var backs = 0
    private val answers = mutableListOf<String?>()
    private var dismissals = 0
    private val questionAnswers = mutableListOf<QuestionAnswer>()
    private val questionsAnswered = mutableListOf<BridgeQuestion>()
    private var settingsOpened = 0
    private val modelsChosen = mutableListOf<SavedModelId>()
    private var settingsClosed = 0
    private var webViewsUnavailable = 0
    private var buildWebView: (Context, AppRequests, PageListener, Float) -> WebView =
        ::newAppWebView
    private val hostsRemoved = mutableListOf<String>()
    private val homeNetworkSet = mutableListOf<Pair<String, Boolean>>()
    private val undoEvents = mutableListOf<String>()
    private var changesAsked = 0
    private val fixes = mutableListOf<List<PageError>>()

    @Test
    fun appScreen_running_showsTheAppsNameInTheTopBar() {
        show(AppUiState.Running(testApp(name = "Tally")))

        composeTestRule.onNodeWithText("Tally").assertIsDisplayed()
    }

    @Test
    fun appScreen_backArrow_goesBack() {
        show(AppUiState.Running(testApp()))

        composeTestRule.onNodeWithContentDescription("Back").performClick()

        assertEquals(1, backs)
    }

    @Test
    fun appScreen_whenTheAppCannotBeOpened_saysSo() {
        show(AppUiState.CouldNotOpen)

        composeTestRule.onNodeWithText("This app could not be opened.").assertIsDisplayed()
    }

    @Test
    fun appScreen_whenTheNetworkCannotBeLocked_saysWhy() {
        show(AppUiState.CannotKeepOffline)

        composeTestRule
            .onNodeWithText(
                "Apps cannot open, because this phone's WebView cannot keep them offline. " +
                    "Updating Android System WebView may fix this."
            )
            .assertIsDisplayed()
    }

    @Test
    fun appScreen_whenWebViewIsNotAvailable_saysToTryAgain() {
        show(AppUiState.WebViewUnavailable)

        composeTestRule
            .onNodeWithText(
                "WebView is not available right now. It may be updating. Try again in a minute."
            )
            .assertIsDisplayed()
    }

    @Test
    fun appScreen_whenTheWebViewCannotBeBuilt_saysWebViewIsUnavailable() {
        buildWebView = { _, _, _, _ -> throw RuntimeException("WebView is updating") }

        show(AppUiState.Running(testApp()))
        composeTestRule.waitForIdle()

        assertEquals(1, webViewsUnavailable)
    }

    @Test
    fun appScreen_whenThePageStopped_saysSo() {
        show(AppUiState.Stopped)

        composeTestRule.onNodeWithText("This app stopped.").assertIsDisplayed()
    }

    @Test
    fun alert_showsTheMessage_andOkAnswersIt() {
        show(AppUiState.Running(testApp(), dialog = PageDialog.Alert("Saved.")))

        composeTestRule.onNodeWithText("Saved.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Cancel").assertDoesNotExist()
        composeTestRule.onNodeWithText("OK").performClick()

        assertEquals(listOf<String?>(""), answers)
    }

    @Test
    fun confirm_ok_answersWithText() {
        show(AppUiState.Running(testApp(), dialog = PageDialog.Confirm("Keep it?")))

        composeTestRule.onNodeWithText("Keep it?").assertIsDisplayed()
        composeTestRule.onNodeWithText("OK").performClick()

        assertEquals(listOf<String?>(""), answers)
    }

    @Test
    fun confirm_cancel_answersWithNull() {
        show(AppUiState.Running(testApp(), dialog = PageDialog.Confirm("Keep it?")))

        composeTestRule.onNodeWithText("Cancel").performClick()

        assertEquals(listOf<String?>(null), answers)
    }

    @Test
    fun prompt_startsWithTheDefault_andOkAnswersWithTheTypedText() {
        show(AppUiState.Running(testApp(), dialog = PageDialog.Prompt("Your name?", "Jo")))

        composeTestRule.onNodeWithText("Your name?").assertIsDisplayed()
        composeTestRule.onNodeWithText("Jo").performTextReplacement("Sam")
        composeTestRule.onNodeWithText("OK").performClick()

        assertEquals(listOf<String?>("Sam"), answers)
    }

    // So a page cannot pose as Any, such as to ask for a key.
    @Test
    fun alert_isTitledWithTheAppsName() {
        show(AppUiState.Running(testApp(name = "Tally"), dialog = PageDialog.Alert("Saved.")))

        composeTestRule.onNodeWithText("Tally says").assertIsDisplayed()
    }

    @Test
    fun confirm_isTitledWithTheAppsName() {
        show(AppUiState.Running(testApp(name = "Tally"), dialog = PageDialog.Confirm("Keep?")))

        composeTestRule.onNodeWithText("Tally says").assertIsDisplayed()
    }

    @Test
    fun prompt_isTitledWithTheAppsName() {
        show(AppUiState.Running(testApp(name = "Tally"), dialog = PageDialog.Prompt("Key?", "")))

        composeTestRule.onNodeWithText("Tally says").assertIsDisplayed()
    }

    @Test
    fun errorBar_withOneError_saysSomethingWentWrong() {
        show(AppUiState.Running(testApp(), errors = PageErrors(listOf(ERROR), count = 1)))

        composeTestRule.onNodeWithText("Something went wrong.").assertIsDisplayed()
        composeTestRule.onNodeWithText(ERROR.message).assertDoesNotExist()
    }

    @Test
    fun errorBar_withSeveralErrors_countsThem() {
        show(AppUiState.Running(testApp(), errors = PageErrors(listOf(ERROR), count = 3)))

        composeTestRule.onNodeWithText("Something went wrong (3 errors).").assertIsDisplayed()
    }

    @Test
    fun errorBar_details_showsTheFirstErrorsMessagePlaceAndStack() {
        show(AppUiState.Running(testApp(), errors = PageErrors(listOf(ERROR), count = 1)))

        composeTestRule.onNodeWithText("Details").performClick()

        composeTestRule.onNodeWithText(ERROR.message).assertIsDisplayed()
        composeTestRule.onNodeWithText("Line 3, column 5").assertIsDisplayed()
        composeTestRule.onNodeWithText("Error: boom\n    at add").assertIsDisplayed()
    }

    @Test
    fun errorBar_details_onceOpen_isGone() {
        show(AppUiState.Running(testApp(), errors = PageErrors(listOf(ERROR), count = 1)))

        composeTestRule.onNodeWithText("Details").performClick()

        composeTestRule
            .onNodeWithText("details", substring = true, ignoreCase = true)
            .assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("Dismiss").assertIsDisplayed()
    }

    @Test
    fun errorBar_details_withNoPlace_leavesItOut() {
        val error = PageError("Uncaught (in promise) nope", null, null, null)
        show(AppUiState.Running(testApp(), errors = PageErrors(listOf(error), count = 1)))

        composeTestRule.onNodeWithText("Details").performClick()

        composeTestRule.onNodeWithText(error.message).assertIsDisplayed()
        composeTestRule.onNodeWithText("Line", substring = true).assertDoesNotExist()
    }

    @Test
    fun errorBar_fix_asksToFixTheKeptErrors() {
        val errors = PageErrors(listOf(ERROR, ERROR.copy(message = "Later")), count = 3)
        show(AppUiState.Running(testApp(), errors = errors))

        composeTestRule.onNodeWithText("Fix").performClick()

        assertEquals(listOf(errors.kept), fixes)
    }

    @Test
    fun errorBar_dismiss_dismissesTheErrors() {
        show(AppUiState.Running(testApp(), errors = PageErrors(listOf(ERROR), count = 1)))

        composeTestRule.onNodeWithContentDescription("Dismiss").performClick()

        assertEquals(1, dismissals)
    }

    @Test
    fun modelQuestion_asksWhichModelTheAppShouldUse_withThePickedOneSelected() {
        show(running(BridgeQuestion.Model(listOf(FAST, SMART), SMART.id)))

        composeTestRule.onNodeWithText("Which model should Tally use?").assertIsDisplayed()
        composeTestRule.onNodeWithText("Smart").assertIsSelected()
        composeTestRule.onNodeWithText("Fast").assertIsNotSelected()
    }

    @Test
    fun modelQuestion_use_answersWithThePickedModel() {
        show(running(BridgeQuestion.Model(listOf(FAST, SMART), SMART.id)))

        composeTestRule.onNodeWithText("Fast").performClick()
        composeTestRule.onNodeWithText("Use").performClick()

        assertEquals(listOf<QuestionAnswer>(QuestionAnswer.UseModel(FAST.id)), questionAnswers)
    }

    @Test
    fun modelQuestion_cancel_answersWithNull() {
        show(running(BridgeQuestion.Model(listOf(FAST, SMART), SMART.id)))

        composeTestRule.onNodeWithText("Cancel").performClick()

        assertEquals(listOf<QuestionAnswer>(QuestionAnswer.Dismissed), questionAnswers)
    }

    @Test
    fun modelQuestion_withNoneSelected_cannotBeUsed_untilOneIs() {
        show(running(BridgeQuestion.Model(listOf(FAST, SMART), picked = null)))

        composeTestRule.onNodeWithText("Use").assertIsNotEnabled()
        composeTestRule.onNodeWithText("Smart").performClick()
        composeTestRule.onNodeWithText("Use").performClick()

        assertEquals(listOf<QuestionAnswer>(QuestionAnswer.UseModel(SMART.id)), questionAnswers)
    }

    @Test
    fun modelQuestion_atTheLargestFont_withManyModels_canReachEachOne_andUse() {
        val models = (1..12).map { testModel(id = "m$it", name = "Model $it") }
        composeTestRule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.FontScale(2f)) {
                AnyTheme { Screen(running(BridgeQuestion.Model(models, models.first().id))) }
            }
        }

        composeTestRule.onNodeWithText("Model 12").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Use").assertIsDisplayed().performClick()

        assertEquals(
            listOf<QuestionAnswer>(QuestionAnswer.UseModel(models.last().id)),
            questionAnswers,
        )
    }

    @Test
    fun noModels_saysTheAppNeedsOne_andOkAnswers() {
        show(running(BridgeQuestion.NoModels))

        composeTestRule
            .onNodeWithText("Tally needs a model. Add one in Settings.")
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("OK").performClick()

        assertEquals(listOf<QuestionAnswer>(QuestionAnswer.Dismissed), questionAnswers)
    }

    @Test
    fun hostQuestion_asksWhetherTheAppMayReachTheHost() {
        show(running(BridgeQuestion.Host("api.example.com")))

        composeTestRule.onNodeWithText("Let Tally reach api.example.com?").assertIsDisplayed()
        composeTestRule
            .onNodeWithText("It can send what it holds there and read the answer.")
            .assertIsDisplayed()
    }

    @Test
    fun hostQuestion_allow_answersAllow() {
        show(running(BridgeQuestion.Host("api.example.com")))

        composeTestRule.onNodeWithText("Allow").performClick()

        assertEquals(
            listOf<QuestionAnswer>(QuestionAnswer.AllowHost(homeNetwork = false)),
            questionAnswers,
        )
        assertEquals(listOf(BridgeQuestion.Host("api.example.com")), questionsAnswered)
    }

    @Test
    fun hostQuestion_homeNetworkBox_startsUnticked() {
        show(running(BridgeQuestion.Host("frame.example")))

        composeTestRule.onNodeWithText("This is on my home network").assertIsOff()
    }

    @Test
    fun hostQuestion_homeNetworkTicked_thenAllow_answersAllowOnTheHomeNetwork() {
        show(running(BridgeQuestion.Host("frame.example")))

        composeTestRule.onNodeWithText("This is on my home network").performClick()
        composeTestRule.onNodeWithText("Allow").performClick()

        assertEquals(
            listOf<QuestionAnswer>(QuestionAnswer.AllowHost(homeNetwork = true)),
            questionAnswers,
        )
    }

    @Test
    fun hostQuestion_homeNetworkTicked_staysTicked_whenTheScreenIsRecreated() {
        val restoration = StateRestorationTester(composeTestRule)
        restoration.setContent {
            AnyTheme { Screen(running(BridgeQuestion.Host("frame.example"))) }
        }

        composeTestRule.onNodeWithText("This is on my home network").performClick()
        restoration.emulateSavedInstanceStateRestore()

        composeTestRule.onNodeWithText("This is on my home network").assertIsOn()
    }

    @Test
    fun hostQuestion_deny_answersDeny() {
        show(running(BridgeQuestion.Host("api.example.com")))

        composeTestRule.onNodeWithText("Deny").performClick()

        assertEquals(listOf<QuestionAnswer>(QuestionAnswer.DenyHost), questionAnswers)
    }

    @Test
    fun hostQuestion_atTheLargestFont_canBeAnswered() {
        composeTestRule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.FontScale(2f)) {
                AnyTheme { Screen(running(BridgeQuestion.Host("a-long-host-name.example.com"))) }
            }
        }

        composeTestRule.onNodeWithText("Allow").assertIsDisplayed().performClick()

        assertEquals(
            listOf<QuestionAnswer>(QuestionAnswer.AllowHost(homeNetwork = false)),
            questionAnswers,
        )
    }

    @Test
    fun topBarMenu_appSettings_opensThem() {
        show(AppUiState.Running(testApp()))

        composeTestRule.onNodeWithContentDescription("More options").performClick()
        composeTestRule.onNodeWithText("App settings").performClick()

        assertEquals(1, settingsOpened)
    }

    @Test
    fun topBarMenu_changeApp_isSent() {
        show(AppUiState.Running(testApp()))

        composeTestRule.onNodeWithContentDescription("More options").performClick()
        composeTestRule.onNodeWithText("Change app").performClick()

        assertEquals(1, changesAsked)
    }

    @Test
    fun topBarMenu_withNoPreviousVersion_hasNoUndo() {
        show(AppUiState.Running(testApp()))

        composeTestRule.onNodeWithContentDescription("More options").performClick()

        composeTestRule.onNodeWithText("Change app").assertIsDisplayed()
        composeTestRule.onNodeWithText("Undo last change").assertDoesNotExist()
    }

    @Test
    fun topBarMenu_undoLastChange_asksFirst() {
        show(AppUiState.Running(testApp(), canUndo = true))

        composeTestRule.onNodeWithContentDescription("More options").performClick()
        composeTestRule.onNodeWithText("Undo last change").performClick()

        assertEquals(listOf("ask"), undoEvents)
    }

    @Test
    fun undoQuestion_saysWhatUndoDoes_andUndoConfirms() {
        show(AppUiState.Running(testApp(name = "Tally"), canUndo = true, askingToUndo = true))

        composeTestRule.onNodeWithText("Undo last change?").assertIsDisplayed()
        composeTestRule
            .onNodeWithText(
                "Tally goes back to how it was before the last change",
                substring = true,
            )
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Undo").performClick()

        assertEquals(listOf("confirm"), undoEvents)
    }

    @Test
    fun undoQuestion_cancel_cancels() {
        show(AppUiState.Running(testApp(), canUndo = true, askingToUndo = true))

        composeTestRule.onNodeWithText("Cancel").performClick()

        assertEquals(listOf("cancel"), undoEvents)
    }

    @Test
    fun topBarMenu_whenTheAppIsNotRunning_isNotShown() {
        show(AppUiState.CouldNotOpen)

        composeTestRule.onNodeWithContentDescription("More options").assertDoesNotExist()
    }

    @Test
    fun appSettings_showTheAppsModel() {
        show(AppUiState.Running(testApp(), settings = AppSettings(listOf(FAST, SMART), SMART.id)))

        composeTestRule.onNodeWithText("App settings").assertIsDisplayed()
        composeTestRule.onNodeWithText("Smart").assertIsSelected()
        composeTestRule.onNodeWithText("Fast").assertIsNotSelected()
    }

    @Test
    fun appSettings_pickingAModel_choosesIt() {
        show(AppUiState.Running(testApp(), settings = AppSettings(listOf(FAST, SMART), SMART.id)))

        composeTestRule.onNodeWithText("Fast").performClick()

        assertEquals(listOf(FAST.id), modelsChosen)
    }

    @Test
    fun appSettings_withNoModelYet_saysTheAppAsksFirst() {
        show(AppUiState.Running(testApp(), settings = AppSettings(listOf(FAST), model = null)))

        composeTestRule
            .onNodeWithText("None yet. Tally asks the first time it needs one.")
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Fast").assertIsNotSelected()
    }

    @Test
    fun appSettings_withNoSavedModels_saysToAddOne() {
        show(AppUiState.Running(testApp(), settings = AppSettings(emptyList(), model = null)))

        composeTestRule
            .onNodeWithText("No models are saved. Add one in Settings.")
            .assertIsDisplayed()
    }

    @Test
    fun appSettings_showEachHost_asAllowedOrDenied() {
        show(AppUiState.Running(testApp(), settings = withHosts()))

        composeTestRule
            .onNode(hasText("a.example") and hasText("Allowed"))
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule
            .onNode(hasText("b.example") and hasText("Denied"))
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun appSettings_removingAHost_removesIt() {
        show(AppUiState.Running(testApp(), settings = withHosts()))

        composeTestRule
            .onNodeWithContentDescription("Remove b.example")
            .performScrollTo()
            .performClick()

        assertEquals(listOf("b.example"), hostsRemoved)
    }

    @Test
    fun appSettings_onlyAllowedHosts_haveAHomeNetworkSwitch_off() {
        show(AppUiState.Running(testApp(), settings = withHosts()))

        composeTestRule.onAllNodesWithText("Home network").assertCountEquals(1)
        composeTestRule.onNodeWithText("Home network").performScrollTo().assertIsOff()
    }

    @Test
    fun appSettings_homeNetworkSwitch_namesItsHost() {
        show(AppUiState.Running(testApp(), settings = withHosts()))

        composeTestRule
            .onNodeWithContentDescription("Home network for a.example")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun appSettings_homeNetworkSwitch_marksTheHost() {
        show(AppUiState.Running(testApp(), settings = withHosts()))

        composeTestRule.onNodeWithText("Home network").performScrollTo().performClick()

        assertEquals(listOf("a.example" to true), homeNetworkSet)
    }

    @Test
    fun appSettings_hostOnTheHomeNetwork_hasItsSwitchOn_andTurningItOffUnmarksIt() {
        val marked = HostGrant(allowed = true, homeNetwork = true)
        show(
            AppUiState.Running(
                testApp(),
                settings = withHosts().copy(hosts = mapOf("a.example" to marked)),
            )
        )

        composeTestRule.onNodeWithText("Home network").performScrollTo().assertIsOn().performClick()

        assertEquals(listOf("a.example" to false), homeNetworkSet)
    }

    @Test
    fun appSettings_aboutThisApp_showsTheSpec() {
        val spec = "# Tally\n\nCount things with one tap."
        show(AppUiState.Running(testApp(spec = spec), settings = AppSettings(listOf(FAST), null)))

        composeTestRule.onNodeWithText("About this app").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText(spec).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun appSettings_withNoSpecOrCounts_hasNoAboutThisApp() {
        show(AppUiState.Running(testApp(spec = null), settings = AppSettings(listOf(FAST), null)))

        composeTestRule.onNodeWithText("About this app").assertDoesNotExist()
        composeTestRule.onNodeWithText("tokens", substring = true).assertDoesNotExist()
    }

    @Test
    fun appSettings_withCounts_saysWhatTheLastMakeOrChangeUsed() {
        val app = testApp(spec = "# Tally", tokens = TokenCounts(input = 12_100, output = 3_450))
        show(AppUiState.Running(app, settings = AppSettings(listOf(FAST), null)))

        composeTestRule
            .onNodeWithText("The last make or change used 12,100 tokens in and 3,450 out.")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun appSettings_withCountsButNoSpec_stillHasAboutThisApp() {
        val app = testApp(spec = null, tokens = TokenCounts(input = 12_100, output = 3_450))
        show(AppUiState.Running(app, settings = AppSettings(listOf(FAST), null)))

        composeTestRule.onNodeWithText("About this app").performScrollTo().assertIsDisplayed()
        composeTestRule
            .onNodeWithText("The last make or change used 12,100 tokens in and 3,450 out.")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun appSettings_withOnlyTheCountOut_saysJustThatOne() {
        val app = testApp(tokens = TokenCounts(input = null, output = 3_450))
        show(AppUiState.Running(app, settings = AppSettings(listOf(FAST), null)))

        composeTestRule
            .onNodeWithText("The last make or change used 3,450 tokens out.")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun appSettings_withOnlyTheCountIn_saysJustThatOne() {
        val app = testApp(tokens = TokenCounts(input = 12_100, output = null))
        show(AppUiState.Running(app, settings = AppSettings(listOf(FAST), null)))

        composeTestRule
            .onNodeWithText("The last make or change used 12,100 tokens in.")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun appSettings_withNoHosts_saysTheAppAsksFirst() {
        show(
            AppUiState.Running(
                testApp(name = "Tally"),
                settings = AppSettings(listOf(FAST), FAST.id),
            )
        )

        composeTestRule
            .onNodeWithText("None yet. Tally asks before it reaches one.")
            .performScrollTo()
            .assertIsDisplayed()
    }

    private fun withHosts() =
        AppSettings(
            listOf(FAST),
            FAST.id,
            mapOf("a.example" to HostGrant(allowed = true), "b.example" to HostGrant(false)),
        )

    private fun running(question: BridgeQuestion) =
        AppUiState.Running(testApp(name = "Tally"), question = question)

    private fun show(state: AppUiState) {
        composeTestRule.setContent { AnyTheme { Screen(state) } }
    }

    @Composable
    private fun Screen(state: AppUiState) {
        AppScreen(
            state,
            NO_ASSETS,
            IGNORED_PAGE,
            onBack = { backs++ },
            onAnswerDialog = { answers += it },
            onDismissErrors = { dismissals++ },
            onFixErrors = { fixes += it },
            onAnswerQuestion = { question, answer ->
                questionsAnswered += question
                questionAnswers += answer
            },
            onOpenAppSettings = { settingsOpened++ },
            onChangeApp = { changesAsked++ },
            onAskToUndo = { undoEvents += "ask" },
            onCancelUndo = { undoEvents += "cancel" },
            onConfirmUndo = { undoEvents += "confirm" },
            onChooseModel = { modelsChosen += it },
            onRemoveHost = { hostsRemoved += it },
            onSetHomeNetwork = { host, on -> homeNetworkSet += host to on },
            onCloseAppSettings = { settingsClosed++ },
            onWebViewUnavailable = { webViewsUnavailable++ },
            buildWebView = buildWebView,
        )
    }

    private companion object {
        val NO_ASSETS = AssetReader { "" }
        val FAST = testModel(id = "m1", name = "Fast")
        val SMART = testModel(id = "m2", name = "Smart")
        val ERROR =
            PageError(
                "Uncaught Error: boom",
                line = 3,
                column = 5,
                stack = "Error: boom\n    at add",
            )
        val IGNORED_PAGE =
            object : PageListener {
                override fun onDialog(dialog: PageDialog, answer: (String?) -> Unit) {}

                override fun onError(error: PageError) {}

                override fun onBridgeCall(call: String, reply: (String) -> Unit) {}

                override fun onCrash() {}

                override fun onClosed() {}
            }
    }
}
