package com.stungeye.any

import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.stungeye.any.testing.OutsideServer
import com.stungeye.any.testing.awaitInApp
import com.stungeye.any.testing.deviceTestApp
import com.stungeye.any.testing.tapAppInList
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * Core rule: apps reach the network only through Any. Each case opens an app that tries one way out
 * of its own, aimed at a server on the device. `AppBridgeTest` covers the way through Any.
 */
@RunWith(Parameterized::class)
class AppNetworkTest(private val path: String, private val probe: String) {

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
  // A blocked attempt often throws, which is fine. A probe returns a value only to report a leak.
  (async () => { $probe })()
    .catch(() => {})
    .then((leak) => (window.probed = leak ?? "done"));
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
    fun theOutsideServer_receivesNothing() {
        runBlocking { any.apps.save(app) }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            composeTestRule.tapAppInList(app.info.name)

            val probed = composeTestRule.awaitInApp(scenario, app.info.id, "window.probed")
            // Some ways out, such as preconnect, go after the page moves on.
            Thread.sleep(SETTLE_MILLIS)

            assertEquals("\"done\"", probed)
            assertEquals("connections from the app", 1, server.connectionCount)
        }
    }

    companion object {
        const val WAIT_MILLIS = 10_000L
        const val SETTLE_MILLIS = 2_000L

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun paths() =
            listOf(
                arrayOf("fetch", """await fetch(outside + "fetch").catch(() => {});"""),
                arrayOf(
                    "xhr",
                    """
    const request = new XMLHttpRequest();
    request.open("GET", outside + "xhr");
    await new Promise((resolve) => {
      request.onloadend = resolve;
      request.send();
    });""",
                ),
                arrayOf(
                    "image",
                    """
    const image = new Image();
    await new Promise((resolve) => {
      image.onload = image.onerror = resolve;
      image.src = outside + "image";
    });""",
                ),
                arrayOf(
                    "beacon",
                    """
    navigator.sendBeacon(outside + "beacon", "data");
    await wait(1000);""",
                ),
                arrayOf(
                    "eventSource",
                    """
    const events = new EventSource(outside + "events");
    await new Promise((resolve) => {
      events.onopen = events.onerror = resolve;
      setTimeout(resolve, 3000);
    });
    events.close();""",
                ),
                arrayOf(
                    "iframe",
                    """
    const frame = document.createElement("iframe");
    frame.src = outside + "frame";
    document.body.append(frame);
    await wait(2000);""",
                ),
                arrayOf(
                    "formPost",
                    """
    const form = document.createElement("form");
    form.method = "post";
    form.action = outside + "form";
    form.innerHTML = '<input name="data" value="secret">';
    document.body.append(form);
    form.submit();
    await wait(2000);""",
                ),
                // If the link were followed, the app's page would be gone and never report.
                arrayOf(
                    "link",
                    """
    const link = document.createElement("a");
    link.href = outside + "link";
    document.body.append(link);
    link.click();
    await wait(2000);""",
                ),
                arrayOf(
                    "websocket",
                    """
    const socket = new WebSocket(outside.replace("https", "wss") + "socket");
    await new Promise((resolve) => {
      socket.onopen = socket.onerror = socket.onclose = resolve;
      setTimeout(resolve, 3000);
    });""",
                ),
                arrayOf(
                    "worker",
                    """
    const code = "fetch('" + outside + "worker').catch(() => {})";
    new Worker(URL.createObjectURL(new Blob([code], { type: "text/javascript" })));
    await wait(2000);""",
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
                ),
                arrayOf(
                    "preconnect",
                    """
    for (const rel of ["preconnect", "dns-prefetch", "prefetch"]) {
      const link = document.createElement("link");
      link.rel = rel;
      link.href = outside + rel;
      document.head.append(link);
    }
    await wait(1000);""",
                ),
            )
    }
}
