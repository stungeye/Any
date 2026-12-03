package com.stungeye.any.ui.provider

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stungeye.any.testing.FakeLlm
import com.stungeye.any.testing.TEST_KEY
import com.stungeye.any.ui.theme.AnyTheme
import com.stungeye.llm.ProviderId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProviderRouteTest {

    @get:Rule val composeTestRule = createComposeRule()

    private val llm = FakeLlm()
    private var closed = 0

    @Test
    fun providerRoute_afterSaving_closesOnce() {
        composeTestRule.setContent { NewProviderRoute() }
        field("Name").performTextInput("Gemini")
        field("Base URL").performTextInput("https://example.com/v1")

        composeTestRule.onNodeWithText("Save").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, closed)
        assertEquals(listOf("Gemini"), llm.snapshot.value.providers.map { it.name })
    }

    @Test
    fun providerRoute_whileEditing_staysOpen() {
        composeTestRule.setContent { NewProviderRoute() }

        field("Name").performTextInput("Gemini")
        composeTestRule.waitForIdle()

        assertEquals(0, closed)
    }

    @Test
    fun saving_aUrlWithPort0_pointsAtTheMistake_notAtHttps() {
        composeTestRule.setContent { NewProviderRoute() }
        field("Name").performTextInput("Gemini")
        field("Base URL").performTextInput("https://example.com:0/v1")

        composeTestRule.onNodeWithText("Save").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        field("Base URL")
            .assert(hasText("Check the address for a mistake, such as a bad port or a space"))
        assertEquals(0, closed)
    }

    // The ViewModel's state reaches the screen a frame later than the keyboard's edits.
    @Test
    fun typingQuickly_keepsEveryCharacter() {
        composeTestRule.setContent { NewProviderRoute() }
        composeTestRule.mainClock.autoAdvance = false

        field("Name").performTextInput("ab")
        field("Name").performTextInput("cd")
        field("Base URL").performTextInput("https://")
        field("Base URL").performTextInput("example.com/v1")
        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.onNodeWithText("Save").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        val stored = llm.snapshot.value.providers.single()
        assertEquals("abcd", stored.name)
        assertEquals("https://example.com/v1", stored.baseUrl)
    }

    // Core rule: keys are stored encrypted, so a typed key must not reach saved state

    @Test
    fun typedKey_isLostWhenAndroidKillsTheApp() {
        val restoration = StateRestorationTester(composeTestRule)
        restoration.setContent { NewProviderRoute() }
        field("Key").performScrollTo().performTextInput(TEST_KEY)
        field("Key").assert(showsCharacters(TEST_KEY.length))

        restoration.emulateSavedInstanceStateRestore()

        field("Key").assert(showsCharacters(0))
    }

    @Test
    fun nothingTyped_isInSavedState() {
        val registry = SaveableStateRegistry(restoredValues = null, canBeSaved = { true })
        composeTestRule.setContent {
            CompositionLocalProvider(LocalSaveableStateRegistry provides registry) {
                // Proves that the check below would see a saved value.
                rememberSaveable { "saved-on-purpose" }
                NewProviderRoute()
            }
        }
        field("Name").performTextInput("typed-name")
        field("Base URL").performTextInput("typed-url")
        field("Key").performScrollTo().performTextInput(TEST_KEY)

        val saved = composeTestRule.runOnIdle { registry.performSave().spelledOut() }

        assertTrue(saved, "saved-on-purpose" in saved)
        listOf("typed-name", "typed-url", TEST_KEY).forEach { assertFalse(it, it in saved) }
    }

    /** Holds its ViewModel with [remember], so it is lost with the process. */
    @Composable
    private fun NewProviderRoute() {
        val viewModel = remember {
            ProviderViewModel(ProviderId.random(), isNew = true, llm.settings, llm.keys)
        }
        AnyTheme { ProviderRoute(viewModel, onClose = { closed++ }) }
    }

    private fun field(label: String) = composeTestRule.onNode(hasText(label) and hasSetTextAction())

    /** Not every collection in saved state has a toString that shows what is in it. */
    private fun Any?.spelledOut(): String =
        when (this) {
            is Map<*, *> -> entries.joinToString { it.key.spelledOut() + it.value.spelledOut() }
            is Iterable<*> -> joinToString { it.spelledOut() }
            is Array<*> -> joinToString { it.spelledOut() }
            is State<*> -> value.spelledOut()
            else -> toString()
        }

    private fun showsCharacters(count: Int) =
        SemanticsMatcher("shows $count characters") {
            it.config[SemanticsProperties.EditableText].length == count
        }
}
