package com.stungeye.any.testing

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import com.stungeye.any.apps.App
import com.stungeye.any.apps.AppId
import com.stungeye.any.apps.AppInfo
import com.stungeye.any.apps.SHELL_VERSION
import com.stungeye.any.runtime.origin
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.time.Clock

fun deviceTestApp(name: String, html: String, id: AppId = AppId.random()): App {
    val now = Clock.System.now()
    return App(
        AppInfo(
            formatVersion = 1,
            name = name,
            description = "A device test app.",
            id = id,
            created = now,
            updated = now,
            shellVersion = SHELL_VERSION,
        ),
        html,
    )
}

/** Waits for the app [name] in the list, then taps it. */
fun ComposeTestRule.tapAppInList(name: String) {
    awaitText(name)
    onNodeWithText(name).performClick()
}

/** Waits until some node, in any window such as a dialog, shows exactly [text]. */
fun ComposeTestRule.awaitText(text: String) {
    waitUntil("$text on screen", timeoutMillis = 10_000) {
        onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }
}

/**
 * Waits until [expression] is not null in the page of the app [id], and returns it as JSON. A page
 * at another origin, such as one still closing, is never asked. It waits with the rule, so Compose
 * draws frames meanwhile.
 */
fun <A : Activity> ComposeTestRule.awaitInApp(
    scenario: ActivityScenario<A>,
    id: AppId,
    expression: String,
): String {
    var value: String? = null
    waitUntil("$expression in the app's page", timeoutMillis = 10_000) {
        value = scenario.evaluateInApp(id, "($expression) ?? null")?.takeIf { it != "null" }
        value != null
    }
    return checkNotNull(value)
}

/** Runs [script] in the page of the app [id]. Null if that page is not open. */
fun <A : Activity> ActivityScenario<A>.evaluateInApp(id: AppId, script: String): String? {
    val done = CountDownLatch(1)
    var result: String? = null
    onActivity { activity ->
        val webView = activity.appWebView(id)
        if (webView == null) {
            done.countDown()
        } else {
            webView.evaluateJavascript(script) {
                result = it
                done.countDown()
            }
        }
    }
    if (!done.await(5, TimeUnit.SECONDS)) throw AssertionError("The page did not answer")
    return result
}

/** The WebView showing the page of the app [id], or null if that page is not open. */
fun Activity.appWebView(id: AppId): WebView? =
    webViewsIn(window.decorView).firstOrNull { it.url?.startsWith(id.origin + "/") == true }

private fun webViewsIn(view: View): List<WebView> =
    when (view) {
        is WebView -> listOf(view)
        is ViewGroup -> (0 until view.childCount).flatMap { webViewsIn(view.getChildAt(it)) }
        else -> emptyList()
    }
