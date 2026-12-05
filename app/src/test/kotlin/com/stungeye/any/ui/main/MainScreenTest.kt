package com.stungeye.any.ui.main

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stungeye.any.apps.AppId
import com.stungeye.any.apps.ImportProblem
import com.stungeye.any.ui.theme.AnyTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainScreenTest {

    @get:Rule val composeTestRule = createComposeRule()

    private val events = mutableListOf<String>()

    @Test
    fun mainScreen_whileLoading_claimsNoApps() {
        show(MainUiState.Loading)

        composeTestRule.onNodeWithText("Any").assertIsDisplayed()
        composeTestRule.onNodeWithText("No apps yet").assertDoesNotExist()
    }

    @Test
    fun mainScreen_withNoApps_showsEmptyMessage() {
        show(MainUiState.Content(emptyList()))

        composeTestRule.onNodeWithText("No apps yet").assertIsDisplayed()
    }

    @Test
    fun mainScreen_topBar_showsAppName() {
        show(MainUiState.Content(emptyList()))

        composeTestRule.onNodeWithText("Any").assertIsDisplayed()
    }

    @Test
    fun mainScreen_tapGear_opensSettings() {
        show(MainUiState.Content(emptyList()))

        composeTestRule.onNodeWithContentDescription("Settings").performClick()

        assertEquals(listOf("settings"), events)
    }

    @Test
    fun mainScreen_tapNewApp_opensIt() {
        show(MainUiState.Content(listOf(TALLY)))

        composeTestRule.onNodeWithContentDescription("New app").performClick()

        assertEquals(listOf("new app"), events)
    }

    @Test
    fun mainScreen_withApps_showsEachNameWithItsDescription() {
        show(MainUiState.Content(listOf(TALLY, TODO)))

        composeTestRule.onNode(hasText("Tally") and hasText("Counts")).assertIsDisplayed()
        composeTestRule.onNode(hasText("To-do") and hasText("Lists")).assertIsDisplayed()
        composeTestRule.onNodeWithText("No apps yet").assertDoesNotExist()
    }

    @Test
    fun mainScreen_tapARow_opensThatApp() {
        show(MainUiState.Content(listOf(TALLY, TODO)))

        composeTestRule.onNodeWithText("To-do").performClick()

        assertEquals(listOf("open a2"), events)
    }

    @Test
    fun mainScreen_rowMenuDelete_asksToDeleteThatApp() {
        show(MainUiState.Content(listOf(TALLY, TODO)))

        composeTestRule.onNodeWithContentDescription("Options for To-do").performClick()
        composeTestRule.onNodeWithText("Delete").performClick()

        assertEquals(listOf("ask a2"), events)
    }

    @Test
    fun mainScreen_askingToDelete_showsTheConfirm() {
        show(MainUiState.Content(listOf(TALLY), askingToDelete = TALLY))

        composeTestRule.onNodeWithText("Delete Tally?").assertIsDisplayed()
        composeTestRule
            .onNodeWithText("Its saved data is deleted too. The data cannot be restored.")
            .assertIsDisplayed()
    }

    @Test
    fun mainScreen_confirmDelete_confirms() {
        show(MainUiState.Content(listOf(TALLY), askingToDelete = TALLY))

        composeTestRule.onNodeWithText("Delete").performClick()

        assertEquals(listOf("confirm"), events)
    }

    @Test
    fun mainScreen_cancelDelete_cancels() {
        show(MainUiState.Content(listOf(TALLY), askingToDelete = TALLY))

        composeTestRule.onNodeWithText("Cancel").performClick()

        assertEquals(listOf("cancel"), events)
    }

    @Test
    fun mainScreen_tapImport_opensTheImportForm() {
        show(MainUiState.Content(emptyList()))

        composeTestRule.onNodeWithContentDescription("Import from GitHub").performClick()

        assertEquals(listOf("open import"), events)
    }

    @Test
    fun mainScreen_importForm_importsTheTypedUrl() {
        show(MainUiState.Content(emptyList(), importForm = ImportForm()))

        urlField().performTextInput(URL)
        composeTestRule.onNodeWithText("Import").performClick()

        assertEquals(listOf("import $URL"), events)
    }

    @Test
    fun mainScreen_importForm_withNoUrl_cannotImport() {
        show(MainUiState.Content(emptyList(), importForm = ImportForm()))

        composeTestRule.onNodeWithText("Import").assertIsNotEnabled()
    }

    @Test
    fun mainScreen_importForm_cancel_cancelsTheImport() {
        show(MainUiState.Content(emptyList(), importForm = ImportForm()))

        composeTestRule.onNodeWithText("Cancel").performClick()

        assertEquals(listOf("cancel import"), events)
    }

    @Test
    fun mainScreen_importing_showsProgress_andCannotImportAgain() {
        show(MainUiState.Content(emptyList(), importForm = ImportForm(inProgress = true)))

        composeTestRule.onNodeWithContentDescription("Importing").assertIsDisplayed()
        composeTestRule.onNodeWithText("Folder URL").assertIsNotEnabled()
        composeTestRule.onNodeWithText("Import").assertIsNotEnabled()
        composeTestRule.onNodeWithText("Cancel").assertIsEnabled()
    }

    @Test
    fun mainScreen_importThatFailed_saysWhy() {
        var form by mutableStateOf(ImportForm())
        show { MainUiState.Content(emptyList(), importForm = form) }

        IMPORT_PROBLEMS.forEach { (problem, text) ->
            form = ImportForm(problem = problem)
            composeTestRule.onNodeWithText(text).assertIsDisplayed()
        }
        assertEquals(ImportProblem.entries.toSet(), IMPORT_PROBLEMS.keys)
    }

    @Test
    fun mainScreen_imported_saysWhichApp_thenSaysItWasShown() {
        show(MainUiState.Content(listOf(TALLY), imported = ImportDone("Tally", isUpdate = false)))

        composeTestRule.onNodeWithText("Imported Tally.").assertIsDisplayed()
        composeTestRule.mainClock.advanceTimeBy(10_000)
        composeTestRule.waitForIdle()
        assertEquals(listOf("imported shown"), events)
    }

    @Test
    fun mainScreen_updatedByAnImport_saysItWasUpdated() {
        show(MainUiState.Content(listOf(TALLY), imported = ImportDone("Tally", isUpdate = true)))

        composeTestRule.onNodeWithText("Updated Tally.").assertIsDisplayed()
    }

    private fun urlField() = composeTestRule.onNode(hasText("Folder URL") and hasSetTextAction())

    private fun show(state: MainUiState) = show { state }

    private fun show(state: () -> MainUiState) {
        composeTestRule.setContent {
            AnyTheme {
                MainScreen(
                    state = state(),
                    onOpenSettings = { events += "settings" },
                    onNewApp = { events += "new app" },
                    onOpenApp = { events += "open ${it.value}" },
                    onAskToDelete = { events += "ask ${it.value}" },
                    onCancelDelete = { events += "cancel" },
                    onConfirmDelete = { events += "confirm" },
                    onOpenImport = { events += "open import" },
                    onImport = { events += "import $it" },
                    onCancelImport = { events += "cancel import" },
                    onImportedShown = { events += "imported shown" },
                )
            }
        }
    }

    private companion object {
        val TALLY = AppItem(AppId("a1"), "Tally", "Counts")
        val TODO = AppItem(AppId("a2"), "To-do", "Lists")
        const val URL = "https://github.com/owner/repo/tree/main/tally"
        val IMPORT_PROBLEMS =
            mapOf(
                ImportProblem.NOT_A_GITHUB_FOLDER to
                    "This is not the URL of a GitHub folder. It looks like " +
                        "https://github.com/owner/repo/tree/main/folder",
                ImportProblem.NOT_FOUND to
                    "No app was found there. Check the URL, and that the repo is public.",
                ImportProblem.OFFLINE to "Could not reach GitHub. Check the connection.",
                ImportProblem.GITHUB_ERROR to "GitHub did not send the app. Try again later.",
                ImportProblem.HTML_TOO_BIG to "app.html is over 1 MB.",
                ImportProblem.SPEC_TOO_BIG to "spec.md is over 100 KB.",
                ImportProblem.BAD_MANIFEST to "app.json could not be read, or has no name.",
                ImportProblem.WHOLE_PAGE to
                    "app.html is a whole page. It must be only what goes inside <body>.",
                ImportProblem.NOT_SAVED to "The app could not be saved.",
            )
    }
}
