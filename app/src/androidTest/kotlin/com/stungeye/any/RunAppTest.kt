package com.stungeye.any

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.stungeye.any.apps.AppId
import com.stungeye.any.testing.appWebView
import com.stungeye.any.testing.awaitInApp
import com.stungeye.any.testing.deviceTestApp
import com.stungeye.any.testing.evaluateInApp
import com.stungeye.any.testing.inLandscape
import com.stungeye.any.testing.tapAppInList
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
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

    /** Ticks every 50 ms, and keeps the longest gap between two ticks. */
    private val ticker =
        deviceTestApp(
            "Ticker",
            """<main><p>Ticking</p></main>
<script>
  let ticks = 0;
  let last = Date.now();
  let longestGap = 0;
  setInterval(() => {
    const now = Date.now();
    longestGap = Math.max(longestGap, now - last);
    last = now;
    ticks += 1;
  }, 50);
  window.ready = true;
</script>""",
        )

    /** Keeps each visibility state the page is told of, in order. */
    private val watcher =
        deviceTestApp(
            "Watcher",
            """<main><p>Watching</p></main>
<script>
  const states = [];
  document.addEventListener("visibilitychange", () => states.push(document.visibilityState));
  window.ready = true;
</script>""",
        )

    @After
    fun deleteTheTestApps() {
        runBlocking {
            any.apps.delete(counter.info.id)
            any.apps.delete(ticker.info.id)
            any.apps.delete(watcher.info.id)
        }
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

    @Test
    fun goingToTheBackground_pausesTheApp_andComingBack_resumesIt() {
        runBlocking { any.apps.save(ticker) }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            composeTestRule.tapAppInList("Ticker")
            composeTestRule.awaitInApp(scenario, ticker.info.id, "window.ready")

            scenario.moveToState(Lifecycle.State.CREATED)
            Thread.sleep(5_000)
            scenario.moveToState(Lifecycle.State.RESUMED)

            val ticks = composeTestRule.awaitInApp(scenario, ticker.info.id, "ticks")
            composeTestRule.awaitInApp(scenario, ticker.info.id, "ticks > $ticks ? true : null")
            val longestGap = scenario.evaluateInApp(ticker.info.id, "longestGap")!!.toInt()
            assertTrue("The longest gap was $longestGap ms", longestGap >= 4_000)
        }
    }

    @Test
    fun goingToTheBackground_mutesTheApp_andComingBack_unmutesIt() {
        assumeTrue(WebViewFeature.isFeatureSupported(WebViewFeature.MUTE_AUDIO))
        runBlocking { any.apps.save(counter) }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            openCounter(scenario)

            scenario.moveToState(Lifecycle.State.CREATED)
            assertTrue("Muted while away", scenario.isAppMuted(counter.info.id))

            scenario.moveToState(Lifecycle.State.RESUMED)
            assertFalse("Muted after coming back", scenario.isAppMuted(counter.info.id))
        }
    }

    /** The generator's prompt tells apps to pause their sound on `visibilitychange`. */
    @Test
    fun goingToTheBackground_hidesThePage_andComingBack_showsIt() {
        runBlocking { any.apps.save(watcher) }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            composeTestRule.tapAppInList("Watcher")
            composeTestRule.awaitInApp(scenario, watcher.info.id, "window.ready")
            assertEquals(
                "\"visible\"",
                scenario.evaluateInApp(watcher.info.id, "document.visibilityState"),
            )

            scenario.moveToState(Lifecycle.State.CREATED)
            assertEquals(
                "Hidden while away",
                "\"hidden\"",
                scenario.evaluateInApp(watcher.info.id, "document.visibilityState"),
            )

            scenario.moveToState(Lifecycle.State.RESUMED)
            composeTestRule.awaitInApp(
                scenario,
                watcher.info.id,
                "states.length === 2 ? states.join() : null",
            )
            assertEquals(
                "\"hidden,visible\"",
                scenario.evaluateInApp(watcher.info.id, "states.join()"),
            )
        }
    }

    private fun ActivityScenario<MainActivity>.isAppMuted(id: AppId): Boolean {
        var muted = false
        onActivity { muted = WebViewCompat.isAudioMuted(checkNotNull(it.appWebView(id))) }
        return muted
    }

    private fun openCounter(scenario: ActivityScenario<MainActivity>) {
        composeTestRule.tapAppInList("Counter")
        composeTestRule.awaitInApp(scenario, counter.info.id, "window.ready")
    }
}
