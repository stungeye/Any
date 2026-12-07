package com.stungeye.any

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.stungeye.any.testing.appWebView
import com.stungeye.any.testing.awaitInApp
import com.stungeye.any.testing.awaitText
import com.stungeye.any.testing.deviceTestApp
import com.stungeye.any.testing.evaluateInApp
import com.stungeye.any.testing.tapAppInList
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class AppErrorsTest {

    @get:Rule val composeTestRule = createEmptyComposeRule()

    private val any = ApplicationProvider.getApplicationContext<AnyApplication>()

    /** `fail` throws from line 4 of the fragment. `reject` rejects a promise no one catches. */
    private val failing =
        deviceTestApp(
            "Failing",
            """<main><p>Failing</p></main>
<script>
  window.ready = true;
  window.fail = () => setTimeout(function explode() { throw new Error("boom"); });
  window.reject = () => setTimeout(() => Promise.reject(new Error("nope")));
</script>""",
        )

    @Before
    fun saveTheTestApp() {
        runBlocking { any.apps.save(failing) }
    }

    @After
    fun deleteTheTestApp() {
        runBlocking { any.apps.delete(failing.info.id) }
    }

    @Test
    fun anUncaughtError_showsTheBar_withItsMessageLineAndCalls() {
        withFailingOpen { scenario ->
            scenario.evaluateInApp(failing.info.id, "fail()")

            composeTestRule.awaitText("Something went wrong in this app.")
            composeTestRule.onNodeWithText("Details").performClick()

            composeTestRule.onNodeWithText("Uncaught Error: boom").assertIsDisplayed()
            composeTestRule.onNodeWithText("Line 4, column", substring = true).assertIsDisplayed()
            composeTestRule.onNodeWithText("at explode").assertIsDisplayed()
        }
    }

    @Test
    fun aRejectedPromise_afterAnError_isCounted_andTheFirstErrorIsShown() {
        withFailingOpen { scenario ->
            scenario.evaluateInApp(failing.info.id, "fail()")
            composeTestRule.awaitText("Something went wrong in this app.")
            scenario.evaluateInApp(failing.info.id, "reject()")

            composeTestRule.awaitText("Something went wrong in this app (2 errors).")
            composeTestRule.onNodeWithText("Details").performClick()

            composeTestRule.onNodeWithText("Uncaught Error: boom").assertIsDisplayed()
        }
    }

    @Test
    fun aRejectedPromise_showsTheBar_withItsReason() {
        withFailingOpen { scenario ->
            scenario.evaluateInApp(failing.info.id, "reject()")

            composeTestRule.awaitText("Something went wrong in this app.")
            composeTestRule.onNodeWithText("Details").performClick()

            composeTestRule.onNodeWithText("Uncaught (in promise) Error: nope").assertIsDisplayed()
        }
    }

    @Test
    fun fix_opensTheFixScreen_withTheErrorsAttached() {
        withFailingOpen { scenario ->
            scenario.evaluateInApp(failing.info.id, "fail()")
            composeTestRule.awaitText("Something went wrong in this app.")
            scenario.evaluateInApp(failing.info.id, "reject()")
            composeTestRule.awaitText("Something went wrong in this app (2 errors).")

            composeTestRule.onNodeWithText("Fix").performClick()

            composeTestRule.awaitText("Fixing 2 errors")
            composeTestRule.onNodeWithText("Fix app").assertIsDisplayed()
        }
    }

    @Test
    fun dismissingTheBar_hidesIt() {
        withFailingOpen { scenario ->
            scenario.evaluateInApp(failing.info.id, "fail()")
            composeTestRule.awaitText("Something went wrong in this app.")

            composeTestRule.onNodeWithContentDescription("Dismiss").performClick()

            composeTestRule.onNodeWithText("Something went wrong in this app.").assertDoesNotExist()
        }
    }

    @Test
    fun aCrashedPage_leavesAnyRunning_andSaysTheAppStopped() {
        withFailingOpen { scenario ->
            scenario.onActivity { it.appWebView(failing.info.id)?.loadUrl("chrome://crash") }

            composeTestRule.awaitText("This app stopped.")
            composeTestRule.onNodeWithContentDescription("Back").performClick()

            composeTestRule.awaitText("Failing")
        }
    }

    private fun withFailingOpen(test: (ActivityScenario<MainActivity>) -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            composeTestRule.tapAppInList("Failing")
            composeTestRule.awaitInApp(scenario, failing.info.id, "window.ready")
            test(scenario)
        }
    }
}
