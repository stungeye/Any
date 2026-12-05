package com.stungeye.any.ui.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stungeye.any.testing.testModel
import com.stungeye.any.testing.testProvider
import com.stungeye.any.ui.theme.AnyTheme
import com.stungeye.llm.Effort
import com.stungeye.llm.LlmError
import com.stungeye.llm.ProviderType
import com.stungeye.llm.SavedModelProblem
import com.stungeye.llm.StopReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ModelScreenTest {

    @get:Rule val composeTestRule = createComposeRule()

    private val events = mutableListOf<String>()

    @Test
    fun newModel_offersEachProvider_withThePickedOneSelected() {
        show(adding)

        composeTestRule.onNodeWithText("Add model").assertIsDisplayed()
        choice("Gemini").assertIsSelected()
        choice("Claude").assertIsNotSelected()
    }

    @Test
    fun newModel_tapAProvider_picksIt() {
        show(adding)

        choice("Claude").performClick()

        assertEquals(listOf("provider p2"), events)
    }

    @Test
    fun newModel_cannotBeDeleted() {
        show(adding)

        composeTestRule.onNodeWithText("Delete model").assertDoesNotExist()
    }

    @Test
    fun savedModel_showsItsProvider_withNoChoice() {
        show(editing)

        composeTestRule.onNodeWithText("Edit model").assertIsDisplayed()
        composeTestRule.onNodeWithText("Gemini").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Claude").assertDoesNotExist()
    }

    @Test
    fun effortChoices_forClaude_leaveOutNoneAndMinimal() {
        show(adding.copy(provider = CLAUDE, effort = Effort.HIGH))

        choice("High").assertIsSelected()
        choice("Max").assertIsNotSelected()
        composeTestRule.onNodeWithText("None").assertDoesNotExist()
        composeTestRule.onNodeWithText("Minimal").assertDoesNotExist()
    }

    @Test
    fun effortChoices_forOtherTypes_includeNoneAndMinimal() {
        show(adding)

        choice("Model default").assertIsSelected()
        choice("None").assertIsNotSelected()
        choice("Minimal").assertIsNotSelected()
    }

    @Test
    fun tapAnEffort_picksIt() {
        show(adding)

        choice("Extra high").performClick()

        assertEquals(listOf("effort XHIGH"), events)
    }

    @Test
    fun typing_reportsEachField() {
        show(adding.copy(tokenLimit = ""))

        field("Name").performTextInput("Fast")
        field("Model ID").performScrollTo().performTextInput("gemini-flash")
        field("Token limit").performScrollTo().performTextInput("2000")

        // The state never changes here, so each field also reports its old text when it is left.
        assertTrue(
            events.toString(),
            events.containsAll(listOf("name Fast", "model id gemini-flash", "limit 2000")),
        )
    }

    @Test
    fun problems_sayWhatToFix() {
        show(adding.copy(problems = SavedModelProblem.entries.toSet()))

        composeTestRule.onNodeWithText("Enter a name").assertIsDisplayed()
        composeTestRule
            .onNodeWithText("Enter the provider's model ID")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText("Enter a whole number above 0")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun tapSave_saves() {
        show(adding)

        composeTestRule.onNodeWithText("Save").performScrollTo().performClick()

        assertEquals(listOf("save"), events)
    }

    @Test
    fun whileBusy_saveIsOff() {
        show(adding.copy(isBusy = true))

        composeTestRule.onNodeWithText("Save").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun aFailedSave_saysSo() {
        show(adding.copy(failure = ModelFailure.NOT_SAVED))

        composeTestRule
            .onNodeWithText("The model could not be saved.")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun aFailedDelete_saysSo() {
        show(editing.copy(failure = ModelFailure.NOT_DELETED))

        composeTestRule
            .onNodeWithText("The model could not be deleted.")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun tapDelete_asksFirst() {
        show(editing)

        composeTestRule.onNodeWithText("Delete model").performScrollTo().performClick()

        assertEquals(listOf("ask"), events)
    }

    @Test
    fun whileAskingToDelete_namesTheModel_andYesDeletes() {
        show(editing.copy(askingToDelete = true))

        composeTestRule.onNodeWithText("Delete Fast?").assertIsDisplayed()
        composeTestRule.onNodeWithText("Delete").performClick()

        assertEquals(listOf("yes"), events)
    }

    @Test
    fun whileAskingToDelete_namesTheSavedModel_notTheTypedName() {
        show(editing.copy(name = "Typed", askingToDelete = true))

        composeTestRule.onNodeWithText("Delete Fast?").assertIsDisplayed()
    }

    @Test
    fun whileAskingToDelete_cancelSaysNo() {
        show(editing.copy(askingToDelete = true))

        composeTestRule.onNodeWithText("Cancel").performClick()

        assertEquals(listOf("no"), events)
    }

    @Test
    fun whenLoadFailed_saysSo() {
        show(ModelUiState.LoadFailed)

        composeTestRule.onNodeWithText("Settings could not be read.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Save").assertDoesNotExist()
    }

    @Test
    fun tapBackArrow_goesBack() {
        show(adding)

        composeTestRule.onNodeWithContentDescription("Back").performClick()

        assertEquals(listOf("back"), events)
    }

    // Testing

    @Test
    fun newModel_hasNoTest() {
        show(adding)

        composeTestRule.onNodeWithText("Test").assertDoesNotExist()
    }

    @Test
    fun savedModel_tapTest_tests() {
        show(editing)

        composeTestRule.onNodeWithText("Test").performScrollTo().performClick()

        assertEquals(listOf("test"), events)
    }

    @Test
    fun withUnsavedChanges_testIsOff_andSaysWhy() {
        show(editing.copy(name = "Faster"))

        composeTestRule.onNodeWithText("Test").performScrollTo().assertIsNotEnabled()
        composeTestRule
            .onNodeWithText("Test uses the saved model. Save to test your changes.")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun whileTesting_showsTheReply_andStopStops() {
        show(editing.copy(test = TestRun(reply = "Hel")))

        composeTestRule.onNodeWithText("Hel").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Test").assertDoesNotExist()
        composeTestRule.onNodeWithText("Stop").performScrollTo().performClick()

        assertEquals(listOf("stop"), events)
    }

    @Test
    fun whenDone_keepsTheReply_andGivesTheTokenCounts() {
        show(editing.copy(test = TestRun("Hello", TestEnd.Finished(StopReason.END, 12, 30))))

        composeTestRule.onNodeWithText("Hello").performScrollTo().assertIsDisplayed()
        composeTestRule
            .onNodeWithText("Done. Tokens in: 12. Tokens out: 30.")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Test").performScrollTo().assertIsEnabled()
    }

    @Test
    fun whenDone_withNoTokenCounts_saysDone() {
        show(editing.copy(test = TestRun("Hello", TestEnd.Finished(StopReason.OTHER, 12, null))))

        composeTestRule.onNodeWithText("Done.").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun whenFiltered_saysSo() {
        val end = TestEnd.Finished(StopReason.CONTENT_FILTER, 12, 30)
        show(editing.copy(test = TestRun("Hel", end)))

        composeTestRule
            .onNodeWithText("The provider's filter stopped the reply.")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun whenStopped_saysSo() {
        show(editing.copy(test = TestRun("Hel", TestEnd.Stopped)))

        composeTestRule.onNodeWithText("Stopped.").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun whenFailed_saysEachErrorInPlainWords() {
        var state by mutableStateOf(editing)
        showState { state }

        ERROR_WORDS.forEach { (error, words) ->
            state = editing.copy(test = TestRun("Part", TestEnd.Failed(error, null)))

            composeTestRule.onNodeWithText(words).performScrollTo().assertIsDisplayed()
        }
        assertEquals(LlmError.entries.toSet(), ERROR_WORDS.keys)
    }

    @Test
    fun whenFailed_withTheProvidersMessage_showsItToo() {
        val end = TestEnd.Failed(LlmError.REJECTED, "Unknown model.")
        show(editing.copy(test = TestRun(end = end)))

        composeTestRule
            .onNodeWithText("The provider rejected the request.")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText("The provider says: Unknown model.")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun whenFailed_withNoProviderMessage_showsOnlyTheError() {
        show(editing.copy(test = TestRun(end = TestEnd.Failed(LlmError.BAD_KEY, null))))

        composeTestRule.onNodeWithText("The provider says", substring = true).assertDoesNotExist()
    }

    private fun choice(label: String) = composeTestRule.onNodeWithText(label).performScrollTo()

    private fun field(label: String) = composeTestRule.onNode(hasText(label) and hasSetTextAction())

    private fun show(state: ModelUiState) = showState { state }

    private fun showState(state: () -> ModelUiState) {
        composeTestRule.setContent {
            AnyTheme {
                ModelScreen(
                    state = state(),
                    onBack = { events += "back" },
                    onNameChange = { events += "name $it" },
                    onProviderChange = { events += "provider ${it.value}" },
                    onProviderModelIdChange = { events += "model id $it" },
                    onEffortChange = { events += "effort $it" },
                    onTokenLimitChange = { events += "limit $it" },
                    onSave = { events += "save" },
                    onAskToDelete = { events += "ask" },
                    onAnswerYes = { events += "yes" },
                    onAnswerNo = { events += "no" },
                    onTest = { events += "test" },
                    onStopTest = { events += "stop" },
                )
            }
        }
    }

    private companion object {
        val ERROR_WORDS =
            mapOf(
                LlmError.NO_KEY to
                    "This model's provider has no key. Add it on the provider's screen.",
                LlmError.BAD_KEY to "The provider did not accept the key.",
                LlmError.RATE_LIMIT to "The provider says to slow down. Try again later.",
                LlmError.OFFLINE to "Could not reach the provider. Check the connection.",
                LlmError.TIMEOUT to "The provider took too long to answer.",
                LlmError.REJECTED to "The provider rejected the request.",
                LlmError.OUT_OF_TOKENS to
                    "The reply used up the token limit. Thinking counts toward it.",
                LlmError.OTHER to "Something went wrong.",
            )

        val GEMINI = testProvider(id = "p1", name = "Gemini")
        val CLAUDE = testProvider(id = "p2", name = "Claude", type = ProviderType.CLAUDE)
        val FAST = testModel(id = "m1", providerId = "p1", name = "Fast")

        val adding = ModelUiState.Form(providers = listOf(GEMINI, CLAUDE), provider = GEMINI)
        val editing =
            ModelUiState.Form(
                providers = listOf(GEMINI),
                provider = GEMINI,
                saved = FAST,
                name = FAST.name,
                providerModelId = FAST.providerModelId,
                effort = FAST.effort,
                tokenLimit = FAST.tokenLimit.toString(),
            )
    }
}
