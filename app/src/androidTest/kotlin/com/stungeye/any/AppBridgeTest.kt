package com.stungeye.any

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.stungeye.any.apps.AppGrants
import com.stungeye.any.apps.HostGrant
import com.stungeye.any.runtime.BridgeHttp
import com.stungeye.any.runtime.FetchClient
import com.stungeye.any.runtime.FetchRequest
import com.stungeye.any.runtime.FetchResult
import com.stungeye.any.testing.OutsideServer
import com.stungeye.any.testing.awaitInApp
import com.stungeye.any.testing.awaitText
import com.stungeye.any.testing.deviceTestApp
import com.stungeye.any.testing.evaluateInApp
import com.stungeye.any.testing.inLandscape
import com.stungeye.any.testing.tapAppInList
import com.stungeye.any.ui.app.AppRoute
import com.stungeye.any.ui.app.AppViewModel
import com.stungeye.any.ui.theme.AnyTheme
import com.stungeye.llm.Effort
import com.stungeye.llm.LlmClient
import com.stungeye.llm.LlmEvent
import com.stungeye.llm.LlmMessage
import com.stungeye.llm.LlmRequest
import com.stungeye.llm.LlmRole
import com.stungeye.llm.LlmSettings
import com.stungeye.llm.Provider
import com.stungeye.llm.ProviderId
import com.stungeye.llm.ProviderType
import com.stungeye.llm.SavedModel
import com.stungeye.llm.SavedModelId
import com.stungeye.llm.SettingsSnapshot
import com.stungeye.llm.StopReason
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Collections
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Calls through `any`, from a real page, to Any and back. */
class AppBridgeTest {

    @get:Rule val composeTestRule = createEmptyComposeRule()

    private val any = ApplicationProvider.getApplicationContext<AnyApplication>()

    /** `ask` calls `any.llm` and keeps what it gives, or its error's code, in `result`. */
    private val app =
        deviceTestApp(
            "Bridge",
            """<main><p>Bridge</p></main>
<script>
  window.parts = [];
  window.ask = () =>
    any
      .llm({ system: "Be brief.", messages: [{ role: "user", text: "Hi" }], onText: (part) => parts.push(part) })
      .then((text) => (window.result = JSON.stringify({ text, parts })))
      .catch((error) => (window.result = "failed: " + error.code));
  window.askWithNull = () =>
    any.llm(null).catch((error) => (window.result = "failed: " + error.code));
  window.fetchIt = () =>
    any
      .fetch("https://api.example.com/a", { method: "POST", headers: new Headers({ "X-A": "1" }), body: "Hi" })
      .then((res) => (window.result = JSON.stringify(res)))
      .catch((error) => (window.result = "failed: " + error.code));
  window.fetchUrl = (url) =>
    any
      .fetch(url)
      .then((res) => (window.result = "status " + res.status))
      .catch((error) => (window.result = "failed: " + error.code));
  window.ready = true;
</script>""",
        )

    @After
    fun deleteTheTestApp() {
        runBlocking { any.apps.delete(app.info.id) }
    }

    @Test
    fun llm_streamsEachPartToOnText_andGivesTheWholeReply() {
        val requests = Collections.synchronizedList(mutableListOf<LlmRequest>())
        val client =
            object : LlmClient {
                override fun stream(request: LlmRequest) = flow {
                    requests += request
                    emit(LlmEvent.Text("Hel"))
                    emit(LlmEvent.Text("lo"))
                    emit(LlmEvent.Done(StopReason.END, 1, 2))
                }
            }
        runBlocking {
            any.apps.save(app)
            any.appGrants.updateGrants(app.info.id) { AppGrants(model = MODEL.id) }
        }
        inAppRoute(client, { _, _ -> error("Not expected") }) { scenario ->
            scenario.evaluateInApp(app.info.id, "ask()")

            assertEquals(
                "\"{\\\"text\\\":\\\"Hello\\\",\\\"parts\\\":[\\\"Hel\\\",\\\"lo\\\"]}\"",
                composeTestRule.awaitInApp(scenario, app.info.id, "window.result"),
            )
            assertEquals(
                listOf(LlmRequest(MODEL.id, "Be brief.", listOf(LlmMessage(LlmRole.USER, "Hi")))),
                requests,
            )
        }
    }

    @Test
    fun fetch_toAnAllowedHost_sendsTheRequest_andGivesTheReply() {
        val requests = Collections.synchronizedList(mutableListOf<FetchRequest>())
        val fetch = FetchClient { request, _ ->
            requests += request
            FetchResult.Done(201, mapOf("content-type" to "text/plain"), "Made")
        }
        runBlocking {
            any.apps.save(app)
            any.appGrants.updateGrants(app.info.id) {
                AppGrants(hosts = mapOf("api.example.com" to HostGrant(allowed = true)))
            }
        }
        inAppRoute(NO_LLM, fetch) { scenario ->
            scenario.evaluateInApp(app.info.id, "fetchIt()")

            assertEquals(
                "\"{\\\"status\\\":201,\\\"headers\\\":{\\\"content-type\\\":" +
                    "\\\"text/plain\\\"},\\\"text\\\":\\\"Made\\\"}\"",
                composeTestRule.awaitInApp(scenario, app.info.id, "window.result"),
            )
            assertEquals(
                listOf(
                    FetchRequest("https://api.example.com/a", "POST", mapOf("x-a" to "1"), "Hi")
                ),
                requests,
            )
        }
    }

