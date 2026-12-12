package com.stungeye.any

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.stungeye.any.apps.FileSharedRepo
import com.stungeye.any.apps.SavedRepo
import com.stungeye.llm.Llm
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** There is only one shared repo, so these tests remove any that a developer has set. */
class SharedRepoNavigationTest {

    @get:Rule val composeTestRule = createAndroidComposeRule<MainActivity>()

    private val app
        get() = composeTestRule.activity.application as AnyApplication

    @Before @After fun removeSharedRepo() = runBlocking { app.sharedRepo.remove() }

    @Test
    fun sharedRepo_canBeSavedWithAToken_isStillSetOnReturn_andCanBeRemoved() {
        openSettings()
        waitForRow("Not set")
        openForm()
        field("Folder URL").performTextInput(URL)
        field("Token").performScrollTo().performTextInput(TOKEN)
        tap("Save")
        waitForRow("Token saved")

        composeTestRule.onNodeWithContentDescription("Back").performClick()
        waitFor("Any")
        openSettings()
        waitForRow(URL)
        waitForRow("Token saved")
        openForm()
        field("Folder URL").assert(hasText(URL))
        composeTestRule.onNodeWithText("Token saved").performScrollTo().assertIsDisplayed()

        tap("Remove shared repo")
        composeTestRule.onNodeWithText("Remove").performClick()
        waitForRow("Not set")
    }

    // Core rule: tokens are stored encrypted, and never backed up
    @Test
    fun savedToken_isInNoFile_andTheUrlIsInOneThatIsBackedUp() = runBlocking {
        openSettings()
        waitForRow("Not set")
        openForm()
        field("Folder URL").performTextInput(URL)
        field("Token").performScrollTo().performTextInput(TOKEN)
        tap("Save")
        waitForRow("Token saved")

        val holding = { text: String ->
            app.dataDir
                .walk()
                .filter { it.isFile && text in it.readText(Charsets.ISO_8859_1) }
                .toList()
        }
        assertEquals(emptyList<File>(), holding(TOKEN))
        val urlFile = holding(URL).single()
        assertEquals(app.filesDir, urlFile.parentFile)
        assertTrue(File(app.noBackupFilesDir, "llm-secrets").listFiles().orEmpty().isNotEmpty())

        // As after Android restarts Any.
        val restarted = FileSharedRepo(urlFile, Llm(app).secrets).read()
        assertEquals(SavedRepo(app.sharedRepo.read().folder, hasToken = true), restarted)
    }

    @Test
    fun sync_withNoSharedRepo_saysToSetOne() {
        // Sync does nothing until the apps are listed.
        composeTestRule.waitUntil(WAIT_MILLIS) {
            composeTestRule
                .onAllNodes(hasText("Tally") or hasText("No apps yet"))
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        composeTestRule.onNodeWithContentDescription("Sync").performClick()

        waitFor("Set a shared repo in Settings first.")
        composeTestRule.onNodeWithText("OK").performClick()
        composeTestRule.onNodeWithText("Set a shared repo in Settings first.").assertDoesNotExist()
    }

    private fun openSettings() {
        composeTestRule.onNodeWithContentDescription("Settings").performClick()
        waitFor("Providers")
    }

    private fun openForm() {
        tap("Shared repo")
        waitFor("Save")
    }

    private fun tap(text: String) {
        composeTestRule.onNodeWithText(text).performScrollTo().performClick()
    }

    private fun field(label: String) = composeTestRule.onNode(hasText(label) and hasSetTextAction())

    private fun waitFor(text: String) {
        composeTestRule.waitUntil(WAIT_MILLIS) {
            composeTestRule.onAllNodes(hasText(text)).fetchSemanticsNodes().size == 1
        }
    }

    private fun waitForRow(status: String) {
        composeTestRule.waitUntil(WAIT_MILLIS) {
            composeTestRule
                .onAllNodes(hasText("Shared repo") and hasText(status))
                .fetchSemanticsNodes()
                .size == 1
        }
    }

    private companion object {
        const val URL = "https://github.com/made-up-owner/made-up-repo/tree/main/apps"
        const val TOKEN = "made-up-token-1234567890"
        // A token save and a Keystore read can take over 5 seconds on a busy emulator.
        const val WAIT_MILLIS = 15_000L
    }
}
