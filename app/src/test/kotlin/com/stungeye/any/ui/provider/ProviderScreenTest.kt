package com.stungeye.any.ui.provider

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stungeye.any.testing.TEST_KEY
import com.stungeye.any.testing.testProvider
import com.stungeye.any.ui.common.TypedKey
import com.stungeye.any.ui.theme.AnyTheme
import com.stungeye.llm.ProviderProblem
import com.stungeye.llm.ProviderType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProviderScreenTest {

    @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<Any>()
    private val newForm = ProviderUiState.Form()
    private val savedForm =
        ProviderUiState.Form(
            saved = testProvider(),
            name = "Gemini",
            type = ProviderType.OPENAI_COMPATIBLE,
            baseUrl = "https://example.com/v1",
        )

    // States

    @Test
    fun providerScreen_whileLoading_showsNoForm() {
        show(ProviderUiState.Loading)

        composeTestRule.onNodeWithText("Save").assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("Back").assertIsEnabled()
    }

    @Test
    fun providerScreen_whenLoadFailed_saysSo() {
        show(ProviderUiState.LoadFailed)

        composeTestRule.onNodeWithText("Settings could not be read.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Save").assertDoesNotExist()
    }

    @Test
    fun providerScreen_newProvider_offersNoDelete() {
        show(newForm)

        composeTestRule.onNodeWithText("Add provider").assertIsDisplayed()
        composeTestRule.onNodeWithText("Delete provider").assertDoesNotExist()
        composeTestRule.onNodeWithText("Delete key").assertDoesNotExist()
        composeTestRule.onNodeWithText("Key needed").assertDoesNotExist()
    }

    @Test
    fun providerScreen_savedProvider_showsWhatIsSaved() {
        show(savedForm)

        composeTestRule.onNodeWithText("Edit provider").assertIsDisplayed()
        field("Name").assert(hasText("Gemini"))
        field("Base URL").assert(hasText("https://example.com/v1"))
    }

    // Type

    @Test
    fun providerScreen_newProvider_showsWhichTypeIsPicked() {
        show(newForm.copy(type = ProviderType.CLAUDE))

        composeTestRule.onNodeWithText("Claude").assertIsSelected()
        composeTestRule.onNodeWithText("OpenRouter").assertIsNotSelected()
        composeTestRule.onNodeWithText("OpenAI-compatible").assertIsNotSelected()
        composeTestRule.onNodeWithText("OpenAI").assertIsNotSelected()
    }

    @Test
    fun providerScreen_tapType_picksIt() {
        show(newForm)

        composeTestRule.onNodeWithText("OpenRouter").performClick()

        assertEquals(listOf<Any>(ProviderType.OPENROUTER), events)
    }

    @Test
    fun providerScreen_tapGemini_picksIt() {
        show(newForm)

        composeTestRule.onNodeWithText("Gemini").performClick()

        assertEquals(listOf<Any>(ProviderType.GEMINI), events)
    }

    @Test
    fun providerScreen_savedProvider_showsItsTypeOnly() {
        show(savedForm.copy(type = ProviderType.CLAUDE))

        composeTestRule.onNodeWithText("Claude").assertIsDisplayed()
        composeTestRule.onNodeWithText("OpenRouter").assertDoesNotExist()
        composeTestRule.onNodeWithText("OpenAI-compatible").assertDoesNotExist()
    }

    // Typing

    @Test
    fun providerScreen_typingAName_reportsIt() {
        show(newForm)

        field("Name").performTextInput("Claude")

        assertEquals("Claude", events.first())
    }

    @Test
    fun providerScreen_typingAUrl_reportsIt() {
        show(newForm)

        field("Base URL").performTextInput("https://example.com/v1")

        assertEquals("https://example.com/v1", events.first())
    }

    // Rotation and Save may come right after the last edit.
    @Test
    fun providerScreen_typingAKey_reportsItAtOnce() {
        show(newForm)
        field("Key").performScrollTo()
        composeTestRule.mainClock.autoAdvance = false

        field("Key").performTextInput(TEST_KEY)

        assertEquals(listOf<Any>(TypedKey(TEST_KEY)), events)
    }

    @Test
    fun providerScreen_typedKey_isDrawnAsDots_andMarkedAsAPassword() {
        show(newForm.copy(key = TypedKey(TEST_KEY)))

        field("Key").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
        assertEquals(setOf('•'), drawnText(field("Key")).toSet())
    }

    // Key status

    @Test
    fun providerScreen_withAKey_saysKeySaved_andOffersANewOneOrDelete() {
        show(savedForm.copy(hasKey = true))

        composeTestRule
            .onNodeWithText("Key saved. Changing the host deletes it.")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Delete key").assertExists()
        field("New key").assertExists()
    }

    @Test
    fun providerScreen_savedWithNoKey_saysKeyNeeded() {
        show(savedForm.copy(hasKey = false))

        composeTestRule.onNodeWithText("Key needed").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Delete key").assertDoesNotExist()
        field("Key").assertExists()
    }

    // Invalid input

    @Test
    fun providerScreen_emptyName_saysWhy() {
        show(newForm.copy(problems = setOf(ProviderProblem.NAME_EMPTY)))

        field("Name").assert(hasText("Enter a name"))
    }

    @Test
    fun providerScreen_emptyUrl_saysWhy() {
        show(newForm.copy(problems = setOf(ProviderProblem.BASE_URL_EMPTY)))

        field("Base URL").assert(hasText("Enter a base URL"))
    }

    @Test
    fun providerScreen_urlNotHttps_saysWhy() {
        show(newForm.copy(problems = setOf(ProviderProblem.BASE_URL_NOT_HTTPS)))

        field("Base URL").assert(hasText("Enter a full address that starts with https://"))
    }

    @Test
    fun providerScreen_urlUnusable_saysWhy() {
        show(newForm.copy(problems = setOf(ProviderProblem.BASE_URL_UNUSABLE)))

        field("Base URL")
            .assert(hasText("Check the address for a mistake, such as a bad port or a space"))
    }

    @Test
    fun providerScreen_urlWithExtras_saysWhy() {
        show(newForm.copy(problems = setOf(ProviderProblem.BASE_URL_HAS_EXTRAS)))

        field("Base URL").assert(hasText("Leave out any user name, ? or #"))
    }

    @Test
    fun providerScreen_blankKey_saysWhy() {
        show(newForm.copy(keyIsBlank = true))

        field("Key").assert(hasText("The key is only spaces"))
    }

    @Test
    fun providerScreen_keyWithASpaceInside_saysWhy() {
        show(newForm.copy(keyHasSpace = true))

        field("Key").assert(hasText("The key has a space or line break in it. Paste it again."))
    }

    // Saving and failures

    @Test
    fun providerScreen_tapSave_saves() {
        show(newForm)

        composeTestRule.onNodeWithText("Save").performScrollTo().performClick()

        assertEquals(listOf<Any>("save"), events)
    }

    @Test
    fun providerScreen_providerNotSaved_saysSo() {
        assertShowsFailure(ProviderFailure.PROVIDER_NOT_SAVED, "The provider could not be saved.")
    }

    @Test
    fun providerScreen_keyNotSaved_saysTheProviderWasSaved() {
        assertShowsFailure(
            ProviderFailure.KEY_NOT_SAVED,
            "The provider was saved, but its key was not.",
        )
    }

    @Test
    fun providerScreen_providerNotDeleted_saysSo() {
        assertShowsFailure(
            ProviderFailure.PROVIDER_NOT_DELETED,
            "The provider could not be deleted.",
        )
    }

    @Test
    fun providerScreen_keyNotDeleted_saysSo() {
        assertShowsFailure(ProviderFailure.KEY_NOT_DELETED, "The key could not be deleted.")
    }

    // Deleting

    @Test
    fun providerScreen_tapDeleteProvider_asks() {
        show(savedForm)

        composeTestRule.onNodeWithText("Delete provider").performScrollTo().performClick()

        assertEquals(listOf<Any>(ProviderQuestion.DELETE_PROVIDER), events)
    }

    @Test
    fun providerScreen_tapDeleteKey_asks() {
        show(savedForm.copy(hasKey = true))

        composeTestRule.onNodeWithText("Delete key").performScrollTo().performClick()

        assertEquals(listOf<Any>(ProviderQuestion.DELETE_KEY), events)
    }

    @Test
    fun providerScreen_askingToDeleteTheProvider_namesTheSavedOne_andWhatGoesWithIt() {
        show(savedForm.copy(name = "Typed", asking = ProviderQuestion.DELETE_PROVIDER))

        inDialog("Delete Gemini?").assertIsDisplayed()
        inDialog("Its key and its models are deleted too.").assertIsDisplayed()
    }

    @Test
    fun providerScreen_askingToDeleteTheKey_saysSo() {
        show(savedForm.copy(hasKey = true, asking = ProviderQuestion.DELETE_KEY))

        inDialog("Delete the key for Gemini?").assertIsDisplayed()
    }

    @Test
    fun providerScreen_tapDeleteInTheDialog_answersYes() {
        show(savedForm.copy(asking = ProviderQuestion.DELETE_PROVIDER))

        inDialog("Delete").performClick()

        assertEquals(listOf<Any>("yes"), events)
    }

    @Test
    fun providerScreen_tapCancelInTheDialog_answersNo() {
        show(savedForm.copy(asking = ProviderQuestion.DELETE_PROVIDER))

        inDialog("Cancel").performClick()

        assertEquals(listOf<Any>("no"), events)
    }

    // Back

    @Test
    fun providerScreen_tapBackArrow_goesBack() {
        show(newForm)

        composeTestRule.onNodeWithContentDescription("Back").performClick()

        assertEquals(listOf<Any>("back"), events)
    }

    // Leaving would cancel the save, and Settings could show the key as it was before.
    @Test
    fun providerScreen_whileBusy_cannotBeLeftOrChanged() {
        show(savedForm.copy(hasKey = true, isBusy = true))

        pressBack()

        assertFalse(composeTestRule.activity.isFinishing)
        composeTestRule.onNodeWithContentDescription("Back").assertIsNotEnabled()
        composeTestRule.onNodeWithText("Save").assertIsNotEnabled()
        composeTestRule.onNodeWithText("Delete provider").assertIsNotEnabled()
        composeTestRule.onNodeWithText("Delete key").assertIsNotEnabled()
    }

    @Test
    fun providerScreen_whenNotBusy_systemBackIsNotCaught() {
        show(savedForm)

        pressBack()

        assertTrue(composeTestRule.activity.isFinishing)
    }

    private fun assertShowsFailure(failure: ProviderFailure, message: String) {
        show(savedForm.copy(failure = failure))

        composeTestRule.onNodeWithText(message).performScrollTo().assertIsDisplayed()
    }

    private fun field(label: String) = composeTestRule.onNode(hasText(label) and hasSetTextAction())

    private fun drawnText(field: SemanticsNodeInteraction): String {
        val layouts = mutableListOf<TextLayoutResult>()
        field.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single().layoutInput.text.text
    }

    private fun inDialog(text: String) =
        composeTestRule.onNode(hasText(text) and hasAnyAncestor(isDialog()))

    private fun pressBack() {
        composeTestRule.runOnUiThread {
            composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeTestRule.waitForIdle()
    }

    private fun show(state: ProviderUiState) {
        composeTestRule.setContent {
            AnyTheme {
                ProviderScreen(
                    state = state,
                    onBack = { events += "back" },
                    onNameChange = { events += it },
                    onTypeChange = { events += it },
                    onBaseUrlChange = { events += it },
                    onKeyChange = { events += it },
                    onSave = { events += "save" },
                    onAsk = { events += it },
                    onAnswerYes = { events += "yes" },
                    onAnswerNo = { events += "no" },
                )
            }
        }
    }
}
