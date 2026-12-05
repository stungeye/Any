package com.stungeye.any

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.espresso.Espresso.pressBack
import org.junit.Rule
import org.junit.Test

class NewAppTest {

    @get:Rule val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun newAppButton_opensTheScreen_andBackReturnsToTheList() {
        composeTestRule.onNodeWithContentDescription("New app").performClick()
        waitFor("Describe the app")

        pressBack()

        waitFor("Any")
        composeTestRule.onNodeWithContentDescription("New app").assertIsDisplayed()
        composeTestRule.onNodeWithText("Describe the app").assertDoesNotExist()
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
