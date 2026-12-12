package com.stungeye.any.ui.main

import android.view.MotionEvent
import androidx.activity.ComponentDialog
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stungeye.any.apps.AppId
import com.stungeye.any.apps.FailedApp
import com.stungeye.any.apps.ImportProblem
import com.stungeye.any.apps.SyncProblem
import com.stungeye.any.apps.SyncResult
import com.stungeye.any.ui.theme.AnyTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.shadows.ShadowDialog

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

    @Test
    fun mainScreen_tapSync_syncs() {
        show(MainUiState.Content(emptyList()))

        composeTestRule.onNodeWithContentDescription("Sync").performClick()

        assertEquals(listOf("sync"), events)
    }

    @Test
    fun mainScreen_syncing_showsProgress_andCancelStopsIt() {
        show(MainUiState.Content(emptyList(), sync = SyncState.Running))

        composeTestRule.onNodeWithContentDescription("Syncing").assertIsDisplayed()
        composeTestRule.onNodeWithText("OK").assertDoesNotExist()
        composeTestRule.onNodeWithText("Cancel").performClick()

        assertEquals(listOf("close sync"), events)
    }

    @Test
    fun mainScreen_syncing_backStopsIt() {
        show(MainUiState.Content(emptyList(), sync = SyncState.Running))
        composeTestRule.onNodeWithContentDescription("Syncing").assertIsDisplayed()

        composeTestRule.runOnUiThread {
            val dialog = ShadowDialog.getLatestDialog() as ComponentDialog
            dialog.onBackPressedDispatcher.onBackPressed()
        }
        composeTestRule.waitForIdle()

        assertEquals(listOf("close sync"), events)
    }

    // A second tap on the Sync button lands outside the dialog.
    @Test
    fun mainScreen_syncing_aTapOutsideTheDialog_doesNotStopIt() {
        show(MainUiState.Content(emptyList(), sync = SyncState.Running))
        composeTestRule.onNodeWithContentDescription("Syncing").assertIsDisplayed()

        composeTestRule.runOnUiThread {
            val dialog = ShadowDialog.getLatestDialog()
            listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP).forEach { action ->
                dialog.onTouchEvent(MotionEvent.obtain(0, 0, action, -50f, -50f, 0))
            }
        }
        composeTestRule.waitForIdle()

        assertEquals(emptyList<String>(), events)
    }

    @Test
    fun mainScreen_syncThatFoundNothingToDo_saysUpToDate_andOkClosesIt() {
        showSynced(SyncResult())

        composeTestRule.onNodeWithText("Everything is up to date.").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Syncing").assertDoesNotExist()
        composeTestRule.onNodeWithText("OK").performClick()

        assertEquals(listOf("close sync"), events)
    }

    @Test
    fun mainScreen_synced_namesEachAppUnderWhatHappened() {
        showSynced(
            SyncResult(
                installed = listOf("Timer", "Weather"),
                updated = listOf("Tally"),
                skipped = listOf("To-do"),
                failed = listOf(FailedApp("tools/broken", ImportProblem.WHOLE_PAGE)),
            )
        )

        val inOrder =
            listOf(
                "Installed",
                "Timer",
                "Weather",
                "Updated",
                "Tally",
                "Skipped",
                "To-do",
                "Failed",
                "tools/broken: app.html is a whole page. It must be only what goes inside <body>.",
            )
        val tops = inOrder.map { composeTestRule.onNodeWithText(it).getUnclippedBoundsInRoot().top }
        assertEquals(tops.sorted(), tops)
        inOrder.forEach {
            composeTestRule.onNodeWithText(it).performScrollTo().assertIsDisplayed()
        }
        composeTestRule
            .onNodeWithText("changed on this phone", substring = true, ignoreCase = true)
            .assertExists()
        composeTestRule.onNodeWithText("Everything is up to date.").assertDoesNotExist()
    }

    @Test
    fun mainScreen_syncedAnAppWithNoAppHtml_saysWhatIsMissing() {
        showSynced(SyncResult(failed = listOf(FailedApp("tally", ImportProblem.NOT_FOUND))))

        composeTestRule.onNodeWithText("tally: app.html is missing.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Installed").assertDoesNotExist()
    }

    @Test
    fun mainScreen_syncWithAppsGoneFromTheRepo_countsThem() {
        var result by mutableStateOf(SyncResult(gone = 1))
        show { MainUiState.Content(emptyList(), sync = SyncState.Done(result)) }

        composeTestRule
            .onNodeWithText("1 app is no longer in the repo. It stays on this phone.")
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Everything is up to date.").assertIsDisplayed()

        result = SyncResult(gone = 2)
        composeTestRule
            .onNodeWithText("2 apps are no longer in the repo. They stay on this phone.")
            .assertIsDisplayed()
    }

    @Test
    fun mainScreen_syncWithALongResult_scrolls_andKeepsItsButtonInSight() {
        showSynced(SyncResult(installed = List(60) { "App $it" }, updated = listOf("Last")))

        composeTestRule.onNodeWithText("OK").assertIsDisplayed()
        composeTestRule.onNodeWithText("Last").assertIsNotDisplayed()
        composeTestRule.onNodeWithText("Last").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("OK").assertIsDisplayed()
    }

    @Test
    fun mainScreen_syncThatStopped_saysWhy_andStillNamesTheAppsSaved() {
        var problem by mutableStateOf(SyncProblem.NO_REPO)
        show {
            val result = SyncResult(installed = listOf("Tally"), stopped = problem)
            MainUiState.Content(emptyList(), sync = SyncState.Done(result))
        }

        SYNC_PROBLEMS.forEach { (each, text) ->
            problem = each
            composeTestRule.onNodeWithText(text).assertIsDisplayed()
            composeTestRule.onNodeWithText("Tally").assertIsDisplayed()
            composeTestRule.onNodeWithText("Everything is up to date.").assertDoesNotExist()
        }
        assertEquals(SyncProblem.entries.toSet(), SYNC_PROBLEMS.keys)
    }

    private fun showSynced(result: SyncResult) =
        show(MainUiState.Content(emptyList(), sync = SyncState.Done(result)))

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
                    onSync = { events += "sync" },
                    onCloseSync = { events += "close sync" },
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
        val SYNC_PROBLEMS =
            mapOf(
                SyncProblem.NO_REPO to "Set a shared repo in Settings first.",
                SyncProblem.TOKEN_REFUSED to
                    "GitHub did not accept the token. It may have expired, or may not have " +
                        "Contents access to the repo. Check it in Settings.",
                SyncProblem.NOT_FOUND to
                    "The shared repo or its branch was not found. Check the URL in Settings. " +
                        "A private repo also needs a token that can read it.",
                SyncProblem.NO_APPS to
                    "The shared folder holds no apps. Check the URL in Settings. " +
                        "Each app is a folder with an app.json.",
                SyncProblem.TOO_MANY_FILES to
                    "The shared repo has too many files for GitHub to list.",
                SyncProblem.OFFLINE to "Could not reach GitHub. Check the connection.",
                SyncProblem.GITHUB_ERROR to "GitHub did not answer as expected. Try again later.",
            )
    }
}
