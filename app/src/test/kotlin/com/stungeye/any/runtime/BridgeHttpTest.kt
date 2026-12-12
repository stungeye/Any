package com.stungeye.any.runtime

import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlin.time.Duration
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.Dns
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class BridgeHttpTest {
    private val server =
        MockWebServer().apply {
            useHttps(TestTls.server.sslSocketFactory())
            start()
        }

    /** Trusts the test server, and lets calls reach it on loopback. */
    private val http = bridgeHttp()

    private fun bridgeHttp(
        addressAllowed: (InetAddress) -> Boolean = { true },
        homeAddressAllowed: (InetAddress) -> Boolean = { true },
        dns: Dns = Dns.SYSTEM,
        callTimeout: Duration = 30.seconds,
    ) =
        BridgeHttp(
            addressAllowed = addressAllowed,
            homeAddressAllowed = homeAddressAllowed,
            dns = dns,
            callTimeout = callTimeout,
            trustManager = TestTls.client.trustManager,
        )

    @After
    fun closeServer() {
        server.close()
    }

    @Test
    fun fetch_sendsTheMethodHeadersAndBody() {
        server.enqueue(MockResponse.Builder().body("ok").build())

        fetch(
            FetchRequest(
                url = url("/things"),
                method = "POST",
                headers = mapOf("Content-Type" to "application/json", "X-Mine" to "1"),
                body = """{"a":1}""",
            )
        )

        val request = takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/things", request.target)
        assertEquals("application/json", request.headers["Content-Type"])
        assertEquals("1", request.headers["X-Mine"])
        assertEquals("""{"a":1}""", request.body?.utf8())
    }

    @Test
    fun fetch_givesBackTheStatusHeadersAndText() {
        server.enqueue(
            MockResponse.Builder()
                .code(201)
                .addHeader("X-Many", "a")
                .addHeader("X-Many", "b")
                .body("héllo")
                .build()
        )

        val result = fetch(get(url("/")))

        result as FetchResult.Done
        assertEquals(201, result.status)
        assertEquals("a, b", result.headers["x-many"])
        assertEquals("héllo", result.text)
    }

    @Test
    fun fetch_lowerCaseMethod_isSentInUpperCase() {
        server.enqueue(MockResponse.Builder().build())

        fetch(get(url("/")).copy(method = "delete"))

        assertEquals("DELETE", takeRequest().method)
    }

    @Test
    fun fetch_badCalls_failWithBadRequestBeforeAnyConnection() {
        val bad =
            listOf(
                get(server.url("/").newBuilder().scheme("http").build().toString()),
                get("not a url"),
                get("ftp://example.com/"),
                get(url("/")).copy(method = "TRACE"),
                get(url("/")).copy(method = "CONNECT"),
                get(url("/")).copy(headers = mapOf("Cookie" to "a=1")),
                get(url("/")).copy(headers = mapOf("cookie" to "a=1")),
                get(url("/")).copy(headers = mapOf("Host" to "example.com")),
                *listOf(
                        "Content-Length",
                        "transfer-encoding",
                        "Connection",
                        "Keep-Alive",
                        "Upgrade",
                        "TE",
                        "Expect",
                        "Proxy-Authorization",
                        "Proxy-Connection",
                        "Accept-Encoding",
                    )
                    .map { get(url("/")).copy(headers = mapOf(it to "1")) }
                    .toTypedArray(),
                get(url("/")).copy(headers = mapOf("Bad Name" to "1")),
                get(url("/")).copy(headers = mapOf("X-Line" to "a\nb")),
                get(url("/")).copy(body = "a body on a GET"),
                get(url("/")).copy(method = "HEAD", body = "a body on a HEAD"),
            )

        for (request in bad) {
            val result = fetch(request)
            assertEquals(
                request.toString(),
                BridgeError.BAD_REQUEST,
                (result as? FetchResult.Failed)?.error,
            )
        }
        assertEquals(0, server.requestCount)
    }

    @Test
    fun fetch_postWithNoBody_sendsAnEmptyBody() {
        server.enqueue(MockResponse.Builder().build())

        val result = fetch(get(url("/")).copy(method = "POST"))

        assertTrue(result is FetchResult.Done)
        assertEquals(0L, takeRequest().bodySize)
    }

    @Test
    fun fetch_setCookie_neverReachesThePageAndIsNeverSent() {
        server.enqueue(MockResponse.Builder().addHeader("Set-Cookie", "a=1; Path=/").build())
        server.enqueue(MockResponse.Builder().build())

        val first = fetch(get(url("/")))
        fetch(get(url("/")))

        assertEquals(null, (first as FetchResult.Done).headers["set-cookie"])
        takeRequest()
        assertEquals(null, takeRequest().headers["Cookie"])
    }

    // Core rule: apps never see the shared repo's token, so they cannot use it either.
    @Test
    fun fetch_toGitHubsApi_sendsOnlyTheAuthorizationTheAppSet() {
        val toThisServer = bridgeHttp(dns = { listOf(InetAddress.getLoopbackAddress()) })
        val url = server.url("/user").newBuilder().host("api.github.com").build().toString()
        repeat(2) { server.enqueue(MockResponse()) }

        fetch(get(url), toThisServer)
        fetch(get(url).copy(headers = mapOf("Authorization" to "Bearer mine")), toThisServer)

        assertEquals(null, takeRequest().headers["Authorization"])
        assertEquals("Bearer mine", takeRequest().headers["Authorization"])
    }

    @Test
    fun fetch_redirect_comesBackAsIsAndIsNotFollowed() {
        server.enqueue(
            MockResponse.Builder().code(302).addHeader("Location", url("/elsewhere")).build()
        )

        val result = fetch(get(url("/")))

        result as FetchResult.Done
        assertEquals(302, result.status)
        assertEquals(url("/elsewhere"), result.headers["location"])
        assertEquals(1, server.requestCount)
    }

    @Test
    fun fetch_unavailableWithRetryAfterZero_isNotSentAgain() {
        server.enqueue(MockResponse.Builder().code(503).addHeader("Retry-After", "0").build())
        server.enqueue(MockResponse.Builder().build())

        val result = fetch(get(url("/")))

        assertEquals(503, (result as FetchResult.Done).status)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun fetch_bodyOverOneMegabyte_isTooBigBeforeAnyConnection() {
        val result = fetch(get(url("/")).copy(method = "POST", body = "é".repeat(512 * 1024 + 1)))

        assertEquals(BridgeError.TOO_BIG, (result as FetchResult.Failed).error)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun fetch_bodyOfOneMegabyte_isSent() {
        server.enqueue(MockResponse.Builder().build())

        val result = fetch(get(url("/")).copy(method = "POST", body = "a".repeat(1024 * 1024)))

        assertTrue(result is FetchResult.Done)
    }

    @Test
    fun fetch_replyOverFiveMegabytes_isTooBig() {
        server.enqueue(MockResponse.Builder().body("a".repeat(5 * 1024 * 1024 + 1)).build())

        val result = fetch(get(url("/")))

        assertEquals(BridgeError.TOO_BIG, (result as FetchResult.Failed).error)
    }

    @Test
    fun fetch_replyOfFiveMegabytes_comesBack() {
        server.enqueue(MockResponse.Builder().body("a".repeat(5 * 1024 * 1024)).build())

        val result = fetch(get(url("/")))

        assertEquals(5 * 1024 * 1024, (result as FetchResult.Done).text.length)
    }

    @Test
    fun fetch_slowReply_isTimeout() {
        server.enqueue(MockResponse.Builder().headersDelay(5, TimeUnit.SECONDS).build())

        val result = fetch(get(url("/")), with = bridgeHttp(callTimeout = 1.seconds))

        assertEquals(BridgeError.TIMEOUT, (result as FetchResult.Failed).error)
    }

    @Test
    fun fetch_slowBody_isTimeout() {
        server.enqueue(MockResponse.Builder().body("late").bodyDelay(5, TimeUnit.SECONDS).build())

        val result = fetch(get(url("/")), with = bridgeHttp(callTimeout = 1.seconds))

        assertEquals(BridgeError.TIMEOUT, (result as FetchResult.Failed).error)
    }

    @Test
    fun fetch_slowLookup_isTimeoutOnTime() {
        val slow = Dns {
            Thread.sleep(5_000)
            Dns.SYSTEM.lookup(it)
        }
        val started = System.nanoTime()

        val result = fetch(get(url("/")), with = bridgeHttp(dns = slow, callTimeout = 1.seconds))

        assertEquals(BridgeError.TIMEOUT, (result as FetchResult.Failed).error)
        assertTrue((System.nanoTime() - started).nanoseconds < 3.seconds)
    }

    @Test
    fun fetch_hostThatDoesNotResolve_isOffline() {
        val noRoute = Dns { throw UnknownHostException("no route to $it") }

        val result = fetch(get(url("/")), with = bridgeHttp(dns = noRoute))

        assertEquals(BridgeError.OFFLINE, (result as FetchResult.Failed).error)
    }

    @Test
    fun fetch_certificateThePhoneDoesNotTrust_fails() {
        val phoneTrust =
            BridgeHttp(addressAllowed = { true }) // The default trust: the phone's, or the JDK's.

        val result = fetch(get(url("/")), with = phoneTrust)

        assertEquals(BridgeError.FAILED, (result as FetchResult.Failed).error)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun fetch_hostResolvingToLoopback_isPrivateAddressWithNoConnection() {
        val result = fetch(get(url("/")), with = publicOnlyHttp())

        assertEquals(BridgeError.PRIVATE_ADDRESS, (result as FetchResult.Failed).error)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun fetch_loopbackAddressInTheUrl_isPrivateAddressWithNoConnection() {
        for (host in listOf("127.0.0.1", "[::1]")) {
            val url = "https://$host:${server.port}/"

            val result = fetch(get(url), with = publicOnlyHttp())

            assertEquals(host, BridgeError.PRIVATE_ADDRESS, (result as FetchResult.Failed).error)
        }
        assertEquals(0, server.requestCount)
    }

    @Test
    fun fetch_hostResolvingToAPrivateAddress_isPrivateAddress() {
        val toPrivate = Dns { listOf(InetAddress.getByName("192.168.1.230")) }

        val result = fetch(get(url("/")), with = publicOnlyHttp(dns = toPrivate))

        assertEquals(BridgeError.PRIVATE_ADDRESS, (result as FetchResult.Failed).error)
    }

    @Test
    fun fetch_hostResolvingToAPrivateThenAPublicAddress_neverConnectsToThePrivateOne() {
        val tried = mutableListOf<InetAddress>()
        val http =
            bridgeHttp(
                addressAllowed = {
                    tried += it
                    !it.isSiteLocalAddress
                },
                dns = {
                    listOf(InetAddress.getByName("10.0.0.1"), InetAddress.getLoopbackAddress())
                },
            )
        server.enqueue(MockResponse.Builder().build())

        val result = fetch(get(url("/")), with = http)

        assertTrue(result is FetchResult.Done)
        assertEquals(listOf("10.0.0.1", "127.0.0.1"), tried.map { it.hostAddress })
    }

    /** Trusts the test server, with the real address rule. */
    private fun publicOnlyHttp(dns: Dns = Dns.SYSTEM) =
        bridgeHttp(addressAllowed = ::isPublicAddress, dns = dns)

    @Test
    fun fetch_toAHostOnTheHomeNetwork_isCheckedByTheHomeRule() {
        val tried = mutableListOf<InetAddress>()
        val http =
            bridgeHttp(
                addressAllowed = { false },
                homeAddressAllowed = {
                    tried += it
                    true
                },
            )
        server.enqueue(MockResponse.Builder().build())

        val result = fetch(get(url("/")), with = http, homeNetwork = true)

        assertTrue(result is FetchResult.Done)
        assertTrue(tried.isNotEmpty())
    }

    @Test
    fun fetch_toAHostOnTheHomeNetwork_resolvingToLoopback_isPrivateAddressWithNoConnection() {
        val http =
            bridgeHttp(addressAllowed = ::isPublicAddress, homeAddressAllowed = ::isNotThisDevice)
        val urls =
            listOf(url("/"), "https://127.0.0.1:${server.port}/", "https://[::1]:${server.port}/")

        for (url in urls) {
            val result = fetch(get(url), with = http, homeNetwork = true)

            assertEquals(url, BridgeError.PRIVATE_ADDRESS, (result as FetchResult.Failed).error)
        }
        assertEquals(0, server.requestCount)
    }

    @Test
    fun fetch_toAHostOnTheHomeNetwork_atThisDevicesOwnAddress_isPrivateAddressWithNoConnection() {
        val own = ownAddress()
        assumeTrue("This machine has no address but loopback.", own != null)
        val ownServer =
            MockWebServer().apply {
                useHttps(TestTls.server.sslSocketFactory())
                start(own!!, 0)
            }
        ownServer.use {
            val http =
                bridgeHttp(
                    addressAllowed = ::isPublicAddress,
                    homeAddressAllowed = ::isNotThisDevice,
                )

            val result =
                fetch(
                    get("https://${own!!.hostAddress}:${it.port}/"),
                    with = http,
                    homeNetwork = true,
                )

            assertEquals(BridgeError.PRIVATE_ADDRESS, (result as FetchResult.Failed).error)
            assertEquals(0, it.requestCount)
        }
    }

    @Test
    fun fetch_connectionMadeForAHostOnTheHomeNetwork_isNeverReusedForOneThatIsNot() {
        val http = bridgeHttp(addressAllowed = { false }, homeAddressAllowed = { true })
        server.enqueue(MockResponse.Builder().build())
        server.enqueue(MockResponse.Builder().build())

        val marked = fetch(get(url("/")), with = http, homeNetwork = true)
        val unmarked = fetch(get(url("/")), with = http)

        assertTrue(marked is FetchResult.Done)
        assertEquals(BridgeError.PRIVATE_ADDRESS, (unmarked as FetchResult.Failed).error)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun fetch_unavailableWithRetryAfterSeconds_keepsIt() {
        server.enqueue(MockResponse.Builder().code(503).addHeader("Retry-After", "5").build())

        val result = fetch(get(url("/")))

        assertEquals("5", (result as FetchResult.Done).headers["retry-after"])
    }

    @Test
    fun fetch_unavailableWithRetryAfterTooBigForOkHttp_comesBack() {
        server.enqueue(
            MockResponse.Builder().code(503).addHeader("Retry-After", "99999999999").build()
        )

        val result = fetch(get(url("/")))

        assertEquals(503, (result as FetchResult.Done).status)
        assertEquals(1, server.requestCount)
    }

    private fun get(url: String) = FetchRequest(url, "GET", emptyMap(), null)

    private fun url(path: String) = server.url(path).toString()

    private fun fetch(
        request: FetchRequest,
        with: BridgeHttp = http,
        homeNetwork: Boolean = false,
    ): FetchResult = runBlocking { withTimeout(20.seconds) { with.fetch(request, homeNetwork) } }

    private fun takeRequest(): RecordedRequest =
        checkNotNull(server.takeRequest(5, TimeUnit.SECONDS)) { "The server got no request." }
}

/** HTTPS for a server on this machine. */
private object TestTls {
    private val localhost =
        HeldCertificate.Builder()
            .addSubjectAlternativeName("localhost")
            .addSubjectAlternativeName("api.github.com")
            .build()
    val server: HandshakeCertificates =
        HandshakeCertificates.Builder().heldCertificate(localhost).build()
    val client: HandshakeCertificates =
        HandshakeCertificates.Builder().addTrustedCertificate(localhost.certificate).build()
}
