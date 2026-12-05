package com.stungeye.any

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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

    private fun field(label: String) = composeTestRule.onNode(hasText(label) and hasSetTextAction())

    private fun pressBack() {
        composeTestRule.runOnUiThread {
            composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeTestRule.waitForIdle()
    }
}
