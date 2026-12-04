package com.stungeye.any.ui.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stungeye.any.apps.AssetReader
import com.stungeye.any.testing.testApp
import com.stungeye.any.ui.theme.AnyTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppScreenTest {

    @get:Rule val composeTestRule = createComposeRule()

    private var backs = 0

    @Test
    fun appScreen_running_showsTheAppsNameInTheTopBar() {
        show(AppUiState.Running(testApp(name = "Tally")))

        composeTestRule.onNodeWithText("Tally").assertIsDisplayed()
    }

    @Test
    fun appScreen_backArrow_goesBack() {
        show(AppUiState.Running(testApp()))

        composeTestRule.onNodeWithContentDescription("Back").performClick()

        assertEquals(1, backs)
    }

    @Test
    fun appScreen_whenTheAppCannotBeOpened_saysSo() {
        show(AppUiState.CouldNotOpen)

        composeTestRule.onNodeWithText("This app could not be opened.").assertIsDisplayed()
    }

    @Test
    fun appScreen_whenTheNetworkCannotBeLocked_saysWhy() {
        show(AppUiState.CannotKeepOffline)

        composeTestRule
            .onNodeWithText(
                "Apps cannot open, because this phone's WebView cannot keep them offline. " +
                    "Updating Android System WebView may fix this."
            )
            .assertIsDisplayed()
    }

    private fun show(state: AppUiState) {
        composeTestRule.setContent {
            AnyTheme { AppScreen(state, NO_ASSETS, onBack = { backs++ }) }
        }
    }

    private companion object {
        val NO_ASSETS = AssetReader { "" }
    }
}
