package com.stungeye.any

import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.stungeye.any.testing.awaitInApp
import com.stungeye.any.testing.awaitText
import com.stungeye.any.testing.deviceTestApp
import com.stungeye.any.testing.evaluateInApp
import com.stungeye.any.testing.tapAppInList
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class AppUndoTest {

    @get:Rule val composeTestRule = createEmptyComposeRule()

    private val any = ApplicationProvider.getApplicationContext<AnyApplication>()

    private val old = deviceTestApp("Undoable", page("old"))
    private val new = old.copy(html = page("new"))

    @Before
    fun saveTheTestAppTwice() {
        runBlocking {
            any.apps.save(old)
            any.apps.save(new)
        }
    }

    @After
    fun deleteTheTestApp() {
        runBlocking { any.apps.delete(old.info.id) }
    }

    @Test
    fun undoLastChange_reloadsThePreviousPage_andKeepsTheSavedData() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            composeTestRule.tapAppInList("Undoable")
            composeTestRule.awaitInApp(scenario, old.info.id, "window.version === 'new' || null")
            scenario.evaluateInApp(old.info.id, "localStorage.setItem('kept', 'yes')")

            composeTestRule.onNodeWithContentDescription("More options").performClick()
            composeTestRule.onNodeWithText("Undo last change").performClick()
            composeTestRule.awaitText("Undo last change?")
            composeTestRule.onNodeWithText("Undo").performClick()

            composeTestRule.awaitInApp(scenario, old.info.id, "window.version === 'old' || null")
            assertEquals(
                "\"yes\"",
                scenario.evaluateInApp(old.info.id, "localStorage.getItem('kept')"),
            )
        }
    }

    private companion object {
        fun page(version: String) =
            "<main><p>$version</p></main>\n<script>window.version = '$version';</script>"
    }
}
