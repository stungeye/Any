package com.stungeye.any

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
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
import com.stungeye.any.testing.FakeAppStore
import com.stungeye.any.testing.FakeLlm
import com.stungeye.any.testing.TEST_KEY
import com.stungeye.any.ui.theme.AnyTheme
import kotlinx.coroutines.CompletableDeferred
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
                    fetchClient = { _, _ -> error("Not expected") },
                    networkLock = { true },
                    assets = { "" },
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
}
