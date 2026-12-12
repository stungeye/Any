package com.stungeye.any.apps

import com.stungeye.any.testing.FakeGitHub
import com.stungeye.any.testing.TEST_REPO
import com.stungeye.any.testing.TEST_TOKEN
import java.io.IOException
import java.net.UnknownHostException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.SocketEffect
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubRepoTest {

    private val gitHub = FakeGitHub()
    private val repo = gitHub.repo

    init {
        gitHub.files["apps/tally/app.json"] = "{}"
    }

    @After fun close() = gitHub.close()

    @Test
    fun listFiles_givesThePathAndHashOfEachFileInTheFolder_atAnyDepth() = runTest {
        gitHub.files["README.md"] = "Hi"
        gitHub.files["apps/tools/timer/app.html"] = "<main></main>"
        gitHub.files["apps-old/tally/app.json"] = "{}"

        assertEquals(
            listOf(
                RepoFile(listOf("apps", "tally", "app.json"), gitHash("{}".toByteArray())),
                RepoFile(
                    listOf("apps", "tools", "timer", "app.html"),
                    gitHash("<main></main>".toByteArray()),
                ),
            ),
            repo.listFiles(TEST_REPO, token = null),
        )
    }

    @Test
    fun listFiles_ofTheTopFolder_givesEveryFile() = runTest {
        gitHub.files["README.md"] = "Hi"

        val files = repo.listFiles(TEST_REPO.copy(path = emptyList()), token = null)

        assertEquals(
            listOf(listOf("README.md"), listOf("apps", "tally", "app.json")),
            files.map { it.path },
        )
    }

    @Test
    fun readFile_givesTheBytesTheHashNames() = runTest {
        val text = "<main>é</main>"
        gitHub.files["apps/tally/app.html"] = text

        val bytes = repo.readFile(TEST_REPO, gitHash(text.toByteArray()), 100, token = null)

        assertArrayEquals(text.toByteArray(), bytes)
    }

    @Test
    fun readFile_overItsLimit_isNull_andAtItsLimit_isRead() = runTest {
        gitHub.files["apps/tally/app.html"] = "12345"
        val hash = gitHash("12345".toByteArray())

        assertNull(repo.readFile(TEST_REPO, hash, maxBytes = 4, token = null))
        assertEquals(5, repo.readFile(TEST_REPO, hash, maxBytes = 5, token = null)?.size)
    }

    @Test
    fun withAToken_sendsItWithEachRequest() = runTest {
        gitHub.token = TEST_TOKEN

        val file = repo.listFiles(TEST_REPO, GitHubToken(TEST_TOKEN)).single()
        repo.readFile(TEST_REPO, file.hash, 100, GitHubToken(TEST_TOKEN))

        assertEquals(
            listOf("Bearer $TEST_TOKEN", "Bearer $TEST_TOKEN"),
            gitHub.requests.map { it.headers["Authorization"] },
        )
    }

    @Test
    fun withNoToken_sendsNone() = runTest {
        repo.listFiles(TEST_REPO, token = null)

        assertNull(gitHub.requests.single().headers["Authorization"])
    }

    @Test
    fun aBadToken_isRefused() = runTest {
        gitHub.token = "another-made-up-token"

        assertStops(SyncProblem.TOKEN_REFUSED, GitHubToken(TEST_TOKEN))
    }

    // As for a fine-grained token with access to the repo, but not to its contents.
    @Test
    fun aTokenThatMayNotReadTheRepo_isRefused() = runTest {
        gitHub.change = { _, _ -> FakeGitHub.error(403, "Resource not accessible") }

        assertStops(SyncProblem.TOKEN_REFUSED, GitHubToken(TEST_TOKEN))
    }

    // GitHub also answers 403 when it has had too many requests. The token is fine.
    @Test
    fun tooManyRequests_isAGitHubError() = runTest {
        val headers = listOf("x-ratelimit-remaining" to "0", "Retry-After" to "60")
        headers.forEach { (name, value) ->
            gitHub.change = { _, _ ->
                FakeGitHub.error(403, "Rate limited").newBuilder().addHeader(name, value).build()
            }
            assertStops(SyncProblem.GITHUB_ERROR, GitHubToken(TEST_TOKEN))
        }
        gitHub.change = { _, _ -> FakeGitHub.error(403, "Rate limited") }
        assertStops(SyncProblem.GITHUB_ERROR, token = null)
    }

    @Test
    fun aRepoOrBranchThatIsNotThere_isNotFound() = runTest {
        assertStops(SyncProblem.NOT_FOUND, token = null, TEST_REPO.copy(repo = "other"))
        assertStops(SyncProblem.NOT_FOUND, token = null, TEST_REPO.copy(branch = "other"))
    }

    @Test
    fun anyOtherError_isAGitHubError() = runTest {
        listOf(400, 429, 500, 503).forEach { code ->
            gitHub.change = { _, _ -> FakeGitHub.error(code, "No") }
            assertStops(SyncProblem.GITHUB_ERROR)
        }
    }

    // GitHub's answer for a repo with nothing pushed to it yet.
    @Test
    fun anEmptyRepo_hasNoApps() = runTest {
        gitHub.change = { _, _ -> FakeGitHub.error(409, "Git Repository is empty.") }

        assertStops(SyncProblem.NO_APPS)
    }

    @Test
    fun aListThatCannotBeRead_isAGitHubError() = runTest {
        listOf("", "<html></html>", "{}", """{"tree":[{"path":1}]}""").forEach { body ->
            gitHub.change = { _, _ -> MockResponse.Builder().body(body).build() }
            assertStops(SyncProblem.GITHUB_ERROR, onlyList = true)
        }
    }

    // GitHub sends part of the list, so apps could seem to be gone from the repo.
    @Test
    fun aListThatIsCutShort_isTooManyFiles() = runTest {
        gitHub.truncated = true

        assertStops(SyncProblem.TOO_MANY_FILES, onlyList = true)
    }

    @Test
    fun whenGitHubCannotBeReached_isOffline() = runTest {
        gitHub.close()

        assertStops(SyncProblem.OFFLINE)
    }

    // OkHttp throws on these, with the value in its message. Any accepts them in Settings.
    @Test
    fun aTokenThatCannotGoInAHeader_isRefused_withNothingSent() = runTest {
        listOf("made-up-tökén", "made\u0000up", "made\nup", "made up", "").forEach {
            assertStops(SyncProblem.TOKEN_REFUSED, GitHubToken(it))
        }
        assertEquals(0, gitHub.requests.size)
    }

    @Test
    fun cancelling_stopsACallThatIsWaiting() = runBlocking {
        gitHub.change = { _, answer ->
            answer.newBuilder().headersDelay(8, TimeUnit.SECONDS).build()
        }
        val http = OkHttpClient()
        val repo = GitHubRepo(http, gitHub.server.url("/"))
        val listing = async(Dispatchers.Default) { repo.listFiles(TEST_REPO, token = null) }
        while (gitHub.requests.isEmpty()) delay(10)

        withTimeout(4.seconds) {
            listing.cancelAndJoin()
            while (http.dispatcher.runningCallsCount() > 0) delay(10)
        }
    }

    @Test
    fun anAnswerCutOffPartway_isOffline() = runTest {
        gitHub.change = { _, answer ->
            answer.newBuilder().onResponseBody(SocketEffect.ShutdownConnection).build()
        }

        assertStops(SyncProblem.OFFLINE, onlyList = true)
    }

    @Test
    fun everyAnswer_isClosed_evenOneOverItsLimit() = runBlocking {
        val http = OkHttpClient()
        val repo = GitHubRepo(http, gitHub.server.url("/"))
        gitHub.files["apps/tally/app.html"] = "x".repeat(1_000_000)
        val hash = gitHash("x".repeat(1_000_000).toByteArray())

        assertNull(repo.readFile(TEST_REPO, hash, maxBytes = 10, token = null))

        val pool = http.connectionPool
        withTimeout(4.seconds) {
            while (pool.connectionCount() != pool.idleConnectionCount()) delay(10)
        }
    }

    // Such as on Wi-Fi with no working DNS. Nothing can stop a lookup, so it must not be waited
    // for.
    @Test
    fun cancelling_doesNotWaitForANameLookup() = runBlocking {
        val lookingUp = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        val http =
            OkHttpClient.Builder()
                .dns {
                    lookingUp.complete(Unit)
                    release.await(8, TimeUnit.SECONDS)
                    throw UnknownHostException()
                }
                .build()
        val repo = GitHubRepo(http, "http://github.test/".toHttpUrl())
        val listing = async(Dispatchers.Default) { repo.listFiles(TEST_REPO, token = null) }
        lookingUp.await()

        withTimeout(4.seconds) { listing.cancelAndJoin() }
        release.countDown()
    }

    // Core rule: the token goes only to GitHub

    @Test
    fun aRedirect_isNotFollowed_soTheOtherServerGetsNothing() = runTest {
        MockWebServer().use { other ->
            other.start()
            listOf(301, 302, 303, 307, 308).forEach { code ->
                listOf(other.url("/steal"), gitHub.server.url("/moved")).forEach { target ->
                    gitHub.change = { _, _ ->
                        MockResponse.Builder().code(code).addHeader("Location", target).build()
                    }
                    assertStops(SyncProblem.NOT_FOUND, GitHubToken(TEST_TOKEN))
                }
            }
            assertEquals(0, other.requestCount)
            assertTrue(gitHub.requests.none { it.target == "/moved" })
        }
    }

    // So no app file or message can hold it, whatever answers.
    @Test
    fun anAnswerThatHoldsTheToken_isRefused() = runTest {
        gitHub.token = TEST_TOKEN
        gitHub.files["apps/$TEST_TOKEN/app.json"] = "Your token is $TEST_TOKEN"
        gitHub.change = { request, answer ->
            if ("/blobs/" !in request.target) answer
            else MockResponse.Builder().body("Your token is $TEST_TOKEN").build()
        }

        assertStops(SyncProblem.GITHUB_ERROR, GitHubToken(TEST_TOKEN))
    }

    // Stopped before it connects, so this sends nothing.
    @Test
    fun theTokenGoesToGitHubsApi_overHttps() = runTest {
        val requests = mutableListOf<Request>()
        val http =
            OkHttpClient.Builder()
                .addInterceptor { chain ->
                    requests += chain.request()
                    throw IOException("Not sent")
                }
                .build()

        runCatching { GitHubRepo(http).listFiles(TEST_REPO, GitHubToken(TEST_TOKEN)) }
        runCatching { GitHubRepo(http).readFile(TEST_REPO, "a1", 9, GitHubToken(TEST_TOKEN)) }

        assertEquals(
            listOf("https://api.github.com/", "https://api.github.com/"),
            requests.map { it.url.resolve("/").toString() },
        )
        assertTrue(requests.all { it.header("Authorization") == "Bearer $TEST_TOKEN" })
    }

    /**
     * Both calls stop with [problem], or [onlyList] does, and the error does not hold the token.
     */
    private suspend fun assertStops(
        problem: SyncProblem,
        token: GitHubToken? = null,
        folder: GitHubFolder = TEST_REPO,
        onlyList: Boolean = false,
    ) {
        val calls =
            listOf<suspend () -> Any?>(
                { repo.listFiles(folder, token) },
                { repo.readFile(folder, "a1b2", 100, token) },
            )
        calls.take(if (onlyList) 1 else 2).forEach { call ->
            val thrown = runCatching { call() }.exceptionOrNull()
            assertEquals("$thrown", problem, (thrown as? SyncFailure)?.problem)
            assertTrue(TEST_TOKEN !in thrown.toString() && thrown?.cause == null)
        }
    }
}
