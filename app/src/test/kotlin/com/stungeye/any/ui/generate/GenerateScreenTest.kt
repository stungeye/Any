package com.stungeye.any.ui.generate

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stungeye.any.generator.MakeFailure
import com.stungeye.any.generator.ReplyProblem
import com.stungeye.any.testing.testModel
import com.stungeye.any.ui.theme.AnyTheme
import com.stungeye.llm.LlmError
import com.stungeye.llm.SavedModelId
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GenerateScreenTest {

    @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<String>()

    @Test
    fun noModels_saysToAddOne_andMakeIsOff() {
        show(GenerateUiState.Form(emptyList(), picked = null, description = "A focus timer."))

        composeTestRule
            .onNodeWithText("Add a model in Settings first.")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Make").assertIsNotEnabled()
    }

    @Test
    fun ready_offersEachModel_withThePickedOneSelected() {
        show(ready)

        composeTestRule.onNodeWithText("New app").assertIsDisplayed()
        composeTestRule.onNodeWithText("Smart").assertIsSelected()
        composeTestRule.onNodeWithText("Fast").assertIsNotSelected()
        composeTestRule.onNodeWithText("Make").assertIsEnabled()
    }

    @Test
    fun ready_withNoDescription_cannotMake() {
        show(ready.copy(description = ""))

        composeTestRule.onNodeWithText("Make").assertIsNotEnabled()
    }

    @Test
    fun ready_typingAPickAndMake_areSent() {
        show(ready.copy(description = ""))

        composeTestRule
            .onNode(hasText("Describe the app") and hasSetTextAction())
            .performTextInput("A tea timer.")
        composeTestRule.onNodeWithText("Fast").performClick()

        assertEquals(listOf("describe A tea timer.", "pick m1"), events)
    }

    @Test
    fun ready_make_isSent() {
        show(ready)

        composeTestRule.onNodeWithText("Make").performClick()

        assertEquals(listOf("make"), events)
    }

    @Test
    fun making_showsAboutHowManyTokens_andTheTime_withStop() {
        show(ready.copy(progress = MakeProgress(tokens = 312, seconds = 65)))

        composeTestRule
            .onNodeWithText("About 312 tokens in 1:05")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Make").assertDoesNotExist()
        composeTestRule.onNodeWithText("Stop").performScrollTo().performClick()
        assertEquals(listOf("stop"), events)
    }

    @Test
    fun making_beforeAnyTextComes_showsOnlyTheTime() {
        show(ready.copy(progress = MakeProgress(tokens = 0, seconds = 7)))

        composeTestRule
            .onNodeWithText("Waiting for the model: 0:07")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun making_theDescriptionAndModelCannotChange() {
        show(ready.copy(progress = MakeProgress()))

        composeTestRule
            .onNode(hasText("Describe the app") and hasText("A focus timer."))
            .assertIsNotEnabled()
        composeTestRule.onNodeWithText("Fast").assertIsNotEnabled()
    }

    @Test
    fun making_backArrow_isSent() {
        show(ready.copy(progress = MakeProgress()))

        composeTestRule.onNodeWithContentDescription("Back").performClick()

        assertEquals(listOf("back"), events)
    }

    @Test
    fun making_systemBack_isSent() {
        show(ready.copy(progress = MakeProgress()))

        composeTestRule.runOnUiThread {
            composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeTestRule.waitForIdle()

        assertEquals(listOf("back"), events)
    }

    @Test
    fun askingToStop_stop_stopsAndLeaves() {
        show(ready.copy(progress = MakeProgress(), askingToStop = true))

        composeTestRule.onNodeWithText("Stop making this app?").assertIsDisplayed()
        composeTestRule.onNodeWithText("Stop and leave").performClick()

        assertEquals(listOf("stop and leave"), events)
    }

    @Test
    fun askingToStop_keepMaking_isSent() {
        show(ready.copy(progress = MakeProgress(), askingToStop = true))

        composeTestRule.onNodeWithText("Keep making").performClick()

        assertEquals(listOf("keep making"), events)
    }

    @Test
    fun failed_saysWhy_andKeepsTheDescription() {
        show(ready.copy(ended = MakeEnd.Failed(MakeFailure.BadReply(ReplyProblem.MISSING_PART))))

        composeTestRule
            .onNodeWithText("The reply was missing part of the app. Try again.")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("A focus timer.").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Make").assertIsEnabled()
    }

    @Test
    fun cutOff_saysToRaiseTheLimit() {
        show(ready.copy(ended = MakeEnd.Failed(MakeFailure.CutOff)))

        composeTestRule
            .onNodeWithText(
                "The reply was cut off by the model's token limit. " +
                    "Raise it in Settings and try again."
            )
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun callFailed_saysWhy_andWhatTheProviderSaid() {
        show(
            ready.copy(
                ended = MakeEnd.Failed(MakeFailure.CallFailed(LlmError.BAD_KEY, "Key revoked."))
            )
        )

        composeTestRule
            .onNodeWithText("The provider did not accept the key.")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithText("The provider says: Key revoked.")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun stopped_saysNothingWasSaved() {
        show(ready.copy(ended = MakeEnd.Stopped))

        composeTestRule
            .onNodeWithText("Stopped. Nothing was saved.")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun change_asksWhatShouldChange_andOffersChange() {
        show(ready.copy(changing = true))

        composeTestRule.onNodeWithText("Change app").assertIsDisplayed()
        composeTestRule.onNode(hasSetTextAction() and hasText("What should change?")).assertExists()
        composeTestRule.onNodeWithText("Change").performScrollTo().performClick()
        composeTestRule.onNodeWithText("New app").assertDoesNotExist()
        assertEquals(listOf("make"), events)
    }

    @Test
    fun change_askingToStop_asksAboutChanging() {
        show(ready.copy(changing = true, progress = MakeProgress(), askingToStop = true))

        composeTestRule.onNodeWithText("Stop changing this app?").assertIsDisplayed()
        composeTestRule.onNodeWithText("Nothing is changed.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Keep changing").assertIsDisplayed()
    }

    @Test
    fun fix_saysHowManyErrors_andFixesWithNoNote() {
        show(ready.copy(changing = true, errorsToFix = 3, description = ""))

        composeTestRule.onNodeWithText("Fix app").assertIsDisplayed()
        composeTestRule.onNodeWithText("Fixing 3 errors").assertIsDisplayed()
        composeTestRule.onNode(hasSetTextAction() and hasText("Note (optional)")).assertExists()
        composeTestRule.onNodeWithText("Fix").performScrollTo().assertIsEnabled().performClick()
        assertEquals(listOf("make"), events)
    }

    @Test
    fun fix_ofOneError_saysSo() {
        show(ready.copy(changing = true, errorsToFix = 1))

        composeTestRule.onNodeWithText("Fixing 1 error").assertIsDisplayed()
    }

    @Test
    fun fix_askingToStop_asksAboutFixing() {
        show(
            ready.copy(
                changing = true,
                errorsToFix = 2,
                progress = MakeProgress(),
                askingToStop = true,
            )
        )

        composeTestRule.onNodeWithText("Stop fixing this app?").assertIsDisplayed()
        composeTestRule.onNodeWithText("Nothing is changed.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Keep fixing").assertIsDisplayed()
    }

    @Test
    fun loadFailed_saysSo() {
        show(GenerateUiState.LoadFailed)

        composeTestRule.onNodeWithText("Settings could not be read.").assertIsDisplayed()
    }

    private fun show(state: GenerateUiState) {
        composeTestRule.setContent {
            AnyTheme {
                GenerateScreen(
                    state = state,
                    onBack = { events += "back" },
                    onDescriptionChange = { events += "describe $it" },
                    onPickModel = { events += "pick ${it.value}" },
                    onMake = { events += "make" },
                    onStop = { events += "stop" },
                    onKeepMaking = { events += "keep making" },
                    onStopAndLeave = { events += "stop and leave" },
                )
            }
        }
    }

    private companion object {
        val ready =
            GenerateUiState.Form(
                models =
                    listOf(
                        testModel(id = "m1", name = "Fast"),
                        testModel(id = "m2", name = "Smart"),
                    ),
                picked = SavedModelId("m2"),
                description = "A focus timer.",
            )
    }
}
