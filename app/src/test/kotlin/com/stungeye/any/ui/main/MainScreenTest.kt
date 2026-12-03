package com.stungeye.any.ui.main

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stungeye.any.apps.AppId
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

    private fun show(state: MainUiState) {
        composeTestRule.setContent {
            AnyTheme {
                MainScreen(
                    state = state,
                    onOpenSettings = { events += "settings" },
                    onOpenApp = { events += "open ${it.value}" },
                    onAskToDelete = { events += "ask ${it.value}" },
                    onCancelDelete = { events += "cancel" },
                    onConfirmDelete = { events += "confirm" },
                )
            }
        }
    }

    private companion object {
        val TALLY = AppItem(AppId("a1"), "Tally", "Counts")
        val TODO = AppItem(AppId("a2"), "To-do", "Lists")
    }
}
