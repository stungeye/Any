package com.stungeye.any.apps

import com.stungeye.any.testing.FakeAppStore
import com.stungeye.any.testing.FakeGitHub
import com.stungeye.any.testing.FakeSharedRepo
import com.stungeye.any.testing.TEST_REPO
import com.stungeye.any.testing.TEST_REPO_URL
import com.stungeye.any.testing.TEST_TOKEN
import com.stungeye.any.testing.testApp
import com.stungeye.llm.SavedModelId
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSyncTest {

    private val gitHub = FakeGitHub()
    private val store = FakeAppStore()
    private val sharedRepo = FakeSharedRepo().apply { folder = TEST_REPO }
    private var now = Instant.parse("2026-12-12T10:00:00Z")
    private val sync = AppSync(sharedRepo, gitHub.repo, store, AppInstaller(store) { now })

    init {
        pushApp("tally", "Tally")
    }

    @After fun close() = gitHub.close()

    @Test
    fun withNoSharedRepo_saysSo_andAsksGitHubNothing() = runTest {
        sharedRepo.folder = null

        assertEquals(SyncResult(stopped = SyncProblem.NO_REPO), sync.sync())
        assertEquals(0, gitHub.requests.size)
    }

    @Test
    fun aNewApp_isInstalled_asImportWould() = runTest {
        gitHub.files["apps/tally/spec.md"] = "# Tally"

        assertEquals(SyncResult(installed = listOf("Tally")), sync.sync())

        val app = store.apps.values.single()
        assertEquals("Tally", app.info.name)
        assertEquals("<main>Tally</main>", app.html)
        assertEquals("# Tally", app.spec)
        assertEquals("$TEST_REPO_URL/tally", app.info.sourceUrl)
        assertEquals(setOf("app.json", "app.html", "spec.md"), app.info.sourceHashes?.keys)
        assertEquals(false, app.info.changedOnPhone)
    }

    @Test
    fun everyFolderWithAnAppJson_isAnApp_atAnyDepth() = runTest {
        pushApp("tools/timer", "Timer")
        gitHub.files["apps/README.md"] = "My apps"
        gitHub.files["apps/shared/notes.txt"] = "Not an app"
        gitHub.files["other/app.json"] = """{ "name": "Outside" }"""

        assertEquals(SyncResult(installed = listOf("Tally", "Timer")), sync.sync())
        assertEquals(
            listOf("$TEST_REPO_URL/tally", "$TEST_REPO_URL/tools/timer"),
            store.apps.values.map { it.info.sourceUrl },
        )
    }

    // Two at once could both install the same app.
    @Test
    fun aSecondSync_waitsForTheFirstToEnd() = runBlocking {
        val release = CountDownLatch(1)
        gitHub.change = { _, answer ->
            release.await(10, TimeUnit.SECONDS)
            answer
        }
        val first = async(Dispatchers.IO) { sync.sync() }
        withTimeout(10.seconds) { while (gitHub.requests.isEmpty()) delay(10) }

        val second = async(Dispatchers.IO) { sync.sync() }
        delay(500)
        assertEquals(1, gitHub.requests.size)

        release.countDown()
        assertEquals(SyncResult(installed = listOf("Tally")), first.await())
        assertEquals(SyncResult(), second.await())
        assertEquals(1, store.apps.size)
    }

    @Test
    fun withAToken_readsAPrivateRepo() = runTest {
        gitHub.token = TEST_TOKEN
        sharedRepo.token = TEST_TOKEN

        assertEquals(SyncResult(installed = listOf("Tally")), sync.sync())
    }

    @Test
    fun whenNothingChanged_isUpToDate_andDownloadsNothing() = runTest {
        sync.sync()
        gitHub.requests.clear()
        val before = store.apps.toMap()

        val result = sync.sync()

        assertEquals(SyncResult(), result)
        assertTrue(result.isUpToDate)
        assertEquals(before, store.apps)
        assertEquals(1, gitHub.requests.size)
    }

    @Test
    fun onlyTheAppsThatChanged_areDownloaded() = runTest {
        pushApp("weather", "Weather")
        sync.sync()
        gitHub.requests.clear()
        gitHub.files["apps/weather/app.html"] = "<main>Sunny</main>"

        assertEquals(SyncResult(updated = listOf("Weather")), sync.sync())
        assertEquals(
            listOf("apps/weather/app.json", "apps/weather/app.html"),
            gitHub.downloaded,
        )
    }

    // The same ID keeps the app's origin, and so its saved data.
    @Test
    fun anUpdatedApp_keepsItsIdAndGrants_andTheOldVersionForUndo() = runTest {
        sync.sync()
        val old = store.apps.values.single()
        val grants = AppGrants(SavedModelId("m1"), mapOf("a.example" to HostGrant(true)))
        store.updateGrants(old.info.id) { grants }
        gitHub.files["apps/tally/app.html"] = "<main>New</main>"
        now = Instant.parse("2026-12-13T10:00:00Z")

        sync.sync()

        val app = store.apps.values.single()
        assertEquals("<main>New</main>", app.html)
        assertEquals(old.info.id, app.info.id)
        assertEquals(old.info.created, app.info.created)
        assertEquals(now, app.info.updated)
        assertEquals(grants, store.readGrants(app.info.id))
        assertEquals(old, store.previous[app.info.id])
    }

    @Test
    fun aSpecMdAddedOrRemovedInTheRepo_updatesTheApp() = runTest {
        sync.sync()

        gitHub.files["apps/tally/spec.md"] = "# Tally"
        assertEquals(SyncResult(updated = listOf("Tally")), sync.sync())
        assertEquals("# Tally", store.apps.values.single().spec)

        gitHub.files.remove("apps/tally/spec.md")
        assertEquals(SyncResult(updated = listOf("Tally")), sync.sync())
        assertEquals(null, store.apps.values.single().spec)
    }

    @Test
    fun anotherFileInAnAppsFolder_changesNothing() = runTest {
        sync.sync()
        gitHub.files["apps/tally/notes.md"] = "Ideas"

        assertTrue(sync.sync().isUpToDate)
    }

    @Test
    fun anAppImportedFromTheSharedFolder_isTheSameApp() = runTest {
        val folder = TEST_REPO.copy(path = listOf("apps", "tally"))
        AppInstaller(store).install(folder) { name, _ ->
            gitHub.files["apps/tally/$name"]?.toByteArray()
                ?: throw ImportFailure(ImportProblem.NOT_FOUND)
        }

        assertTrue(sync.sync().isUpToDate)
        assertEquals(1, store.apps.size)
    }

    // GitHub reads "Owner/Repo" and "owner/repo" as one repo.
    @Test
    fun anAppFromTheSameRepoInAnotherCase_isTheSameApp() = runTest {
        sync.sync()
        val app = store.apps.values.single()
        val otherCase = "https://github.com/Owner/Repo/tree/main/apps/tally"
        store.save(app.copy(info = app.info.copy(sourceUrl = otherCase)))

        assertEquals(SyncResult(), sync.sync())

        gitHub.files["apps/tally/app.html"] = "<main>New</main>"
        assertEquals(SyncResult(updated = listOf("Tally")), sync.sync())
        assertEquals(app.info.id, store.apps.keys.single())
    }

    @Test
    fun anAppFromTheSameRepoInAnotherCase_isCounted_whenRemovedFromTheRepo() = runTest {
        val otherCase = "https://github.com/Owner/Repo/tree/main/apps/old"
        store.save(testApp(name = "Old", sourceUrl = otherCase))

        assertEquals(SyncResult(installed = listOf("Tally"), gone = 1), sync.sync())
    }

    @Test
    fun anAppChangedOnThePhoneAndInTheRepo_isSkipped_andNotDownloaded() = runTest {
        sync.sync()
        val changed = changeOnPhone()
        gitHub.files["apps/tally/app.html"] = "<main>Repo</main>"
        gitHub.requests.clear()

        assertEquals(SyncResult(skipped = listOf("My Tally")), sync.sync())
        assertEquals(changed, store.apps.values.single())
        assertEquals(emptyList<String>(), gitHub.downloaded)
    }

    @Test
    fun anAppChangedOnlyOnThePhone_isLeftAlone_andNotMentioned() = runTest {
        sync.sync()
        val changed = changeOnPhone()

        assertEquals(SyncResult(), sync.sync())
        assertEquals(changed, store.apps.values.single())
    }

    // Such as by a change whose save was still running when the sync began.
    @Test
    fun anAppChangedOnThePhoneWhileAnotherIsFetched_isSkipped() = runTest {
        sync.sync()
        pushApp("a", "First")
        gitHub.files["apps/tally/app.html"] = "<main>Repo</main>"
        var changed: App? = null
        gitHub.change = { request, answer ->
            if ("/blobs/" in request.target && changed == null) {
                changed = runBlocking { changeOnPhone() }
            }
            answer
        }

        assertEquals(
            SyncResult(installed = listOf("First"), skipped = listOf("My Tally")),
            sync.sync(),
        )
        assertEquals(changed, store.apps.values.first())
    }

    @Test
    fun undoingAPhoneChange_letsTheAppUpdateAgain() = runTest {
        sync.sync()
        changeOnPhone()
        gitHub.files["apps/tally/app.html"] = "<main>Repo</main>"

        store.undo(store.apps.keys.single())

        assertEquals(SyncResult(updated = listOf("Tally")), sync.sync())
    }

    // It has no record of what was imported, so Any cannot tell whether it was changed since.
    @Test
    fun anAppImportedBeforeAnyHadSync_isSkipped() = runTest {
        val app = testApp(name = "Old Tally", sourceUrl = "$TEST_REPO_URL/tally")
        store.save(app)

        assertEquals(SyncResult(skipped = listOf("Old Tally")), sync.sync())
        assertEquals(app, store.apps.values.single())
    }

    @Test
    fun undoingARepoUpdate_isNotAPhoneChange_soTheNextSyncUpdatesItAgain() = runTest {
        sync.sync()
        gitHub.files["apps/tally/app.html"] = "<main>New</main>"
        sync.sync()

        store.undo(store.apps.keys.single())

        assertEquals(SyncResult(updated = listOf("Tally")), sync.sync())
        assertEquals("<main>New</main>", store.apps.values.single().html)
    }

    @Test
    fun anAppRemovedFromTheRepo_stays_andIsCounted() = runTest {
        pushApp("weather", "Weather")
        sync.sync()
        gitHub.files.keys.removeAll { it.startsWith("apps/weather/") }

        val result = sync.sync()

        assertEquals(SyncResult(gone = 1), result)
        assertTrue(result.isUpToDate)
        assertEquals(listOf("Tally", "Weather"), store.apps.values.map { it.info.name })
    }

    @Test
    fun appsFromOutsideTheSharedFolder_areNotCounted() = runTest {
        listOf(
                null,
                "https://github.com/owner/repo/tree/main/apps-old/a",
                "https://github.com/owner/repo/tree/dev/apps/a",
                "https://github.com/owner/other/tree/main/apps/a",
            )
            .forEachIndexed { index, url -> store.save(testApp(id = "a$index", sourceUrl = url)) }

        assertEquals(SyncResult(installed = listOf("Tally")), sync.sync())
    }

    @Test
    fun anAppDeletedOnThePhone_comesBackAsANewApp() = runTest {
        sync.sync()
        val id = store.apps.keys.single()
        store.delete(id)

        assertEquals(SyncResult(installed = listOf("Tally")), sync.sync())
        assertNotEquals(id, store.apps.keys.single())
    }

    @Test
    fun aMovedFolder_isANewApp_andTheOldOneStays() = runTest {
        sync.sync()
        gitHub.files.clear()
        pushApp("counter", "Tally")

        assertEquals(SyncResult(installed = listOf("Tally"), gone = 1), sync.sync())
        assertEquals(2, store.apps.size)
    }

    @Test
    fun anAppThatFailsACheck_isNamedWithTheReason_andTheOthersStillSync() = runTest {
        gitHub.files.clear()
        gitHub.files["apps/a/app.json"] = "{ not json"
        gitHub.files["apps/a/app.html"] = "<main></main>"
        gitHub.files["apps/b/app.json"] = """{ "name": "No page" }"""
        pushApp("c/whole", "Whole", html = "<!doctype html>")
        pushApp("d", "Big", html = "a".repeat(MAX_HTML_BYTES + 1))
        pushApp("e", "Long")
        gitHub.files["apps/e/spec.md"] = "a".repeat(MAX_SPEC_BYTES + 1)
        pushApp("f", "Fine")

        val result = sync.sync()

        assertEquals(
            SyncResult(
                installed = listOf("Fine"),
                failed =
                    listOf(
                        FailedApp("a", ImportProblem.BAD_MANIFEST),
                        FailedApp("b", ImportProblem.NOT_FOUND),
                        FailedApp("c/whole", ImportProblem.WHOLE_PAGE),
                        FailedApp("d", ImportProblem.HTML_TOO_BIG),
                        FailedApp("e", ImportProblem.SPEC_TOO_BIG),
                    ),
            ),
            result,
        )
        assertEquals(listOf("Fine"), store.apps.values.map { it.info.name })
    }

    @Test
    fun anUpdateThatFailsACheck_keepsTheApp_andNamesItAsThePhoneDoes() = runTest {
        sync.sync()
        val before = store.apps.toMap()
        pushApp("tally", "Tally 2", html = "<html></html>")

        val failed = listOf(FailedApp("Tally", ImportProblem.WHOLE_PAGE))

        assertEquals(SyncResult(failed = failed), sync.sync())
        assertEquals(before, store.apps)
    }

    @Test
    fun anAppThatCannotBeSaved_isNamed() = runTest {
        store.saveFailure = IOException("disk full")

        val failed = listOf(FailedApp("tally", ImportProblem.NOT_SAVED))
        assertEquals(SyncResult(failed = failed), sync.sync())
    }

    @Test
    fun whenGitHubFailsAtTheStart_stops_andSaysWhy() = runTest {
        gitHub.token = "another-made-up-token"
        sharedRepo.token = TEST_TOKEN

        assertEquals(SyncResult(stopped = SyncProblem.TOKEN_REFUSED), sync.sync())
    }

    @Test
    fun whenGitHubFailsPartway_keepsAndListsTheAppsAlreadySaved() = runTest {
        pushApp("broken", "Broken", html = "<!doctype html>")
        pushApp("weather", "Weather")
        gitHub.change = { request, answer ->
            if (request.target.endsWith(gitHash("<main>Weather</main>".toByteArray()))) {
                FakeGitHub.error(500, "Oops")
            } else {
                answer
            }
        }

        val result = sync.sync()

        assertEquals(
            SyncResult(
                installed = listOf("Tally"),
                failed = listOf(FailedApp("broken", ImportProblem.WHOLE_PAGE)),
                stopped = SyncProblem.GITHUB_ERROR,
            ),
            result,
        )
        assertEquals(listOf("Tally"), store.apps.values.map { it.info.name })
    }

    // "Up to date" would hide a wrong folder in Settings.
    @Test
    fun aSharedFolderWithNoApps_saysSo() = runTest {
        gitHub.files.clear()
        gitHub.files["README.md"] = "Hi"

        val result = sync.sync()

        assertEquals(SyncResult(stopped = SyncProblem.NO_APPS), result)
        assertEquals(false, result.isUpToDate)
    }

    @Test
    fun whenTheLastAppIsRemovedFromTheRepo_stillCountsIt() = runTest {
        sync.sync()
        gitHub.files.clear()
        gitHub.files["README.md"] = "Hi"

        assertEquals(SyncResult(gone = 1, stopped = SyncProblem.NO_APPS), sync.sync())
    }

    @Test
    fun cancelling_stopsTheSync_andKeepsTheAppsAlreadySaved() = runBlocking {
        pushApp("weather", "Weather")
        val fetching = CompletableDeferred<Unit>()
        gitHub.change = { request, answer ->
            if (request.target.endsWith(gitHash("<main>Weather</main>".toByteArray()))) {
                fetching.complete(Unit)
                answer.newBuilder().headersDelay(8, TimeUnit.SECONDS).build()
            } else {
                answer
            }
        }
        val syncing = async(Dispatchers.Default) { sync.sync() }
        fetching.await()

        withTimeout(4.seconds) { syncing.cancelAndJoin() }

        val thrown = runCatching { syncing.await() }.exceptionOrNull()
        assertTrue("$thrown", thrown is CancellationException)
        assertEquals(listOf("Tally"), store.apps.values.map { it.info.name })
    }

    private fun pushApp(folder: String, name: String, html: String = "<main>$name</main>") {
        gitHub.files["apps/$folder/app.json"] = """{ "name": "$name" }"""
        gitHub.files["apps/$folder/app.html"] = html
    }

    /** Changes the one app as Change app does. */
    private suspend fun changeOnPhone(): App {
        val app = store.apps.values.single()
        val changed =
            app.copy(
                info = app.info.copy(name = "My Tally", changedOnPhone = true),
                html = "<main>Phone</main>",
            )
        store.save(changed)
        return changed
    }
}
