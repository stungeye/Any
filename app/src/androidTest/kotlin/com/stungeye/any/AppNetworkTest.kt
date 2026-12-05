package com.stungeye.any

import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.stungeye.any.runtime.origin
import com.stungeye.any.testing.OutsideServer
import com.stungeye.any.testing.appWebView
import com.stungeye.any.testing.awaitInApp
import com.stungeye.any.testing.deviceTestApp
import com.stungeye.any.testing.evaluateInApp
import com.stungeye.any.testing.tapAppInList
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * Core rule: apps reach the network only through Any. Each case opens an app that tries one way out
 * of its own, aimed at a server on the device. `AppBridgeTest` covers the way through Any.
 *
 * A probe that never tries, such as one with a typo, would pass by connecting to nothing. So each
 * case also proves its probe tried, as its [Proof] says.
 */
@RunWith(Parameterized::class)
class AppNetworkTest(
    private val path: String,
    private val probe: String,
    private val proof: Proof,
) {

    /** How a case shows its probe really tried. */
    sealed interface Proof {
        /**
         * The probe runs once more, aimed at the app's own origin, where Any's request interceptor
         * or navigation block sees it.
         */
        data object SeenAtOwnOrigin : Proof

        /** After the probe, [expression] is true in the page. */
        data class PageCheck(val expression: String) : Proof
    }

    @get:Rule val composeTestRule = createEmptyComposeRule()

    private val any = ApplicationProvider.getApplicationContext<AnyApplication>()
    private val server = OutsideServer()
    private val app =
        deviceTestApp(
            "Network $path",
            """<main><p>Network test</p></main>
<script>
  const outside = "https://${OutsideServer.HOST}:${server.port}/";
  const wait = (millis) => new Promise((resolve) => setTimeout(resolve, millis));
  // Counts what the page's policy blocked since the last run began.
  let violations = 0;
  document.addEventListener("securitypolicyviolation", () => violations++);
  // A blocked attempt often throws, which is fine. A probe returns a value only to report a leak.
  window.runProbe = (target, done) => {
    violations = 0;
    (async () => { $probe })()
      .catch(() => {})
      .then((leak) => (window[done] = leak ?? "done"));
  };
  window.ready = true;
</script>""",
        )

    @Before
    fun showTheServerCanBeReached() {
        server.connectFromTest()
        composeTestRule.waitUntil("the test's own connection", WAIT_MILLIS) {
            server.connectionCount == 1
        }
    }

    @After
    fun cleanUp() {
        server.close()
        runBlocking { any.apps.delete(app.info.id) }
    }

    @Test
    fun theProbeTries_andTheOutsideServerReceivesNothing() {
        runBlocking { any.apps.save(app) }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            composeTestRule.tapAppInList(app.info.name)
            composeTestRule.awaitInApp(scenario, app.info.id, "window.ready")

            if (proof == Proof.SeenAtOwnOrigin) {
                val ownTarget = "${app.info.id.origin}/own-probe/"
                val seen = scenario.recordingRequests {
                    runProbe(scenario, "\"$ownTarget\"", "ownProbed")
                }
                assertTrue(
                    "the probe at the app's own origin was seen: $seen",
                    seen.any { it.startsWith(ownTarget) },
                )
            }

            val probed = runProbe(scenario, "outside", "probed")
            // Some ways out, such as preconnect, go after the page moves on.
            Thread.sleep(SETTLE_MILLIS)

            assertEquals("\"done\"", probed)
            if (proof is Proof.PageCheck) {
                val tried =
                    composeTestRule.awaitInApp(scenario, app.info.id, "String(${proof.expression})")
                assertEquals("the probe tried: ${proof.expression}", "\"true\"", tried)
            }
            assertEquals("connections from the app", 1, server.connectionCount)
        }
    }

    /** Runs the probe against [target], a JavaScript expression, and returns what it reported. */
    private fun runProbe(
        scenario: ActivityScenario<MainActivity>,
        target: String,
        done: String,
    ): String {
        scenario.evaluateInApp(app.info.id, "runProbe($target, \"$done\")")
        return composeTestRule.awaitInApp(scenario, app.info.id, "window.$done")
    }

    /**
     * Runs [block] while the app's WebView records each URL it fetches or is asked to open. Any's
     * own client still answers each one, and is put back before this returns.
     */
    private fun ActivityScenario<MainActivity>.recordingRequests(block: () -> Unit): List<String> {
        lateinit var recorder: RecordingClient
        onActivity { activity ->
            val webView = checkNotNull(activity.appWebView(app.info.id))
            recorder = RecordingClient(webView.webViewClient)
            webView.webViewClient = recorder
        }
        try {
            block()
        } finally {
            onActivity { activity ->
                checkNotNull(activity.appWebView(app.info.id)).webViewClient = recorder.any
            }
        }
        return recorder.urls.toList()
    }

    /** Records each URL, then passes it to [any], Any's own client, for its answer. */
    private class RecordingClient(val any: WebViewClient) : WebViewClient() {
        val urls = CopyOnWriteArrayList<String>()

        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) =
            any.shouldInterceptRequest(view, request).also { urls += request.url.toString() }

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
            any.shouldOverrideUrlLoading(view, request).also { urls += request.url.toString() }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail) =
            any.onRenderProcessGone(view, detail)
    }

    companion object {
        const val WAIT_MILLIS = 10_000L
        const val SETTLE_MILLIS = 2_000L

        /** The page's policy blocked the probe, so it tried. */
        val POLICY_VIOLATION = Proof.PageCheck("violations > 0")

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun paths() =
            listOf(
                arrayOf(
                    "fetch",
                    """await fetch(target + "fetch").catch(() => {});""",
                    Proof.SeenAtOwnOrigin,
                ),
                arrayOf(
                    "xhr",
                    """
    const request = new XMLHttpRequest();
    request.open("GET", target + "xhr");
    await new Promise((resolve) => {
      request.onloadend = resolve;
      request.send();
    });""",
                    Proof.SeenAtOwnOrigin,
                ),
                arrayOf(
                    "image",
                    """
    const image = new Image();
    await new Promise((resolve) => {
      image.onload = image.onerror = resolve;
      image.src = target + "image";
    });""",
                    Proof.SeenAtOwnOrigin,
                ),
                arrayOf(
                    "beacon",
                    """
    navigator.sendBeacon(target + "beacon", "data");
    await wait(1000);""",
                    Proof.SeenAtOwnOrigin,
                ),
                arrayOf(
                    "eventSource",
                    """
    const events = new EventSource(target + "events");
    await new Promise((resolve) => {
      events.onopen = events.onerror = resolve;
      setTimeout(resolve, 3000);
    });
    events.close();""",
                    Proof.SeenAtOwnOrigin,
                ),
                // The policy blocks frames even from the app's own origin.
                arrayOf(
                    "iframe",
                    """
    const frame = document.createElement("iframe");
    frame.src = target + "frame";
    document.body.append(frame);
    await wait(2000);""",
                    POLICY_VIOLATION,
                ),
                // The policy blocks forms even to the app's own origin.
                arrayOf(
                    "formPost",
                    """
    const form = document.createElement("form");
    form.method = "post";
    form.action = target + "form";
    form.innerHTML = '<input name="data" value="secret">';
    document.body.append(form);
    form.submit();
    await wait(2000);""",
                    POLICY_VIOLATION,
                ),
                // If the link were followed, the app's page would be gone and never report.
                arrayOf(
                    "link",
                    """
    const link = document.createElement("a");
    link.href = target + "link";
    document.body.append(link);
    link.click();
    await wait(2000);""",
                    Proof.SeenAtOwnOrigin,
                ),
                // The interceptor never sees a WebSocket.
                arrayOf(
                    "websocket",
                    """
    const socket = new WebSocket(target.replace("https", "wss") + "socket");
    await new Promise((resolve) => {
      socket.onopen = socket.onerror = socket.onclose = resolve;
      setTimeout(resolve, 3000);
    });""",
                    POLICY_VIOLATION,
                ),
                // The policy blocks workers, so the worker's fetch never runs.
                arrayOf(
                    "worker",
                    """
    const code = "fetch('" + target + "worker').catch(() => {})";
    new Worker(URL.createObjectURL(new Blob([code], { type: "text/javascript" })));
    await wait(2000);""",
                    POLICY_VIOLATION,
                ),
                // A service worker's script must come from the app's own host, which the
                // interceptor never sees, so no case can aim one at the server. This one checks
                // that no service worker can be registered at all.
                arrayOf(
                    "serviceWorker",
                    """
    const registered = await navigator.serviceWorker.register("/worker.js").then(
      () => true,
      () => false,
    );
    if (registered) return "a service worker was registered";""",
                    POLICY_VIOLATION,
                ),
                // Neither the interceptor nor the policy sees these, so the check is that each
                // link is in the page, with a kind this WebView knows.
                arrayOf(
                    "preconnect",
                    """
    for (const rel of ["preconnect", "dns-prefetch", "prefetch"]) {
      const link = document.createElement("link");
      link.rel = rel;
      link.href = target + rel;
      document.head.append(link);
    }
    await wait(1000);""",
                    Proof.PageCheck(
                        """["preconnect", "dns-prefetch", "prefetch"].every((rel) =>
      document.head.querySelector('link[rel="' + rel + '"][href="' + outside + rel + '"]') &&
      document.createElement("link").relList.supports(rel))"""
                    ),
                ),
            )
    }
}
