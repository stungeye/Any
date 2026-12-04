package com.stungeye.any.ui.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stungeye.any.apps.AssetReader
import com.stungeye.any.runtime.PageDialog
import com.stungeye.any.runtime.PageError
import com.stungeye.any.runtime.PageListener
import com.stungeye.any.testing.testApp
import com.stungeye.any.ui.theme.AnyTheme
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

    @Test
    fun errorBar_withOneError_saysSomethingWentWrong() {
        show(AppUiState.Running(testApp(), errors = PageErrors(ERROR, count = 1)))

        composeTestRule.onNodeWithText("Something went wrong in this app.").assertIsDisplayed()
        composeTestRule.onNodeWithText(ERROR.message).assertDoesNotExist()
    }

    @Test
    fun errorBar_withSeveralErrors_countsThem() {
        show(AppUiState.Running(testApp(), errors = PageErrors(ERROR, count = 3)))

        composeTestRule
            .onNodeWithText("Something went wrong in this app (3 errors).")
            .assertIsDisplayed()
    }

    @Test
    fun errorBar_details_showsTheFirstErrorsMessagePlaceAndStack() {
        show(AppUiState.Running(testApp(), errors = PageErrors(ERROR, count = 1)))

        composeTestRule.onNodeWithText("Details").performClick()

        composeTestRule.onNodeWithText(ERROR.message).assertIsDisplayed()
        composeTestRule.onNodeWithText("Line 3, column 5").assertIsDisplayed()
        composeTestRule.onNodeWithText("Error: boom\n    at add").assertIsDisplayed()
    }

    @Test
    fun errorBar_details_onceOpen_isGone() {
        show(AppUiState.Running(testApp(), errors = PageErrors(ERROR, count = 1)))

        composeTestRule.onNodeWithText("Details").performClick()

        composeTestRule
            .onNodeWithText("details", substring = true, ignoreCase = true)
            .assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("Dismiss").assertIsDisplayed()
    }

    @Test
    fun errorBar_details_withNoPlace_leavesItOut() {
        val error = PageError("Uncaught (in promise) nope", null, null, null)
        show(AppUiState.Running(testApp(), errors = PageErrors(error, count = 1)))

        composeTestRule.onNodeWithText("Details").performClick()

        composeTestRule.onNodeWithText(error.message).assertIsDisplayed()
        composeTestRule.onNodeWithText("Line", substring = true).assertDoesNotExist()
    }

    @Test
    fun errorBar_dismiss_dismissesTheErrors() {
        show(AppUiState.Running(testApp(), errors = PageErrors(ERROR, count = 1)))

        composeTestRule.onNodeWithContentDescription("Dismiss").performClick()

        assertEquals(1, dismissals)
    }

    private fun show(state: AppUiState) {
        composeTestRule.setContent {
            AnyTheme {
                AppScreen(
                    state,
                    NO_ASSETS,
                    IGNORED_PAGE,
                    onBack = { backs++ },
                    onAnswerDialog = { answers += it },
                    onDismissErrors = { dismissals++ },
                )
            }
        }
    }

    private companion object {
        val NO_ASSETS = AssetReader { "" }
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

                override fun onCrash() {}

                override fun onClosed() {}
            }
    }
}
