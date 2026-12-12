package com.stungeye.any.apps

import com.stungeye.any.testing.FakeGitHub
import com.stungeye.any.testing.FakeSecrets
import com.stungeye.any.testing.TEST_REPO
import com.stungeye.any.testing.TEST_TOKEN
import java.io.File
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Core rule: apps never see the shared repo's token. GitHub here sends the token back in every
 * answer. Nothing a sync says or saves holds it.
 */
class SyncTokenLeakTest {

    @get:Rule val temp = TemporaryFolder()

    private val gitHub = FakeGitHub()
    private val store by lazy { FileAppStore(File(temp.root, "apps")) }
    private val sharedRepo by lazy {
        FileSharedRepo(File(temp.root, "shared-repo.txt"), FakeSecrets())
    }
    private val sync by lazy { AppSync(sharedRepo, gitHub.repo, store, AppInstaller(store)) }

    @Before
    fun setUp() = runBlocking {
        gitHub.token = TEST_TOKEN
        gitHub.files["apps/tally/app.json"] = """{ "name": "Tally" }"""
        gitHub.files["apps/tally/app.html"] = "<main></main>"
        sharedRepo.saveFolder(TEST_REPO)
        sharedRepo.saveToken(GitHubToken(TEST_TOKEN))
    }

    @After fun close() = gitHub.close()

    @Test
    fun aTokenEchoedInEveryHeader_isNeitherSaidNorSaved() {
        gitHub.change = { request, answer ->
            answer.newBuilder().addHeader("X-Echo", request.token()).build()
        }

        assertEquals(SyncResult(installed = listOf("Tally")), syncWithNoLeak())
        assertTrue("Nothing was saved.", File(temp.root, "apps").walk().any { it.isFile })
    }

    @Test
    fun aTokenEchoedInTheListOfFiles_isNeitherSaidNorSaved() {
        gitHub.change = { request, answer ->
            if ("/trees/" in request.target) listEchoing(request.token()) else answer
        }

        assertEquals(SyncResult(stopped = SyncProblem.GITHUB_ERROR), syncWithNoLeak())
    }

    @Test
    fun aTokenEchoedInAFile_isNeitherSaidNorSaved() {
        mapOf("app.json" to """{ "name": "%s" }""", "app.html" to "<main>%s</main>").forEach {
            (name, text) ->
            val hash = gitHash(gitHub.files.getValue("apps/tally/$name").toByteArray())
            gitHub.change = { request, answer ->
                if (request.target.endsWith(hash)) body(text.format(request.token())) else answer
            }

            assertEquals(SyncResult(stopped = SyncProblem.GITHUB_ERROR), syncWithNoLeak())
        }
    }

    @Test
    fun aTokenEchoedInAnError_isNotSaid() {
        listOf(400, 401, 403, 404, 500).forEach { code ->
            gitHub.change = { request, _ -> FakeGitHub.error(code, "Bad: ${request.token()}") }

            assertTrue(syncWithNoLeak().stopped != null)
        }
    }

    private fun syncWithNoLeak(): SyncResult = runBlocking {
        val result = sync.sync()
        assertTrue(
            "GitHub did not get the token.",
            gitHub.requests.isNotEmpty() && gitHub.requests.all { it.token() == TEST_TOKEN },
        )
        assertFalse("$result", TEST_TOKEN in "$result")
        val holdingIt = temp.root.walk().filter { it.isFile && TEST_TOKEN in it.readText() }
        assertEquals(emptyList<File>(), holdingIt.toList())
        result
    }

    /** One app, in a folder named after the token. */
    private fun listEchoing(token: String) =
        body(
            """{"tree":[{"path":"apps/$token/app.json","type":"blob","sha":"a1"},""" +
                """{"path":"apps/$token/app.html","type":"blob","sha":"a2"}]}"""
        )

    private fun body(text: String) = MockResponse.Builder().body(text).build()

    private fun RecordedRequest.token() = headers["Authorization"].orEmpty().removePrefix("Bearer ")
}
