package com.stungeye.any.ui.main

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stungeye.any.ui.theme.AnyTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainScreenTest {

    @get:Rule val composeTestRule = createComposeRule()

    @Test
    fun mainScreen_withNoApps_showsEmptyMessage() {
        composeTestRule.setContent { AnyTheme { MainScreen() } }

        composeTestRule.onNodeWithText("No apps yet").assertIsDisplayed()
    }

    @Test
    fun mainScreen_topBar_showsAppName() {
        composeTestRule.setContent { AnyTheme { MainScreen() } }

        composeTestRule.onNodeWithText("Any").assertIsDisplayed()
    }
}
