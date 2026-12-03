package com.stungeye.any

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.stungeye.any.apps.App
import com.stungeye.any.testing.awaitInApp
import com.stungeye.any.testing.deviceTestApp
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Core rule: each app runs in its own origin, so apps cannot read each other's data. */
class AppOriginTest {

    @get:Rule val composeTestRule = createEmptyComposeRule()

    private val any = ApplicationProvider.getApplicationContext<AnyApplication>()

    private val appA = deviceTestApp("Origin A", READ_THEN_WRITE)
    private val appB = deviceTestApp("Origin B", READ_THEN_WRITE)

    @After
    fun deleteTheTestApps() {
        runBlocking { listOf(appA, appB).forEach { any.apps.delete(it.info.id) } }
    }

    @Test
    fun eachApp_seesOnlyItsOwnSavedData_andDeletingAnAppDeletesIt() {
        runBlocking {
            any.apps.save(appA)
            any.apps.save(appB)
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            assertEquals(NOTHING, readThenWrite(scenario, appA))
            assertEquals(NOTHING, readThenWrite(scenario, appB))
            // A sees what it saved, so B seeing nothing of A's means B cannot reach it.
            assertEquals(ALL, readThenWrite(scenario, appA))

            composeTestRule.onNodeWithContentDescription("Options for Origin A").performClick()
            composeTestRule.onNodeWithText("Delete").performClick()
            composeTestRule.onNodeWithText("Delete").performClick()
            // The row goes at once; the app's files go once its data is wiped.
            composeTestRule.waitUntil(WAIT_MILLIS) {
                runBlocking { any.apps.read(appA.info.id) } == null
            }
        }

        // IDs are never reused, but a new app at A's origin shows whether A's data is gone.
        runBlocking { any.apps.save(appA) }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            assertEquals(NOTHING, readThenWrite(scenario, appA))
        }
    }

    /** Opens [app] from the list, and returns what its page found before it wrote. */
    private fun readThenWrite(scenario: ActivityScenario<MainActivity>, app: App): String {
        composeTestRule.waitUntil(WAIT_MILLIS) {
            composeTestRule.onAllNodes(hasText(app.info.name)).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText(app.info.name).performClick()
        val found = composeTestRule.awaitInApp(scenario, app.info.id, "window.found")
        composeTestRule.onNodeWithContentDescription("Back").performClick()
        return found
    }

    private companion object {
        const val WAIT_MILLIS = 10_000L
        const val NOTHING = "\"{\\\"local\\\":null,\\\"idb\\\":null,\\\"cache\\\":null}\""
        const val ALL =
            "\"{\\\"local\\\":\\\"saved\\\",\\\"idb\\\":\\\"saved\\\",\\\"cache\\\":\\\"saved\\\"}\""

        /** Sets `window.found` to what was saved, as JSON, once it has saved its own. */
        const val READ_THEN_WRITE =
            """<main><p>Origin test</p></main>
<script>
  const openDatabase = () => new Promise((resolve, reject) => {
    const request = indexedDB.open("test", 1);
    request.onupgradeneeded = () => request.result.createObjectStore("values");
    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error);
  });
  const done = (request) => new Promise((resolve, reject) => {
    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error);
  });
  (async () => {
    const database = await openDatabase();
    const cached = await caches.match("/saved");
    const found = {
      local: localStorage.getItem("value"),
      idb: (await done(database.transaction("values").objectStore("values").get("value"))) ?? null,
      cache: cached ? await cached.text() : null,
    };
    localStorage.setItem("value", "saved");
    const transaction = database.transaction("values", "readwrite");
    transaction.objectStore("values").put("saved", "value");
    await new Promise((resolve) => (transaction.oncomplete = resolve));
    await (await caches.open("test")).put("/saved", new Response("saved"));
    database.close();
    window.found = JSON.stringify(found);
  })().catch((error) => (window.found = "error: " + error));
</script>"""
    }
}
