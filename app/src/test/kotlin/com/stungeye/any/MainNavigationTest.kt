package com.stungeye.any

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stungeye.any.generator.Generator
import com.stungeye.any.testing.FakeAppStore
import com.stungeye.any.testing.FakeLlm
import com.stungeye.any.testing.FakeSharedRepo
import com.stungeye.any.testing.NEW_APP_REPLY
import com.stungeye.any.testing.TEST_KEY
import com.stungeye.any.testing.testApp
import com.stungeye.any.testing.testModel
import com.stungeye.any.testing.testProvider
import com.stungeye.any.ui.theme.AnyTheme
import com.stungeye.llm.LlmEvent
import com.stungeye.llm.StopReason
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainNavigationTest {

    @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val llm = FakeLlm()
    private val apps = FakeAppStore()
    private var syncs = 0

    // Leaving would cancel the save, and Settings could show the key as it was before.
    @Test
    fun back_whileSaving_staysOnTheForm_untilTheSaveIsDone() {
        showNavigation()
        composeTestRule.onNodeWithContentDescription("Settings").performClick()
        composeTestRule.onNodeWithText("Add provider").performClick()
        field("Name").performTextInput("Gemini")
        field("Base URL").performTextInput("https://example.com/v1")
        field("Key").performScrollTo().performTextInput(TEST_KEY)
        llm.gate = CompletableDeferred()
        composeTestRule.onNodeWithText("Save").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        pressBack()

        assertFalse(composeTestRule.activity.isFinishing)
        composeTestRule.onNodeWithText("Save").assertExists()
        llm.gate?.complete(Unit)
        composeTestRule.waitUntil { llm.savedKeys.isNotEmpty() }
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasText("Gemini") and hasText("Key saved")).assertExists()
        assertEquals(TEST_KEY, llm.savedKeys.values.single())
    }

    // The closed form is still on screen for a moment, fading out, and its ViewModel with it.
    @Test
    fun addProvider_againWhileTheLastFormIsClosing_staysOpen() {
        showNavigation()
        composeTestRule.onNodeWithContentDescription("Settings").performClick()
        composeTestRule.onNodeWithText("Add provider").performClick()
        field("Name").performTextInput("Gemini")
        field("Base URL").performTextInput("https://example.com/v1")
        // Scrolling needs the clock, so it happens before the clock stops.
        val save = composeTestRule.onNodeWithText("Save").performScrollTo()
        composeTestRule.mainClock.autoAdvance = false

        save.performClick()
        composeTestRule.mainClock.advanceTimeUntil(5_000) {
            composeTestRule
                .onAllNodes(hasText("Add provider") and hasClickAction())
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        // As TalkBack does. A finger would hit the closing form, which is drawn on top.
        composeTestRule
            .onNode(hasText("Add provider") and hasClickAction())
            .performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.mainClock.advanceTimeBy(2_000)
        composeTestRule.waitForIdle()

        field("Name").assertIsDisplayed()
        composeTestRule.onAllNodes(hasText("Save")).assertCountEquals(1)
    }

    // The made app opens in place of the New app screen, and the list has it on Back.
    @Test
    fun newApp_make_opensTheApp_andBackListsIt() {
        llm.add(testProvider(), TEST_KEY)
        llm.addModel(testModel())
        showNavigation()
        composeTestRule.onNodeWithContentDescription("New app").performClick()
        field("Describe the app").performTextInput("A focus timer.")

        composeTestRule.onNodeWithText("Make").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Stop").assertExists()
        composeTestRule.waitUntil(5_000) { llm.requests.isNotEmpty() }
        llm.replies.trySend(LlmEvent.Text(NEW_APP_REPLY))
        llm.replies.trySend(LlmEvent.Done(StopReason.END, null, null))
        composeTestRule.waitUntil(5_000) { apps.apps.isNotEmpty() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Make").assertDoesNotExist()
        pressBack()

        composeTestRule.onNodeWithText("Any").assertIsDisplayed()
        composeTestRule
            .onNode(hasText("Pomodoro") and hasText("A focus timer."))
            .assertIsDisplayed()
    }

    // The App screen comes back with the new version, and Back from it goes to the list.
    @Test
    fun changeApp_change_showsTheNewVersion_andBackListsIt() {
        llm.add(testProvider(), TEST_KEY)
        llm.addModel(testModel())
        runBlocking { apps.save(testApp(name = "Tally")) }
        showNavigation()
        composeTestRule.onNodeWithText("Tally").performClick()
        composeTestRule.onNodeWithContentDescription("More options").performClick()
        composeTestRule.onNodeWithText("Change app").performClick()
        field("What should change?").performTextInput("Call it Counter.")

        composeTestRule.onNodeWithText("Change").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.waitUntil(5_000) { llm.requests.isNotEmpty() }
        llm.replies.trySend(LlmEvent.Text(RENAME_REPLY))
        llm.replies.trySend(LlmEvent.Done(StopReason.END, null, null))
        composeTestRule.waitUntil(5_000) { apps.previous.isNotEmpty() }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("What should change?").assertDoesNotExist()
        composeTestRule.onNodeWithText("Counter").assertIsDisplayed()
        pressBack()
        composeTestRule.onNodeWithText("Any").assertIsDisplayed()
    }

    @Test
    fun changeApp_back_returnsToTheApp() {
        runBlocking { apps.save(testApp(name = "Tally")) }
        showNavigation()
        composeTestRule.onNodeWithText("Tally").performClick()
        composeTestRule.onNodeWithContentDescription("More options").performClick()
        composeTestRule.onNodeWithText("Change app").performClick()
        composeTestRule.onNodeWithText("Add a model in Settings first.").assertExists()

        pressBack()

        composeTestRule.onNodeWithText("Tally").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("More options").assertIsDisplayed()
    }

    @Test
    fun sync_showsTheDialog_andCancelClosesIt() {
        showNavigation()

        composeTestRule.onNodeWithContentDescription("Sync").performClick()
        composeTestRule.onNodeWithContentDescription("Syncing").assertIsDisplayed()
        assertEquals(1, syncs)

        composeTestRule.onNodeWithText("Cancel").performClick()
        composeTestRule.onNodeWithContentDescription("Syncing").assertDoesNotExist()
    }

    // Core rule: Sync never overwrites a phone change. It cannot see one saved while that app
    // downloads, so no other screen may open while a sync runs. The dialog takes a moment to show.
    @Test
    fun sync_thenATapBeforeTheDialogShows_opensNoOtherScreen() {
        runBlocking { apps.save(testApp(name = "Tally")) }
        showNavigation()
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.autoAdvance = false

        tapNow(hasContentDescription("Sync"))
        tapNow(hasText("Tally") and hasClickAction())
        tapNow(hasContentDescription("New app"))
        tapNow(hasContentDescription("Settings"))
        finishTransitions()

        assertEquals(1, syncs)
        composeTestRule.onNodeWithContentDescription("Syncing").assertIsDisplayed()
        composeTestRule.onNodeWithText("Any").assertIsDisplayed()
    }

    // The main screen is still there for a moment, under the one that is opening.
    @Test
    fun sync_whileAnotherScreenOpens_doesNotStart() {
        showNavigation()
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.autoAdvance = false

        tapNow(hasContentDescription("Settings"))
        tapNow(hasContentDescription("Sync"))
        composeTestRule.mainClock.advanceTimeUntil(5_000) {
            composeTestRule.onAllNodes(hasText("Add provider")).fetchSemanticsNodes().isNotEmpty()
        }
        tapNow(hasContentDescription("Sync"))
        finishTransitions()

        assertEquals(0, syncs)
        composeTestRule.onNodeWithText("Add provider").assertExists()
    }

    /** As TalkBack does, so it works with the clock stopped. */
    private fun tapNow(button: SemanticsMatcher) {
        composeTestRule.onNode(button).performSemanticsAction(SemanticsActions.OnClick)
    }

    private fun finishTransitions() {
        composeTestRule.mainClock.advanceTimeBy(2_000)
        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.waitForIdle()
    }

    private fun showNavigation() {
        composeTestRule.setContent {
            AnyTheme {
                MainNavigation(
                    llm.settings,
                    llm.keys,
                    llm.client,
                    apps,
                    apps,
                    copySamples = {},
                    wipeAppData = {},
                    importApp = { error("Not expected") },
                    syncApps = {
                        syncs++
                        awaitCancellation()
                    },
                    fetchClient = { _, _ -> error("Not expected") },
                    networkLock = { true },
                    assets = { "" },
                    generator = Generator(llm.client, apps, assets = { "" }),
                    sharedRepo = FakeSharedRepo(),
                )
            }
        }
    }

    private fun field(label: String) = composeTestRule.onNode(hasText(label) and hasSetTextAction())

    private fun pressBack() {
        composeTestRule.runOnUiThread {
            composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeTestRule.waitForIdle()
    }

    private companion object {
        const val RENAME_REPLY =
            """<app-json>{ "name": "Counter" }</app-json><spec-md># Counter</spec-md>""" +
                "<edit><find>0</find><replace>1</replace></edit>"
    }
}
