package com.stungeye.any

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.stungeye.any.testing.awaitInApp
import com.stungeye.any.testing.deviceTestApp
import com.stungeye.any.testing.evaluateInApp
import com.stungeye.any.testing.inLandscape
import com.stungeye.any.testing.tapAppInList
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class AppDialogsTest {

    @get:Rule val composeTestRule = createEmptyComposeRule()

    private val any = ApplicationProvider.getApplicationContext<AnyApplication>()

    /** `ask` opens a dialog after the script that calls it returns, then keeps the answer. */
    private val dialogs =
        deviceTestApp(
            "Dialogs",
            """<main><p>Dialogs</p></main>
<script>
  window.ask = (open) => setTimeout(() => (window.answer = String(open())));
  window.ready = true;
</script>""",
        )

    @Before
    fun saveTheTestApp() {
        runBlocking { any.apps.save(dialogs) }
    }

    @After
    fun deleteTheTestApp() {
        runBlocking { any.apps.delete(dialogs.info.id) }
    }

    @Test
    fun alert_showsItsMessage_andOkLetsThePageGoOn() {
        withDialogsOpen { scenario ->
            scenario.ask("alert('Saved.')")

            awaitText("Saved.")
            composeTestRule.onNodeWithText("OK").performClick()

            assertEquals("\"undefined\"", answer(scenario))
        }
    }

    @Test
    fun confirm_ok_isTrue() {
        withDialogsOpen { scenario ->
            scenario.ask("confirm('Keep it?')")

            awaitText("Keep it?")
            composeTestRule.onNodeWithText("OK").performClick()

            assertEquals("\"true\"", answer(scenario))
        }
    }

    @Test
    fun confirm_cancel_isFalse() {
        withDialogsOpen { scenario ->
            scenario.ask("confirm('Keep it?')")

            awaitText("Keep it?")
            composeTestRule.onNodeWithText("Cancel").performClick()

            assertEquals("\"false\"", answer(scenario))
        }
    }

    @Test
    fun prompt_ok_isTheTypedText() {
        withDialogsOpen { scenario ->
            scenario.ask("prompt('Your name?', 'Jo')")

            awaitText("Your name?")
            composeTestRule.onNodeWithText("Jo").performTextReplacement("Sam")
            composeTestRule.onNodeWithText("OK").performClick()

            assertEquals("\"Sam\"", answer(scenario))
        }
    }

    @Test
    fun prompt_cancel_isNull() {
        withDialogsOpen { scenario ->
            scenario.ask("prompt('Your name?', 'Jo')")

            awaitText("Your name?")
            composeTestRule.onNodeWithText("Cancel").performClick()

            assertEquals("\"null\"", answer(scenario))
        }
    }

    @Test
    fun rotation_withADialogOpen_keepsIt_andThePageGoesOn() {
        withDialogsOpen { scenario ->
            scenario.ask("confirm('Keep it?')")
            awaitText("Keep it?")

            composeTestRule.inLandscape(scenario) {
                composeTestRule.onNodeWithText("Keep it?").assertIsDisplayed()
                composeTestRule.onNodeWithText("OK").performClick()

                assertEquals("\"true\"", answer(scenario))
            }
        }
    }

    private fun withDialogsOpen(test: (ActivityScenario<MainActivity>) -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            composeTestRule.tapAppInList("Dialogs")
            composeTestRule.awaitInApp(scenario, dialogs.info.id, "window.ready")
            test(scenario)
        }
    }

    private fun ActivityScenario<MainActivity>.ask(dialog: String) {
        evaluateInApp(dialogs.info.id, "ask(() => $dialog)")
    }

    private fun awaitText(text: String) {
        composeTestRule.waitUntil("$text on screen", timeoutMillis = 10_000) {
            composeTestRule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun answer(scenario: ActivityScenario<MainActivity>) =
        composeTestRule.awaitInApp(scenario, dialogs.info.id, "window.answer")
}