    // Core rule. This client could reach loopback, so only the denial keeps the call from the
    // server.
    @Test
    fun fetch_toADeniedHost_failsWithDenied_andMakesNoConnection() {
        OutsideServer().use { server ->
            showTheServerCanBeReached(server)
            runBlocking {
                any.apps.save(app)
                any.appGrants.updateGrants(app.info.id) {
                    AppGrants(hosts = mapOf(OutsideServer.HOST to HostGrant(allowed = false)))
                }
            }
            inAppRoute(NO_LLM, BridgeHttp(addressAllowed = { true })) { scenario ->
                scenario.evaluateInApp(
                    app.info.id,
                    "fetchUrl('https://${OutsideServer.HOST}:${server.port}/')",
                )

                assertEquals(
                    "\"failed: denied\"",
                    composeTestRule.awaitInApp(scenario, app.info.id, "window.result"),
                )
                Thread.sleep(SETTLE_MILLIS)
                assertEquals("connections from the app", 1, server.connectionCount)
            }
        }
    }

    // Core rule, with the client Any itself uses.
    @Test
    fun fetch_toAnAllowedHostOnLoopback_failsWithPrivateAddress_andMakesNoConnection() {
        OutsideServer().use { server ->
            showTheServerCanBeReached(server)
            runBlocking {
                any.apps.save(app)
                any.appGrants.updateGrants(app.info.id) {
                    AppGrants(hosts = mapOf("localhost" to HostGrant(allowed = true)))
                }
            }
            inAppRoute(NO_LLM, any.bridgeHttp) { scenario ->
                scenario.evaluateInApp(app.info.id, "fetchUrl('https://localhost:${server.port}/')")

                assertEquals(
                    "\"failed: private-address\"",
                    composeTestRule.awaitInApp(scenario, app.info.id, "window.result"),
                )
                Thread.sleep(SETTLE_MILLIS)
                assertEquals("connections from the app", 1, server.connectionCount)
            }
        }
    }

    // Core rule: the home-network mark never opens loopback.
    @Test
    fun fetch_toAHostOnTheHomeNetworkOnLoopback_failsWithPrivateAddress_andMakesNoConnection() {
        OutsideServer().use { server ->
            showTheServerCanBeReached(server)
            runBlocking {
                any.apps.save(app)
                any.appGrants.updateGrants(app.info.id) {
                    AppGrants(
                        hosts = mapOf("localhost" to HostGrant(allowed = true, homeNetwork = true))
                    )
                }
            }
            inAppRoute(NO_LLM, any.bridgeHttp) { scenario ->
                scenario.evaluateInApp(app.info.id, "fetchUrl('https://localhost:${server.port}/')")

                assertEquals(
                    "\"failed: private-address\"",
                    composeTestRule.awaitInApp(scenario, app.info.id, "window.result"),
                )
                Thread.sleep(SETTLE_MILLIS)
                assertEquals("connections from the app", 1, server.connectionCount)
            }
        }
    }

