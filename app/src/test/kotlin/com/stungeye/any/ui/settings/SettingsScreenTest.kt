package com.stungeye.any.ui.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stungeye.any.apps.SavedRepo
import com.stungeye.any.testing.TEST_REPO
import com.stungeye.any.testing.TEST_REPO_URL
import com.stungeye.any.ui.theme.AnyTheme
import com.stungeye.llm.Effort
import com.stungeye.llm.ProviderId
import com.stungeye.llm.SavedModelId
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

    // Models

    @Test
    fun settingsScreen_withNoProviders_offersNoModels() {
        show(content())

        composeTestRule.onNodeWithText("Models").assertDoesNotExist()
        composeTestRule.onNodeWithText("Add model").assertDoesNotExist()
    }

    @Test
    fun settingsScreen_tapAddModel_asksToAdd() {
        show(content(GEMINI))

        composeTestRule.onNodeWithText("Add model").performScrollTo().performClick()

        assertEquals(listOf("add model"), events)
    }

    @Test
    fun settingsScreen_modelRow_showsItsProviderAndEffort() {
        show(withModels(FAST.copy(effort = Effort.XHIGH)))

        composeTestRule
            .onNode(hasText("Fast") and hasText("Gemini · Effort: Extra high"))
            .assertIsDisplayed()
    }

    @Test
    fun settingsScreen_modelWithModelDefaultEffort_saysSo() {
        show(withModels(FAST))

        composeTestRule.onNode(hasText("Gemini · Effort: Model default")).assertIsDisplayed()
    }

    @Test
    fun settingsScreen_marksOnlyTheDefaultModel() {
        show(withModels(FAST, DEEP))

        defaultButtonFor("Fast").assertIsSelected()
        defaultButtonFor("Deep").assertIsNotSelected()
    }

    @Test
    fun settingsScreen_tapAModelsRadioButton_choosesItAsDefault() {
        show(withModels(FAST, DEEP))

        defaultButtonFor("Deep").performClick()

        assertEquals(listOf("default m2"), events)
    }

    @Test
    fun settingsScreen_tapAModel_opensIt() {
        show(withModels(FAST, DEEP))

        composeTestRule.onNodeWithText("Deep").performClick()

        assertEquals(listOf("open model m2"), events)
    }

    @Test
    fun settingsScreen_whenTheDefaultWasNotStored_saysSo() {
        show(withModels(FAST).copy(defaultNotChosen = true))

        composeTestRule
            .onNodeWithText("The default model could not be changed.")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun settingsScreen_normally_saysNothingAboutTheDefault() {
        show(withModels(FAST))

        composeTestRule
            .onNodeWithText("The default model could not be changed.")
            .assertDoesNotExist()
    }

    // Shared repo

    @Test
    fun settingsScreen_withNoSharedRepo_saysNotSet_evenWithNoProviders() {
        show(content())

        composeTestRule
            .onNode(hasText("Shared repo") and hasText("Not set"))
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("No token", substring = true).assertDoesNotExist()
    }

    @Test
    fun settingsScreen_withASharedRepoAndAToken_showsItsUrl_andSaysTokenSaved() {
        show(content().copy(sharedRepo = SavedRepo(TEST_REPO, hasToken = true)))

        composeTestRule
            .onNode(hasText("Shared repo") and hasText(TEST_REPO_URL) and hasText("Token saved"))
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun settingsScreen_withASharedRepoAndNoToken_saysNoToken() {
        show(content().copy(sharedRepo = SavedRepo(TEST_REPO)))

        composeTestRule.onNode(hasText(TEST_REPO_URL) and hasText("No token")).assertExists()
    }

    @Test
    fun settingsScreen_tapSharedRepo_opensIt() {
        show(content())

        composeTestRule.onNodeWithText("Shared repo").performScrollTo().performClick()

        assertEquals(listOf("open shared repo"), events)
    }

    private fun defaultButtonFor(name: String) =
        composeTestRule.onNodeWithContentDescription("Default model: $name").performScrollTo()

    private fun withModels(vararg models: ModelItem) =
        content(GEMINI).copy(models = models.toList())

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
                    onAddModel = { events += "add model" },
                    onOpenModel = { events += "open model ${it.value}" },
                    onChooseDefault = { events += "default ${it.value}" },
                    onOpenSharedRepo = { events += "open shared repo" },
                )
            }
        }
    }

    private companion object {
        val GEMINI = ProviderItem(ProviderId("p1"), "Gemini", hasKey = false)
        val FAST = ModelItem(SavedModelId("m1"), "Fast", "Gemini", Effort.MODEL_DEFAULT, true)
        val DEEP = ModelItem(SavedModelId("m2"), "Deep", "Gemini", Effort.HIGH, false)
    }
}
