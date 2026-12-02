package com.stungeye.any.ui.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stungeye.any.ui.theme.AnyTheme
import com.stungeye.llm.ProviderId
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsScreenTest {

    @get:Rule val composeTestRule = createComposeRule()

    private val events = mutableListOf<String>()

    @Test
    fun settingsScreen_whileLoading_claimsNothingAboutProviders() {
        show(SettingsUiState.Loading)

        composeTestRule.onNodeWithText("Settings").assertIsDisplayed()
        composeTestRule.onNodeWithText("Add a provider to start").assertDoesNotExist()
        composeTestRule.onNodeWithText("Add provider").assertDoesNotExist()
    }

    @Test
    fun settingsScreen_withNoProviders_saysHowToStart() {
        show(content())

        composeTestRule.onNodeWithText("Add a provider to start").assertIsDisplayed()
    }

    @Test
    fun settingsScreen_withProviders_doesNotSayHowToStart() {
        show(content(GEMINI))

        composeTestRule.onNodeWithText("Add a provider to start").assertDoesNotExist()
    }

    @Test
    fun settingsScreen_providerWithAKey_saysKeySaved() {
        show(content(GEMINI.copy(hasKey = true)))

        composeTestRule.onNode(hasText("Gemini") and hasText("Key saved")).assertIsDisplayed()
    }

    @Test
    fun settingsScreen_providerWithNoKey_saysKeyNeeded() {
        show(content(GEMINI.copy(hasKey = false)))

        composeTestRule.onNode(hasText("Gemini") and hasText("Key needed")).assertIsDisplayed()
    }

    @Test
    fun settingsScreen_afterStartingOver_saysTheOldFileWasSetAside() {
        show(SettingsUiState.Content(emptyList(), startedOver = true))

        composeTestRule.onNodeWithText("set aside", substring = true).assertIsDisplayed()
    }

    @Test
    fun settingsScreen_normally_doesNotMentionAFileSetAside() {
        show(content())

        composeTestRule.onNodeWithText("set aside", substring = true).assertDoesNotExist()
    }

    @Test
    fun settingsScreen_whenLoadFailed_saysSo_andOffersNoChanges() {
        show(SettingsUiState.LoadFailed)

        composeTestRule.onNodeWithText("Settings could not be read.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Add provider").assertDoesNotExist()
    }

    @Test
    fun settingsScreen_tapAddProvider_asksToAdd() {
        show(content())

        composeTestRule.onNodeWithText("Add provider").performClick()

        assertEquals(listOf("add"), events)
    }

    @Test
    fun settingsScreen_tapProvider_opensIt() {
        show(content(GEMINI, ProviderItem(ProviderId("p2"), "Claude", hasKey = true)))

        composeTestRule.onNodeWithText("Claude").performClick()

        assertEquals(listOf("open p2"), events)
    }

    @Test
    fun settingsScreen_tapBackArrow_goesBack() {
        show(content())

        composeTestRule.onNodeWithContentDescription("Back").performClick()

        assertEquals(listOf("back"), events)
    }

    private fun content(vararg providers: ProviderItem) =
        SettingsUiState.Content(providers.toList(), startedOver = false)

    private fun show(state: SettingsUiState) {
        composeTestRule.setContent {
            AnyTheme {
                SettingsScreen(
                    state = state,
                    onBack = { events += "back" },
                    onAddProvider = { events += "add" },
                    onOpenProvider = { events += "open ${it.value}" },
                )
            }
        }
    }

    private companion object {
        val GEMINI = ProviderItem(ProviderId("p1"), "Gemini", hasKey = false)
    }
}
