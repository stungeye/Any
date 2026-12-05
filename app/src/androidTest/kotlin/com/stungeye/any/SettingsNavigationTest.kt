package com.stungeye.any

import android.os.Bundle
import android.os.Parcel
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.withKeyDown
import androidx.test.espresso.Espresso.pressBack
import androidx.test.platform.app.InstrumentationRegistry
import com.stungeye.llm.Effort
import com.stungeye.llm.Llm
import com.stungeye.llm.Provider
import com.stungeye.llm.ProviderId
import com.stungeye.llm.ProviderType
import com.stungeye.llm.SavedModel
import com.stungeye.llm.SavedModelId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SettingsNavigationTest {

    @get:Rule val composeTestRule = createAndroidComposeRule<MainActivity>()

    private val app
        get() = composeTestRule.activity.application as AnyApplication

    /** Only what these tests add, so a developer's own providers stay. */
    @After
    fun deleteTestProviders() = runBlocking {
        app.llm.settings.snapshots
            .first()
            .providers
            .filter { it.name == NAME }
            .forEach { app.llm.settings.deleteProvider(it.id) }
    }

    @Test
    fun gear_opensSettings_andBackReturns() {
        openSettings()

        pressBack()

        composeTestRule.onNodeWithText("Any").assertIsDisplayed()
    }

    @Test
    fun settings_backArrow_returnsToTheMainScreen() {
        openSettings()

        tapBackArrow()

        composeTestRule.onNodeWithText("Any").assertIsDisplayed()
    }

    @Test
    fun addProvider_backArrow_returnsToSettings_andForgetsWhatWasTyped() {
        openSettings()
        openAddProvider()
        field("Name").performTextInput(NAME)

        tapBackArrow()
        waitForShown("Providers")
        openAddProvider()

        composeTestRule.onNodeWithText(NAME).assertDoesNotExist()
    }

    @Test
    fun provider_canBeAddedWithAKey_givenNoKey_andDeleted() {
        openSettings()
        openAddProvider()
        fillIn()
        field("Key").performScrollTo().performTextInput(KEY)
        tap("Save")
        waitForRow("Key saved")

        composeTestRule.onNodeWithText(NAME).performClick()
        waitFor("Edit provider")
        tap("Delete key")
        composeTestRule.onNodeWithText("Delete").performClick()
        waitFor("Key needed")
        tapBackArrow()
        waitForRow("Key needed")

        composeTestRule.onNodeWithText(NAME).performClick()
        waitFor("Edit provider")
        tap("Delete provider")
        composeTestRule.onNodeWithText("Delete").performClick()
        waitFor("Providers")
        composeTestRule.onNodeWithText(NAME).assertDoesNotExist()
    }

    @Test
    fun model_canBeAdded_andDeleted() {
        saveTestProvider()
        openSettings()
        waitForRow("Key needed")

        tap("Add model")
        waitFor("Model ID")
        field("Name").performTextInput(MODEL)
        tap(NAME) // Picks the provider, if the phone has others.
        field("Model ID").performScrollTo().performTextInput("made-up-model")
        tap("High")
        tap("Save")
        waitFor(MODEL)

        composeTestRule.onNode(hasText(MODEL) and hasText("$NAME · Effort: High")).assertExists()
        composeTestRule.onNodeWithText(MODEL).performClick()
        waitFor("Edit model")
        tap("Delete model")
        composeTestRule.onNodeWithText("Delete").performClick()
        waitFor("Models")
        composeTestRule.onNodeWithText(MODEL).assertDoesNotExist()
    }

    // The provider has no key, so Test fails at once, with no network call.
    @Test
    fun modelTest_afterRotation_stillShowsTheResult() {
        saveTestModel(saveTestProvider())
        openSettings()
        waitFor(MODEL)
        composeTestRule.onNodeWithText(MODEL).performClick()
        waitFor("Edit model")

        tap("Test")
        waitFor(NO_KEY)
        composeTestRule.activityRule.scenario.recreate()

        composeTestRule.onNodeWithText(NO_KEY).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun rotation_keepsWhatWasTyped() {
        openSettings()
        openAddProvider()
        field("Name").performTextInput(NAME)
        field("Key").performScrollTo().performTextInput(KEY)

        composeTestRule.activityRule.scenario.recreate()
        tapSaveAfterFillingInTheUrl()

        waitForRow("Key saved")
    }

    @Test
    fun rotation_afterUndoingAKeyEdit_doesNotBringTheKeyBack() {
        openSettings()
        openAddProvider()
        field("Key").performScrollTo().performTextInput(KEY)
        composeTestRule.waitForIdle()

        field("Key").performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.Z) } }
        composeTestRule.waitForIdle()
        assertEquals("", keyFieldText())
        composeTestRule.activityRule.scenario.recreate()

        assertEquals("", keyFieldText())
    }

    // Core rule: keys are stored encrypted

    @Test
    fun theActivitysSavedState_holdsNothingTyped() {
        openSettings()
        openAddProvider()
        fillIn()
        field("Key").performScrollTo().performTextInput(KEY)
        composeTestRule.waitForIdle()

        val saved = savedState()

        // Proves that this would find a saved value.
        assertTrue("EditProvider" in saved)
        listOf(NAME, URL, KEY).forEach { assertFalse(it, it in saved) }
    }

    @Test
    fun keyField_givesAccessibilityServicesDots_notTheKey() {
        openSettings()
        openAddProvider()
        val firstPart = KEY.take(5)
        field("Key").performScrollTo().performTextInput(firstPart)
        accessibilityNodesOnceTheKeyFieldHolds(firstPart.length)

        field("Key").performTextInput(KEY.drop(firstPart.length))
        val nodes = accessibilityNodesOnceTheKeyFieldHolds(KEY.length)

        assertEquals("•".repeat(KEY.length), nodes.single { it.isPassword }.text.toString())
        nodes.forEach { node ->
            val read = "${node.text} ${node.contentDescription} ${node.stateDescription}"
            assertFalse(read, KEY in read)
        }
    }

    @Test
    fun llm_isTheSameInEveryActivity() {
        val before: Llm = app.llm

        composeTestRule.activityRule.scenario.recreate()

        assertEquals(before, app.llm)
    }

    /** Saves the test provider, with no key, as the settings API does, without the form. */
    private fun saveTestProvider(): ProviderId = runBlocking {
        val id = ProviderId.random()
        app.llm.settings.saveProvider(Provider(id, NAME, ProviderType.OPENAI_COMPATIBLE, URL))
        id
    }

    private fun saveTestModel(provider: ProviderId) = runBlocking {
        app.llm.settings.saveModel(
            SavedModel(
                SavedModelId.random(),
                provider,
                "made-up-model",
                MODEL,
                Effort.MODEL_DEFAULT,
                SavedModel.DEFAULT_TOKEN_LIMIT,
            )
        )
    }

    private fun openSettings() {
        composeTestRule.onNodeWithContentDescription("Settings").performClick()
        waitFor("Providers")
    }

    private fun openAddProvider() {
        composeTestRule.onNodeWithText("Add provider").performClick()
        waitFor("Save")
    }

    private fun fillIn() {
        field("Name").performTextInput(NAME)
        field("Base URL").performTextInput(URL)
    }

    private fun tapSaveAfterFillingInTheUrl() {
        field("Base URL").performScrollTo().performTextInput(URL)
        tap("Save")
    }

    private fun tap(text: String) {
        composeTestRule.onNodeWithText(text).performScrollTo().performClick()
    }

    private fun tapBackArrow() {
        composeTestRule.onNodeWithContentDescription("Back").performClick()
        composeTestRule.waitForIdle()
    }

    private fun field(label: String) = composeTestRule.onNode(hasText(label) and hasSetTextAction())

    private fun keyFieldText() =
        field("Key").fetchSemanticsNode().config[SemanticsProperties.InputText].text

    private fun waitFor(text: String) {
        composeTestRule.waitUntil(WAIT_MILLIS) {
            composeTestRule.onAllNodes(hasText(text)).fetchSemanticsNodes().size == 1
        }
    }

    /** Settings starts over at Loading on each visit and reads on a thread `waitForIdle` skips. */
    private fun waitForShown(text: String) {
        composeTestRule.waitUntil(WAIT_MILLIS) {
            runCatching { composeTestRule.onNodeWithText(text).assertIsDisplayed() }.isSuccess
        }
    }

    private fun waitForRow(keyStatus: String) {
        composeTestRule.waitUntil(WAIT_MILLIS) {
            composeTestRule
                .onAllNodes(hasText(NAME) and hasText(keyStatus))
                .fetchSemanticsNodes()
                .size == 1
        }
    }

    /**
     * The screen as an accessibility service reads it, once the key field holds [length]
     * characters. Waiting for the length proves the read found the field and saw the typing.
     */
    private fun accessibilityNodesOnceTheKeyFieldHolds(length: Int): List<AccessibilityNodeInfo> {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        var nodes = emptyList<AccessibilityNodeInfo>()
        composeTestRule.waitUntil(WAIT_MILLIS) {
            nodes =
                generateSequence(listOfNotNull(automation.rootInActiveWindow)) { level ->
                        level
                            .flatMap { node ->
                                (0 until node.childCount).mapNotNull(node::getChild)
                            }
                            .ifEmpty { null }
                    }
                    .flatten()
                    .toList()
            nodes.any { it.isPassword && it.text?.length == length }
        }
        return nodes
    }

    /** What Android would write to disk for the open screen, as readable text. */
    private fun savedState(): String {
        val state = Bundle()
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            InstrumentationRegistry.getInstrumentation()
                .callActivityOnSaveInstanceState(composeTestRule.activity, state)
        }
        val parcel = Parcel.obtain()
        return try {
            parcel.writeBundle(state)
            val bytes = parcel.marshall()
            // Parcels hold text as UTF-16, which may start on an odd byte, or UTF-8.
            String(bytes, Charsets.UTF_16LE) +
                String(bytes, 1, bytes.size - 1, Charsets.UTF_16LE) +
                String(bytes, Charsets.UTF_8)
        } finally {
            parcel.recycle()
        }
    }

    private companion object {
        const val NAME = "Made-up provider for device tests"
        const val MODEL = "Made-up model for device tests"
        const val URL = "https://made-up.example.com/v1"
        const val KEY = "made-up-key-1234567890"
        const val NO_KEY = "This model's provider has no key. Add it on the provider's screen."
        // A key save and a Keystore read can take over 5 seconds on a busy emulator.
        const val WAIT_MILLIS = 15_000L
    }
}
