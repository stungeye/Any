package com.stungeye.any.apps

import com.stungeye.any.testing.FakeAppStore
import com.stungeye.any.testing.testApp
import java.io.IOException
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppImporterTest {

    private val server = MockWebServer().apply { start() }
    private val store = FakeAppStore()

    /** What the fake GitHub serves, by path. Anything else is a 404. */
    private val files = mutableMapOf<String, MockResponse>()

    private var now = NOW

    private val importer =
        AppImporter(AppInstaller(store) { now }, OkHttpClient(), rawBase = server.url("/"))

    init {
        server.dispatcher =
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest) =
                    files[request.url.encodedPath] ?: MockResponse.Builder().code(404).build()
            }
        serve(JSON_PATH, """{ "formatVersion": 1, "name": "Tally", "description": "Counts" }""")
        serve(HTML_PATH, "<main><button>0</button></main>")
    }

    @After
    fun stopServer() {
        server.close()
    }

    @Test
    fun import_aNewFolder_savesTheApp_withAnyFields() = runTest {
        val result = importer.import(URL)

        val app = store.apps.values.single()
        assertEquals(ImportResult.Imported(app.info, isUpdate = false), result)
        assertEquals("Tally", app.info.name)
        assertEquals("Counts", app.info.description)
        assertEquals(1, app.info.formatVersion)
        assertEquals("<main><button>0</button></main>", app.html)
        assertEquals(URL, app.info.sourceUrl)
        assertEquals(NOW, app.info.created)
        assertEquals(NOW, app.info.updated)
        assertEquals(SHELL_VERSION, app.info.shellVersion)
    }

    // IDs come only from AppId.random(), so an app can never choose to share another's origin.
    @Test
    fun import_ignoresAnIdOrOtherFieldsInAppJson() = runTest {
        store.save(testApp(id = "a1", name = "Other"))
        serve(JSON_PATH, """{ "formatVersion": 1, "name": "Tally", "id": "a1", "extra": 2 }""")

        importer.import(URL)

        assertEquals(2, store.apps.size)
        assertEquals("Other", store.apps.getValue(AppId("a1")).info.name)
    }

    @Test
    fun import_anAppJsonWithOnlyAName_hasNoDescription() = runTest {
        serve(JSON_PATH, """{ "name": "Tally" }""")

        importer.import(URL)

        assertEquals("", store.apps.values.single().info.description)
        assertEquals(1, store.apps.values.single().info.formatVersion)
    }

    @Test
    fun import_theSameUrlAgain_updatesThatApp_andKeepsItsIdAndCreatedDate() = runTest {
        importer.import(URL)
        val first = store.apps.values.single().info
        serve(JSON_PATH, """{ "formatVersion": 1, "name": "Tally 2", "description": "More" }""")
        serve(HTML_PATH, "<main>new</main>")
        now = LATER

        val result = importer.import(URL)

        val app = store.apps.values.single()
        assertEquals(ImportResult.Imported(app.info, isUpdate = true), result)
        assertEquals(first.id, app.info.id)
        assertEquals(NOW, app.info.created)
        assertEquals(LATER, app.info.updated)
        assertEquals("Tally 2", app.info.name)
        assertEquals("More", app.info.description)
        assertEquals("<main>new</main>", app.html)
    }

    // The counts were for the last make or change, which the import has replaced.
    @Test
    fun import_theSameUrlAgain_clearsTheTokenCounts() = runTest {
        importer.import(URL)
        val app = store.apps.values.single()
        store.save(app.copy(info = app.info.copy(tokens = TokenCounts(input = 100, output = 20))))

        importer.import(URL)

        assertNull(store.apps.values.single().info.tokens)
    }

    @Test
    fun import_ignoresTokenCountsInAppJson() = runTest {
        serve(JSON_PATH, """{ "name": "Tally", "tokens": { "input": 100, "output": 20 } }""")

        importer.import(URL)

        assertNull(store.apps.values.single().info.tokens)
    }

    @Test
    fun import_theSameFolderWrittenAnotherWay_updatesThatApp() = runTest {
        importer.import(URL)

        importer.import("github.com/owner/repo/tree/main/tally/")

        assertEquals(1, store.apps.size)
    }

    @Test
    fun import_anotherFolderWithTheSameName_makesANewApp() = runTest {
        importer.import(URL)
        serve("/owner/repo/main/copy/app.json", """{ "name": "Tally" }""")
        serve("/owner/repo/main/copy/app.html", "<main></main>")

        importer.import("https://github.com/owner/repo/tree/main/copy")

        assertEquals(2, store.apps.size)
        assertEquals(listOf("Tally", "Tally"), store.apps.values.map { it.info.name })
    }

    @Test
    fun import_aUrlThatIsNotAGitHubFolder_failsWithoutARequest() = runTest {
        assertFailed(ImportProblem.NOT_A_GITHUB_FOLDER, importer.import("https://example.com/a"))
        assertEquals(0, server.requestCount)
    }

    // raw.githubusercontent.com answers 404 for a private repo too.
    @Test
    fun import_aFolderWithNoAppJson_isNotFound() = runTest {
        files.remove(JSON_PATH)

        assertFailed(ImportProblem.NOT_FOUND, importer.import(URL))
    }

    @Test
    fun import_aFolderWithNoAppHtml_isNotFound() = runTest {
        files.remove(HTML_PATH)

        assertFailed(ImportProblem.NOT_FOUND, importer.import(URL))
    }

    @Test
    fun import_whenGitHubAnswersWithAnotherError_failsAsGitHubError() = runTest {
        files[JSON_PATH] = MockResponse.Builder().code(429).build()

        assertFailed(ImportProblem.GITHUB_ERROR, importer.import(URL))
    }

    @Test
    fun import_whenGitHubCannotBeReached_failsAsOffline() = runTest {
        server.close()

        assertFailed(ImportProblem.OFFLINE, importer.import(URL))
    }

    @Test
    fun import_anAppHtmlOverOneMegabyte_isTooBig() = runTest {
        serve(HTML_PATH, "a".repeat(MAX_HTML_BYTES + 1))

        assertFailed(ImportProblem.HTML_TOO_BIG, importer.import(URL))
    }

    @Test
    fun import_anAppHtmlOfExactlyOneMegabyte_isSaved() = runTest {
        serve(HTML_PATH, "a".repeat(MAX_HTML_BYTES))

        assertEquals(true, importer.import(URL) is ImportResult.Imported)
    }

    @Test
    fun import_aFolderWithSpecMd_savesItWithTheApp() = runTest {
        serve(SPEC_PATH, "# Tally\n\nCounts things.")

        importer.import(URL)

        assertEquals("# Tally\n\nCounts things.", store.apps.values.single().spec)
    }

    @Test
    fun import_aFolderWithNoSpecMd_savesTheAppWithNoSpec() = runTest {
        val result = importer.import(URL)

        assertEquals(true, result is ImportResult.Imported)
        assertEquals(null, store.apps.values.single().spec)
    }

    @Test
    fun import_aSpecMdOver100Kb_isTooBig() = runTest {
        serve(SPEC_PATH, "a".repeat(MAX_SPEC_BYTES + 1))

        assertFailed(ImportProblem.SPEC_TOO_BIG, importer.import(URL))
    }

    @Test
    fun import_aSpecMdOfExactly100Kb_isSaved() = runTest {
        serve(SPEC_PATH, "a".repeat(MAX_SPEC_BYTES))

        assertEquals(true, importer.import(URL) is ImportResult.Imported)
    }

    // Windows tools add one to UTF-8 files, such as PowerShell 5.1's `Out-File -Encoding utf8`.
    @Test
    fun import_filesThatStartWithAByteOrderMark_import_withoutTheMark() = runTest {
        serve(JSON_PATH, "\uFEFF{ \"name\": \"Tally\" }")
        serve(HTML_PATH, "\uFEFF<main></main>")

        val result = importer.import(URL)

        assertEquals(true, result is ImportResult.Imported)
        assertEquals("<main></main>", store.apps.values.single().html)
    }

    @Test
    fun import_anAppJsonThatDoesNotParse_isABadManifest() = runTest {
        serve(JSON_PATH, """{ "name": "Tally", """)

        assertFailed(ImportProblem.BAD_MANIFEST, importer.import(URL))
    }

    @Test
    fun import_anAppJsonWithNoName_isABadManifest() = runTest {
        serve(JSON_PATH, """{ "formatVersion": 1, "description": "Counts" }""")

        assertFailed(ImportProblem.BAD_MANIFEST, importer.import(URL))
    }

    @Test
    fun import_anAppJsonWithABlankName_isABadManifest() = runTest {
        serve(JSON_PATH, """{ "name": "  " }""")

        assertFailed(ImportProblem.BAD_MANIFEST, importer.import(URL))
    }

    @Test
    fun import_anAppHtmlWithADoctype_isAWholePage() = runTest {
        serve(HTML_PATH, "<!DOCTYPE html>\n<main></main>")

        assertFailed(ImportProblem.WHOLE_PAGE, importer.import(URL))
    }

    @Test
    fun import_anAppHtmlWithAnHtmlTag_isAWholePage() = runTest {
        serve(HTML_PATH, "<HTML lang=\"en\"><body><main></main></body></HTML>")

        assertFailed(ImportProblem.WHOLE_PAGE, importer.import(URL))
    }

    @Test
    fun import_aFragmentThatSetsInnerHtml_isNotAWholePage() = runTest {
        serve(HTML_PATH, "<main></main><script>main.innerHTML = '<p>Hi</p>';</script>")

        assertEquals(true, importer.import(URL) is ImportResult.Imported)
    }

    @Test
    fun import_whenTheAppCannotBeSaved_failsAsNotSaved() = runTest {
        store.saveFailure = IOException("disk full")

        assertEquals(ImportResult.Failed(ImportProblem.NOT_SAVED), importer.import(URL))
    }

    @Test
    fun import_thatFails_keepsTheAppItWouldHaveUpdated() = runTest {
        importer.import(URL)
        val before = store.apps.values.single()
        serve(HTML_PATH, "<!doctype html>")

        importer.import(URL)

        assertEquals(before, store.apps.values.single())
    }

    // The hashes git gives the files, from `git hash-object`, so Sync can compare them with
    // GitHub's.
    @Test
    fun import_recordsTheGitHashOfEachFile_asGitHubHoldsIt() = runTest {
        serve(JSON_PATH, """{ "name": "Tally" }""")
        serve(HTML_PATH, "\uFEFF<main></main>")
        serve(SPEC_PATH, "# Tally")

        importer.import(URL)

        assertEquals(
            mapOf(
                "app.json" to "f7dd7bf1c3e83e9ac3f7c83d9a9a644cac402ad0",
                "app.html" to "9442e41d9e22bafa1dc2257eb94f102427440364",
                "spec.md" to "efe3a49c99d461159b310145c2c5c3130e8b7f31",
            ),
            store.apps.values.single().info.sourceHashes,
        )
    }

    @Test
    fun import_aFolderWithNoSpecMd_recordsNoHashForIt() = runTest {
        importer.import(URL)

        assertEquals(
            setOf("app.json", "app.html"),
            store.apps.values.single().info.sourceHashes?.keys,
        )
    }

    // The app is what the repo holds again, so Sync may update it.
    @Test
    fun import_ofAnAppChangedOnThePhone_clearsTheMark() = runTest {
        importer.import(URL)
        val app = store.apps.values.single()
        store.save(app.copy(info = app.info.copy(changedOnPhone = true)))

        importer.import(URL)

        assertEquals(false, store.apps.values.single().info.changedOnPhone)
    }

    @Test
    fun import_ignoresHashesAndTheMarkInAppJson() = runTest {
        serve(
            JSON_PATH,
            """{ "name": "Tally", "changedOnPhone": true, "sourceHashes": { "app.json": "x" } }""",
        )

        importer.import(URL)

        val info = store.apps.values.single().info
        assertEquals(false, info.changedOnPhone)
        assertEquals(40, info.sourceHashes?.get("app.json")?.length)
    }

    @Test
    fun import_sendsNoToken() = runTest {
        importer.import(URL)

        repeat(server.requestCount) {
            assertNull(server.takeRequest().headers["Authorization"])
        }
        assertEquals(3, server.requestCount)
    }

    private fun serve(path: String, body: String) {
        files[path] = MockResponse.Builder().body(body).build()
    }

    private fun assertFailed(problem: ImportProblem, result: ImportResult) {
        assertEquals(ImportResult.Failed(problem), result)
        assertEquals(emptyList<AppId>(), store.apps.keys.toList())
    }

    private companion object {
        const val URL = "https://github.com/owner/repo/tree/main/tally"
        const val JSON_PATH = "/owner/repo/main/tally/app.json"
        const val HTML_PATH = "/owner/repo/main/tally/app.html"
        const val SPEC_PATH = "/owner/repo/main/tally/spec.md"
        val NOW = Instant.parse("2026-12-03T10:00:00Z")
        val LATER = Instant.parse("2026-12-04T10:00:00Z")
    }
}
