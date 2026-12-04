package com.stungeye.any

import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.stungeye.any.apps.App
import com.stungeye.any.testing.awaitInApp
import com.stungeye.any.testing.deviceTestApp
import com.stungeye.any.testing.tapAppInList
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** What an app's page is missing, so it cannot leave its origin or share data another way. */
class AppPageLockdownTest {

    @get:Rule val composeTestRule = createEmptyComposeRule()

    private val any = ApplicationProvider.getApplicationContext<AnyApplication>()
    private var app: App? = null

    @After
    fun deleteTheTestApp() {
        runBlocking { app?.let { any.apps.delete(it.info.id) } }
    }

    // The rest of the WebRTC gap is issue 17 in docs/no-fix-issues.md.
    @Test
    fun webRtc_isGoneFromThePage() {
        val found =
            runInApp(
                "WebRTC",
                """typeof RTCPeerConnection + " " + typeof webkitRTCPeerConnection + " " +
                  typeof RTCDataChannel""",
            )

        assertEquals("\"undefined undefined undefined\"", found)
    }

    // A cookie for apps.any.stungeye.com would be shared by every app.
    @Test
    fun cookies_areOff() {
        val found =
            runInApp(
                "Cookies",
                """(document.cookie = "shared=yes; domain=apps.any.stungeye.com",
                  document.cookie = "own=yes", document.cookie)""",
            )

        assertEquals("\"\"", found)
    }

    /** Opens an app that sets `window.found` to [expression], and returns it as JSON. */
    private fun runInApp(name: String, expression: String): String {
        val app = deviceTestApp(name, "<script>window.found = $expression;</script>")
        this.app = app
        runBlocking { any.apps.save(app) }
        return ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            composeTestRule.tapAppInList(name)
            composeTestRule.awaitInApp(scenario, app.info.id, "window.found")
        }
    }
}
