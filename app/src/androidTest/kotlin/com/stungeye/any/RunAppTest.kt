package com.stungeye.any

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
import org.junit.Rule
import org.junit.Test

class RunAppTest {

    @get:Rule val composeTestRule = createEmptyComposeRule()

    private val any = ApplicationProvider.getApplicationContext<AnyApplication>()

    /** Counts in memory only, so a reload would start it again at 0. */
    private val counter =
        deviceTestApp(
            "Counter",
            """<main><button id="add">0</button></main>
<script>
  let count = 0;
  const add = document.getElementById("add");
  add.onclick = () => (add.textContent = ++count);
  window.ready = true;
</script>""",
        )

    @After
    fun deleteTheTestApp() {
        runBlocking { any.apps.delete(counter.info.id) }
    }

    @Test
    fun tapAnApp_opensItUnderItsName_andBackReturnsToTheList() {
        runBlocking { any.apps.save(counter) }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            openCounter(scenario)

            composeTestRule.onNodeWithText("Counter").assertIsDisplayed()
            composeTestRule.onNodeWithText("Tally").assertDoesNotExist()

            composeTestRule.onNodeWithContentDescription("Back").performClick()

            composeTestRule.onNodeWithText("Tally").assertIsDisplayed()
        }
    }

    @Test
    fun rotation_keepsTheRunningApp_asItIs() {
        runBlocking { any.apps.save(counter) }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            openCounter(scenario)
            scenario.evaluateInApp(counter.info.id, "add.click(); add.click();")

            composeTestRule.inLandscape(scenario) {
                assertEquals("\"2\"", scenario.evaluateInApp(counter.info.id, "add.textContent"))
            }
        }
    }

    private fun openCounter(scenario: ActivityScenario<MainActivity>) {
        composeTestRule.tapAppInList("Counter")
        composeTestRule.awaitInApp(scenario, counter.info.id, "window.ready")
    }
}
