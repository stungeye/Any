package com.stungeye.any

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.stungeye.any.apps.App
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test

/** The test run installs Any fresh, so the first main screen in the run copies the samples in. */
class AppListTest {

    @get:Rule val composeTestRule = createAndroidComposeRule<MainActivity>()

    private val app
        get() = composeTestRule.activity.application as AnyApplication

    private var deleted: App? = null

    /** So other tests in the run still see every sample. */
    @After
    fun putBackTheDeletedSample() {
        runBlocking { deleted?.let { app.apps.save(it) } }
    }

    @Test
    fun freshInstall_listsTheSamples_andDeletingOneRemovesIt() {
        waitFor("Tally")
        composeTestRule
            .onNode(hasText("Tally") and hasText("Count things with one tap."))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("To-do").assertIsDisplayed()
        composeTestRule.onNodeWithText("Grid Flip").assertIsDisplayed()
        composeTestRule.onNodeWithText("Chat").assertIsDisplayed()
        val tally = runBlocking { app.apps.list().single { it.name == "Tally" }.id }
        deleted = runBlocking { app.apps.read(tally) }

        composeTestRule.onNodeWithContentDescription("Options for Tally").performClick()
        composeTestRule.onNodeWithText("Delete").performClick()
        composeTestRule.onNodeWithText("Delete Tally?").assertIsDisplayed()
        composeTestRule.onNodeWithText("Delete").performClick()

        composeTestRule.onNodeWithText("Tally").assertDoesNotExist()
        composeTestRule.onNodeWithText("To-do").assertIsDisplayed()
        // The row goes at once; the folder goes once the app's data is wiped.
        composeTestRule.waitUntil(WAIT_MILLIS) {
            !File(app.filesDir, "apps/${tally.value}").exists()
        }
    }

    private fun waitFor(text: String) {
        composeTestRule.waitUntil(WAIT_MILLIS) {
            composeTestRule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private companion object {
        const val WAIT_MILLIS = 5_000L
    }
}
