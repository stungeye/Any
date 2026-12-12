package com.stungeye.any.ui.sharedrepo

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stungeye.any.apps.SavedRepo
import com.stungeye.any.testing.FakeSharedRepo
import com.stungeye.any.testing.TEST_REPO
import com.stungeye.any.testing.TEST_REPO_URL
import com.stungeye.any.testing.TEST_TOKEN
import com.stungeye.any.testing.showsCharacters
import com.stungeye.any.testing.spelledOut
import com.stungeye.any.ui.common.TypedKey
import com.stungeye.any.ui.theme.AnyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SharedRepoScreenTest {

    @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<Any>()
    private val emptyForm = SharedRepoUiState.Form()
    private val savedForm =
        SharedRepoUiState.Form(saved = SavedRepo(TEST_REPO, hasToken = true), url = TEST_REPO_URL)

    @Test
    fun whileLoading_showsNoForm() {
        show(SharedRepoUiState.Loading)

        composeTestRule.onNodeWithText("Shared repo").assertIsDisplayed()
        composeTestRule.onNodeWithText("Save").assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("Back").assertIsEnabled()
    }

    @Test
    fun withNoRepo_offersNothingToDelete() {
        show(emptyForm)

        composeTestRule.onNodeWithText("Token saved").assertDoesNotExist()
        composeTestRule.onNodeWithText("Delete token").assertDoesNotExist()
        composeTestRule.onNodeWithText("Remove shared repo").assertDoesNotExist()
        field("Token").assertExists()
    }

    @Test
    fun withARepoAndAToken_showsTheUrl_andSaysTokenSaved() {
        show(savedForm)

        field("Folder URL").assert(hasText(TEST_REPO_URL))
        composeTestRule.onNodeWithText("Token saved").performScrollTo().assertIsDisplayed()
        field("New token").assert(showsCharacters(0))
    }

    // As after the folder's file was damaged.
    @Test
    fun withATokenButNoRepo_canStillDeleteTheToken() {
        show(emptyForm.copy(saved = SavedRepo(folder = null, hasToken = true)))

        composeTestRule.onNodeWithText("Delete token").performScrollTo().performClick()

        assertEquals(listOf<Any>(SharedRepoQuestion.DELETE_TOKEN), events)
    }

    // Typing

    @Test
    fun typingAUrl_reportsIt() {
        show(emptyForm)

        field("Folder URL").performTextInput(TEST_REPO_URL)

        assertEquals(TEST_REPO_URL, events.first())
    }

    @Test
    fun typingAToken_reportsIt() {
        show(emptyForm)

        field("Token").performScrollTo().performTextInput(TEST_TOKEN)

        assertEquals(TypedKey(TEST_TOKEN), events.first())
    }

    @Test
    fun typedToken_isAPassword_andReadsAsDots() {
        show(emptyForm.copy(token = TypedKey(TEST_TOKEN)))

        field("Token")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
            .assert(
                SemanticsMatcher("reads as dots") {
                    it.config[SemanticsProperties.EditableText].text ==
                        "•".repeat(TEST_TOKEN.length)
                }
            )
    }

    // Problems

    @Test
    fun aUrlThatIsNotAFolder_saysWhatOneLooksLike() {
        show(emptyForm.copy(urlIsNotAFolder = true))

        field("Folder URL")
            .assert(hasText("This is not the URL of a GitHub folder.", substring = true))
    }

    @Test
    fun aBlankToken_saysSo() {
        show(emptyForm.copy(tokenIsBlank = true))

        field("Token").assert(hasText("The token is only spaces"))
    }

    @Test
    fun aTokenWithASpaceInside_saysSo() {
        show(emptyForm.copy(tokenHasSpace = true))

        field("Token").assert(hasText("The token has a space or line break in it. Paste it again."))
    }

    @Test
    fun repoNotSaved_saysSo() {
        assertShowsFailure(
            SharedRepoFailure.REPO_NOT_SAVED,
            "The shared repo could not be saved.",
        )
    }

    @Test
    fun tokenNotSaved_saysTheRepoWasSaved() {
        assertShowsFailure(
            SharedRepoFailure.TOKEN_NOT_SAVED,
            "The shared repo was saved, but its token was not.",
        )
    }

    @Test
    fun repoNotRemoved_saysSo() {
        assertShowsFailure(
            SharedRepoFailure.REPO_NOT_REMOVED,
            "The shared repo could not be removed.",
        )
    }

    @Test
    fun tokenNotDeleted_saysSo() {
        assertShowsFailure(
            SharedRepoFailure.TOKEN_NOT_DELETED,
            "The token could not be deleted.",
        )
    }

    // Saving and deleting

    @Test
    fun tapSave_saves() {
        show(emptyForm)

        composeTestRule.onNodeWithText("Save").performScrollTo().performClick()

        assertEquals(listOf<Any>("save"), events)
    }

    @Test
    fun tapRemove_asks() {
        show(savedForm)

        composeTestRule.onNodeWithText("Remove shared repo").performScrollTo().performClick()

        assertEquals(listOf<Any>(SharedRepoQuestion.REMOVE_REPO), events)
    }

    @Test
    fun askingToRemove_saysWhatGoesAndWhatStays() {
        show(savedForm.copy(asking = SharedRepoQuestion.REMOVE_REPO))

        inDialog("Remove the shared repo?").assertIsDisplayed()
        inDialog("Any forgets its URL and token. Apps already installed stay.").assertIsDisplayed()
        inDialog("Remove").performClick()

        assertEquals(listOf<Any>("yes"), events)
    }

    @Test
    fun askingToDeleteTheToken_canBeCancelled() {
        show(savedForm.copy(asking = SharedRepoQuestion.DELETE_TOKEN))

        inDialog("Delete the token?").assertIsDisplayed()
        inDialog("Delete").assertIsDisplayed()
        inDialog("Cancel").performClick()

        assertEquals(listOf<Any>("no"), events)
    }

    // Settings would show the token as it was before the save, which goes on.
    @Test
    fun whileBusy_cannotBeLeftOrChanged() {
        show(savedForm.copy(isBusy = true))

        composeTestRule.runOnUiThread {
            composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeTestRule.waitForIdle()

        assertFalse(composeTestRule.activity.isFinishing)
        composeTestRule.onNodeWithContentDescription("Back").assertIsNotEnabled()
        listOf("Save", "Remove shared repo", "Delete token").forEach {
            composeTestRule.onNodeWithText(it).assertIsNotEnabled()
        }
        // The field has no way to take text while it is off, so it is found by its label alone.
        listOf("Folder URL", "New token").forEach {
            composeTestRule.onNodeWithText(it).assertIsNotEnabled()
        }
    }

    // The route

    @Test
    fun route_afterSaving_closesOnce() {
        val repo = FakeSharedRepo()
        composeTestRule.setContent { NewRoute(repo) }
        field("Folder URL").performTextInput(TEST_REPO_URL)
        field("Token").performScrollTo().performTextInput(TEST_TOKEN)

        composeTestRule.onNodeWithText("Save").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf<Any>("close"), events)
        assertEquals(TEST_REPO, repo.folder)
        assertEquals(TEST_TOKEN, repo.token)
    }

    // Core rule: tokens are stored encrypted, so a typed one must not reach saved state
    @Test
    fun nothingTyped_isInSavedState() {
        val registry = SaveableStateRegistry(restoredValues = null, canBeSaved = { true })
        composeTestRule.setContent {
            CompositionLocalProvider(LocalSaveableStateRegistry provides registry) {
                // Proves that the check below would see a saved value.
                rememberSaveable { "saved-on-purpose" }
                NewRoute(FakeSharedRepo())
            }
        }
        field("Folder URL").performTextInput("typed-url")
        field("Token").performScrollTo().performTextInput(TEST_TOKEN)

        val saved = composeTestRule.runOnIdle { registry.performSave().spelledOut() }

        assertTrue(saved, "saved-on-purpose" in saved)
        listOf("typed-url", TEST_TOKEN).forEach { assertFalse(it, it in saved) }
    }

    @Composable
    private fun NewRoute(repo: FakeSharedRepo) {
        val viewModel = remember { SharedRepoViewModel(repo) }
        AnyTheme { SharedRepoRoute(viewModel, onClose = { events += "close" }) }
    }

    private fun assertShowsFailure(failure: SharedRepoFailure, message: String) {
        show(savedForm.copy(failure = failure))

        composeTestRule.onNodeWithText(message).performScrollTo().assertIsDisplayed()
    }

    private fun field(label: String) = composeTestRule.onNode(hasText(label) and hasSetTextAction())

    private fun inDialog(text: String) =
        composeTestRule.onNode(hasText(text) and hasAnyAncestor(isDialog()))

    private fun show(state: SharedRepoUiState) {
        composeTestRule.setContent {
            AnyTheme {
                SharedRepoScreen(
                    state = state,
                    onBack = { events += "back" },
                    onUrlChange = { events += it },
                    onTokenChange = { events += it },
                    onSave = { events += "save" },
                    onAsk = { events += it },
                    onAnswerYes = { events += "yes" },
                    onAnswerNo = { events += "no" },
                )
            }
        }
    }
}