    // Core rule: the device's own Wi-Fi address reaches the device, so it counts as loopback.
    @Test
    fun fetch_toAHostOnTheHomeNetworkAtTheDevicesOwnAddress_failsWithPrivateAddress() {
        val own =
            NetworkInterface.getNetworkInterfaces()
                .asSequence()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.asSequence() }
                .firstOrNull { it is Inet4Address }
                ?.hostAddress
                ?: error("The device needs an IPv4 address other than loopback for this test.")
        OutsideServer(own).use { server ->
            showTheServerCanBeReached(server)
            runBlocking {
                any.apps.save(app)
                any.appGrants.updateGrants(app.info.id) {
                    AppGrants(hosts = mapOf(own to HostGrant(allowed = true, homeNetwork = true)))
                }
            }
            inAppRoute(NO_LLM, any.bridgeHttp) { scenario ->
                scenario.evaluateInApp(app.info.id, "fetchUrl('https://$own:${server.port}/')")

                assertEquals(
                    "\"failed: private-address\"",
                    composeTestRule.awaitInApp(scenario, app.info.id, "window.result"),
                )
                Thread.sleep(SETTLE_MILLIS)
                assertEquals("connections from the app", 1, server.connectionCount)
            }
        }
    }

    /** Connects from the test, so a count that stays at one means the server was reachable. */
    private fun showTheServerCanBeReached(server: OutsideServer) {
        server.connectFromTest()
        composeTestRule.waitUntil("the test's own connection", WAIT_MILLIS) {
            server.connectionCount == 1
        }
    }

    /** Runs [test] with the app open on its own App screen, with [llm] and [fetch]. */
    private fun inAppRoute(
        llm: LlmClient,
        fetch: FetchClient,
        test: (ActivityScenario<ComponentActivity>) -> Unit,
    ) {
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    AnyTheme {
                        AppRoute(
                            viewModel {
                                AppViewModel(
                                    app.info.id,
                                    any.apps,
                                    any.appGrants,
                                    llm,
                                    OneModel,
                                    fetch,
                                    any.networkLock,
                                )
                            },
                            any.assetReader,
                            onBack = {},
                            onChangeApp = {},
                            onFixErrors = {},
                        )
                    }
                }
            }
            composeTestRule.awaitInApp(scenario, app.info.id, "window.ready")
            test(scenario)
        }
    }

    @Test
    fun modelQuestion_isKeptThroughRotation_andCancelFailsTheCallWithNoModel() {
        withASavedModel {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                openTheApp(scenario)

                scenario.evaluateInApp(app.info.id, "ask()")
                composeTestRule.awaitText(QUESTION)

                composeTestRule.inLandscape(scenario) {
                    composeTestRule.onNodeWithText(QUESTION).assertIsDisplayed()
                    composeTestRule.onNodeWithText("Cancel").performClick()

                    assertEquals(
                        "\"failed: no-model\"",
                        composeTestRule.awaitInApp(scenario, app.info.id, "window.result"),
                    )
                }
            }
        }
    }

    // So a page never outlives the calls and questions it made, which only onClosed ends.
    @Test
    fun reload_byThePage_isBlocked_soItsQuestionStillHasAPage() {
        withASavedModel {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                openTheApp(scenario)
                scenario.evaluateInApp(app.info.id, "ask()")
                composeTestRule.awaitText(QUESTION)

                scenario.evaluateInApp(app.info.id, "window.before = true; location.reload()")
                Thread.sleep(SETTLE_MILLIS)

                assertEquals("true", scenario.evaluateInApp(app.info.id, "window.before"))
                composeTestRule.onNodeWithText(QUESTION).assertIsDisplayed()
            }
        }
    }

    // The default for a missing argument does not cover null, so the shell must.
    @Test
    fun llm_withNull_rejectsWithBadRequest() {
        runBlocking { any.apps.save(app) }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            openTheApp(scenario)

            scenario.evaluateInApp(app.info.id, "askWithNull()")

            assertEquals(
                "\"failed: bad-request\"",
                composeTestRule.awaitInApp(scenario, app.info.id, "window.result"),
            )
        }
    }

    private fun openTheApp(scenario: ActivityScenario<MainActivity>) {
        composeTestRule.tapAppInList(app.info.name)
        composeTestRule.awaitInApp(scenario, app.info.id, "window.ready")
    }

    /** Runs [test] with a model saved in Any's real settings, and none picked for the app. */
    private fun withASavedModel(test: () -> Unit) {
        val provider =
            Provider(
                ProviderId("bridge-test"),
                "Test",
                ProviderType.CLAUDE,
                "https://example.com/v1",
            )
        runBlocking {
            any.apps.save(app)
            any.llm.settings.saveProvider(provider)
            any.llm.settings.saveModel(MODEL.copy(providerId = provider.id))
        }
        try {
            test()
        } finally {
            runBlocking { any.llm.settings.deleteProvider(provider.id) }
        }
    }

    private companion object {
        val NO_LLM =
            object : LlmClient {
                override fun stream(request: LlmRequest): Flow<LlmEvent> = error("Not expected")
            }
        const val QUESTION = "Which model should Bridge use?"
        const val SETTLE_MILLIS = 2_000L
        const val WAIT_MILLIS = 10_000L

        val MODEL =
            SavedModel(
                SavedModelId("bridge-test-model"),
                ProviderId("p1"),
                "made-up-model",
                "Test model",
                Effort.MODEL_DEFAULT,
                SavedModel.DEFAULT_TOKEN_LIMIT,
            )
    }

    /** Settings with only [MODEL]. Nothing changes them. */
    private object OneModel : LlmSettings {
        override val snapshots: Flow<SettingsSnapshot> =
            flowOf(SettingsSnapshot(models = listOf(MODEL), defaultModelId = MODEL.id))

        override suspend fun saveProvider(provider: Provider) = error("Not used")

        override suspend fun deleteProvider(id: ProviderId) = error("Not used")

        override suspend fun saveModel(model: SavedModel) = error("Not used")

        override suspend fun deleteModel(id: SavedModelId) = error("Not used")

        override suspend fun chooseDefaultModel(id: SavedModelId) = error("Not used")
    }
}
