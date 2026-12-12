package com.stungeye.any.apps

import com.stungeye.any.testing.testApp
import com.stungeye.llm.SavedModelId
import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FileAppStoreTest {

    @get:Rule val temp = TemporaryFolder()

    private val store by lazy { FileAppStore(temp.root) }

    @Test
    fun save_thenList_givesBackTheAppWithItsFields() = runTest {
        val app = testApp(name = "Tally", sourceUrl = "https://github.com/a/b/tree/main/tally")

        store.save(app)

        assertEquals(listOf(app.info), store.list())
    }

    @Test
    fun list_isSortedByName_ignoringCase() = runTest {
        store.save(testApp(id = "a1", name = "tally"))
        store.save(testApp(id = "a2", name = "Grid"))
        store.save(testApp(id = "a3", name = "To-do"))

        assertEquals(listOf("Grid", "tally", "To-do"), store.list().map { it.name })
    }

    @Test
    fun list_leavesOutFoldersWithABadOrMissingAppJson() = runTest {
        store.save(testApp(id = "good"))
        File(temp.root, "missing").mkdir()
        File(temp.root, "bad").mkdir()
        File(temp.root, "bad/app.json").writeText("{ not json")
        File(temp.root, "stray-file").writeText("hello")

        assertEquals(listOf(AppId("good")), store.list().map { it.id })
    }

    // Its app.json would point somewhere else, so deleting it by that ID would miss the folder.
    @Test
    fun list_leavesOutAFolderWhoseAppJsonHasAnotherId() = runTest {
        store.save(testApp(id = "a1"))
        File(temp.root, "a1").renameTo(File(temp.root, "copy"))

        assertEquals(emptyList<AppInfo>(), store.list())
    }

    @Test
    fun list_withNoFolderYet_isEmpty() = runTest {
        assertEquals(emptyList<AppInfo>(), FileAppStore(File(temp.root, "none")).list())
    }

    @Test
    fun save_again_replacesTheApp() = runTest {
        store.save(testApp(name = "Tally"))

        store.save(testApp(name = "Counter", html = "<main>new</main>"))

        assertEquals(listOf("Counter"), store.list().map { it.name })
        assertEquals("<main>new</main>", store.read(AppId("a1"))?.html)
    }

    @Test
    fun save_leavesNoTemporaryFiles() = runTest {
        store.save(testApp())

        assertEquals(setOf("app.html", "app.json"), File(temp.root, "a1").list().orEmpty().toSet())
    }

    @Test
    fun read_givesBackTheSavedApp() = runTest {
        val app = testApp()
        store.save(app)

        assertEquals(app, store.read(app.info.id))
    }

    @Test
    fun save_withASpec_thenRead_givesItBack_inSpecMd() = runTest {
        val app = testApp(spec = "# Tally\n\nCounts things.")

        store.save(app)

        assertEquals(app, store.read(app.info.id))
        assertEquals("# Tally\n\nCounts things.", File(temp.root, "a1/spec.md").readText())
    }

    @Test
    fun read_ofAnAppWithNoSpecMd_hasNoSpec() = runTest {
        store.save(testApp())

        assertNull(store.read(AppId("a1"))?.spec)
    }

    @Test
    fun save_withNoSpec_deletesTheOldSpecMd() = runTest {
        store.save(testApp(spec = "# Tally"))

        store.save(testApp(spec = null))

        assertNull(store.read(AppId("a1"))?.spec)
        assertFalse(File(temp.root, "a1/spec.md").exists())
    }

    @Test
    fun save_withTokenCounts_thenRead_givesThemBack() = runTest {
        val app = testApp(tokens = TokenCounts(input = 12_100, output = 3_450))

        store.save(app)

        assertEquals(app, store.read(app.info.id))
    }

    @Test
    fun save_withOneCountUnknown_thenRead_keepsItUnknown() = runTest {
        val app = testApp(tokens = TokenCounts(input = 12_100, output = null))

        store.save(app)

        assertEquals(
            TokenCounts(input = 12_100, output = null),
            store.read(app.info.id)?.info?.tokens,
        )
    }

    @Test
    fun read_ofAnAppJsonFromAnOlderVersion_hasNoTokenCountsHashesOrMark() = runTest {
        File(temp.root, "a1").mkdir()
        File(temp.root, "a1/app.html").writeText("<main></main>")
        File(temp.root, "a1/app.json")
            .writeText(
                """{"formatVersion":1,"name":"Tally","description":"","id":"a1",""" +
                    """"created":"2026-12-01T10:00:00Z","updated":"2026-12-01T10:00:00Z",""" +
                    """"shellVersion":1}"""
            )

        val info = checkNotNull(store.read(AppId("a1"))).info
        assertNull(info.tokens)
        assertNull(info.sourceHashes)
        assertFalse(info.changedOnPhone)
    }

    @Test
    fun save_withNoTokenCounts_writesNoTokensField() = runTest {
        store.save(testApp(tokens = null))

        assertFalse(File(temp.root, "a1/app.json").readText().contains("tokens"))
    }

    @Test
    fun save_ofANewApp_keepsNoPreviousVersion() = runTest {
        store.save(testApp())

        assertFalse(store.hasPrevious(AppId("a1")))
    }

    @Test
    fun save_replacingAnApp_keepsTheReplacedFilesInPrevious() = runTest {
        store.save(OLD)

        store.save(NEW)

        assertTrue(store.hasPrevious(AppId("a1")))
        assertEquals(
            setOf("app.html", "app.json", "spec.md"),
            File(temp.root, "a1/previous").list().orEmpty().toSet(),
        )
        assertEquals(OLD.html, File(temp.root, "a1/previous/app.html").readText())
    }

    @Test
    fun save_replacingAnApp_leavesNoTemporaryFiles() = runTest {
        store.save(OLD)

        store.save(NEW)

        assertEquals(
            setOf("app.html", "app.json", "previous"),
            File(temp.root, "a1").list().orEmpty().toSet(),
        )
    }

    @Test
    fun undo_putsThePreviousVersionBack_andForgetsIt() = runTest {
        store.save(OLD)
        store.save(NEW)

        store.undo(AppId("a1"))

        assertEquals(OLD, store.read(AppId("a1")))
        assertFalse(store.hasPrevious(AppId("a1")))
        assertFalse(File(temp.root, "a1/previous").exists())
    }

    @Test
    fun undo_putsBackTheEarlierTokenCounts() = runTest {
        store.save(testApp(tokens = TokenCounts(input = 100, output = 20)))
        store.save(testApp(tokens = TokenCounts(input = 300, output = 40)))

        store.undo(AppId("a1"))

        assertEquals(TokenCounts(input = 100, output = 20), store.read(AppId("a1"))?.info?.tokens)
    }

    // So Sync sees a phone change that was undone as no change, and a repo update as not yet made.
    @Test
    fun undo_putsBackTheEarlierHashes_andPhoneChangeMark() = runTest {
        val before = testApp()
        val first = before.copy(info = before.info.copy(sourceHashes = mapOf("app.json" to "1")))
        store.save(first)
        store.save(
            first.copy(
                info =
                    first.info.copy(
                        sourceHashes = mapOf("app.json" to "2"),
                        changedOnPhone = true,
                    )
            )
        )

        store.undo(AppId("a1"))

        assertEquals(first.info, store.read(AppId("a1"))?.info)
    }

    @Test
    fun undo_toAVersionWithNoSpec_deletesTheSpec() = runTest {
        store.save(NEW)
        store.save(OLD)

        store.undo(AppId("a1"))

        assertEquals(NEW, store.read(AppId("a1")))
        assertFalse(File(temp.root, "a1/spec.md").exists())
    }

    @Test
    fun undo_afterThreeSaves_putsBackTheSecond() = runTest {
        store.save(OLD)
        store.save(NEW)
        store.save(testApp(name = "Newest"))

        store.undo(AppId("a1"))

        assertEquals(NEW, store.read(AppId("a1")))
    }

    @Test
    fun undo_keepsTheGrants() = runTest {
        store.save(OLD)
        store.updateGrants(AppId("a1")) { it.copy(model = SavedModelId("m1")) }
        store.save(NEW)

        store.undo(AppId("a1"))

        assertEquals(AppGrants(model = SavedModelId("m1")), store.readGrants(AppId("a1")))
    }

    @Test
    fun undo_withNoPreviousVersion_changesNothing() = runTest {
        store.save(OLD)

        store.undo(AppId("a1"))

        assertEquals(OLD, store.read(AppId("a1")))
    }

    // A crash while the previous version is kept leaves its temporary folder.
    @Test
    fun aPreviousVersionHalfKept_isNotOffered_andTheAppStillReads() = runTest {
        store.save(OLD)
        File(temp.root, "a1/previous.tmp").mkdir()
        File(temp.root, "a1/previous.tmp/app.html").writeText("<main>half</main>")

        assertEquals(OLD, store.read(AppId("a1")))
        assertFalse(store.hasPrevious(AppId("a1")))
        store.save(NEW)
        assertFalse(File(temp.root, "a1/previous.tmp").exists())
        store.undo(AppId("a1"))
        assertEquals(OLD, store.read(AppId("a1")))
    }

    // A crash during undo, after app.html was put back but not app.json.
    @Test
    fun anUndoStoppedHalfway_leavesAReadableApp_andCanBeDoneAgain() = runTest {
        store.save(OLD)
        store.save(NEW)
        File(temp.root, "a1/previous/app.html").copyTo(File(temp.root, "a1/app.html"), true)

        assertEquals(NEW.info, store.read(AppId("a1"))?.info)
        assertTrue(store.hasPrevious(AppId("a1")))
        store.undo(AppId("a1"))
        assertEquals(OLD, store.read(AppId("a1")))
    }

    // Or Sync would take the half-saved change for the repo's version, and overwrite it. A folder
    // in the way of spec.md stops the save after app.html, as a full disk or a crash could.
    @Test
    fun aPhoneChangeThatIsHalfSaved_isStillMarked() = runTest {
        store.save(OLD)
        File(temp.root, "a1/spec.md.tmp").mkdirs()

        val thrown = runCatching { store.save(NEW.changedOnPhone()) }.exceptionOrNull()

        assertTrue("$thrown", thrown is IOException)
        val app = checkNotNull(store.read(AppId("a1")))
        assertEquals(NEW.html, app.html)
        assertEquals(OLD.info.copy(changedOnPhone = true), app.info)
    }

    @Test
    fun anUndoThatHalfPutsBackAPhoneChange_isStillMarked() = runTest {
        store.save(NEW.changedOnPhone())
        store.save(OLD)
        File(temp.root, "a1/spec.md.tmp").mkdirs()

        val thrown = runCatching { store.undo(AppId("a1")) }.exceptionOrNull()

        assertTrue("$thrown", thrown is IOException)
        val app = checkNotNull(store.read(AppId("a1")))
        assertEquals(NEW.html, app.html)
        assertTrue(app.info.changedOnPhone)
    }

    // It has no hashes and no mark, so it may hold a phone change. Importing it again gave it
    // hashes.
    @Test
    fun anUndoThatHalfPutsBackAnAppFromBeforeSync_isMarked() = runTest {
        store.save(NEW.copy(spec = "# New"))
        store.save(OLD.copy(info = OLD.info.copy(sourceHashes = mapOf("app.json" to "1"))))
        File(temp.root, "a1/spec.md.tmp").mkdirs()

        val thrown = runCatching { store.undo(AppId("a1")) }.exceptionOrNull()

        assertTrue("$thrown", thrown is IOException)
        val app = checkNotNull(store.read(AppId("a1")))
        assertEquals(NEW.html, app.html)
        assertTrue(app.info.changedOnPhone)
    }

    @Test
    fun read_ofAnUnknownApp_isNull() = runTest {
        assertNull(store.read(AppId("nope")))
    }

    @Test
    fun delete_removesTheAppAndItsFolder() = runTest {
        store.save(testApp(id = "a1"))
        store.save(testApp(id = "a2"))

        store.delete(AppId("a1"))

        assertEquals(listOf(AppId("a2")), store.list().map { it.id })
        assertFalse(File(temp.root, "a1").exists())
    }

    @Test
    fun readGrants_ofAnAppWithNone_isEmpty() = runTest {
        store.save(testApp(id = "a1"))

        assertEquals(AppGrants(), store.readGrants(AppId("a1")))
    }

    @Test
    fun updateGrants_thenRead_givesThemBack() = runTest {
        store.save(testApp(id = "a1"))

        store.updateGrants(AppId("a1")) { AppGrants(model = SavedModelId("m1")) }

        assertEquals(AppGrants(model = SavedModelId("m1")), store.readGrants(AppId("a1")))
    }

    @Test
    fun updateGrants_withHosts_givesThemBack() = runTest {
        store.save(testApp(id = "a1"))
        val grants =
            AppGrants(
                hosts =
                    mapOf(
                        "a.example" to HostGrant(allowed = true),
                        "b.example" to HostGrant(allowed = false),
                        "c.example" to HostGrant(allowed = true, homeNetwork = true),
                    )
            )

        store.updateGrants(AppId("a1")) { grants }

        assertEquals(grants, store.readGrants(AppId("a1")))
    }

    @Test
    fun updateGrants_changesWhatWasSaved() = runTest {
        store.save(testApp(id = "a1"))
        store.updateGrants(AppId("a1")) { AppGrants(model = SavedModelId("m1")) }

        store.updateGrants(AppId("a1")) {
            it.copy(hosts = mapOf("a.example" to HostGrant(allowed = true)))
        }

        assertEquals(
            AppGrants(SavedModelId("m1"), mapOf("a.example" to HostGrant(allowed = true))),
            store.readGrants(AppId("a1")),
        )
    }

    // Calls and App settings change grants at once. None may undo another. Without the lock, the
    // second update reads before the first writes, and one host is lost.
    @Test
    fun updateGrants_whileAnotherIsUnderWay_waitsForIt() = runBlocking {
        val shared = FileAppStore(temp.root, Dispatchers.IO)
        shared.save(testApp(id = "a1"))
        val firstHasRead = CountDownLatch(1)
        val firstMayWrite = CountDownLatch(1)

        val first =
            launch(Dispatchers.IO) {
                shared.updateGrants(AppId("a1")) {
                    firstHasRead.countDown()
                    firstMayWrite.await()
                    it.copy(hosts = it.hosts + ("a.example" to HostGrant(allowed = true)))
                }
            }
        firstHasRead.await()
        val second =
            launch(Dispatchers.IO) {
                shared.updateGrants(AppId("a1")) {
                    it.copy(hosts = it.hosts + ("b.example" to HostGrant(allowed = true)))
                }
            }
        Thread.sleep(200)
        firstMayWrite.countDown()
        joinAll(first, second)

        assertEquals(
            setOf("a.example", "b.example"),
            shared.readGrants(AppId("a1")).hosts.keys,
        )
    }

    // Else the update's write would make the deleted folder again.
    @Test
    fun delete_whileAGrantsUpdateIsUnderWay_waitsForIt_andLeavesNoFolder() = runBlocking {
        val shared = FileAppStore(temp.root, Dispatchers.IO)
        shared.save(testApp(id = "a1"))
        val updateHasRead = CountDownLatch(1)
        val updateMayWrite = CountDownLatch(1)

        val update =
            launch(Dispatchers.IO) {
                shared.updateGrants(AppId("a1")) {
                    updateHasRead.countDown()
                    updateMayWrite.await()
                    it.copy(hosts = it.hosts + ("a.example" to HostGrant(allowed = true)))
                }
            }
        updateHasRead.await()
        val delete = launch(Dispatchers.IO) { shared.delete(AppId("a1")) }
        Thread.sleep(200)
        updateMayWrite.countDown()
        joinAll(update, delete)

        assertFalse(File(temp.root, "a1").exists())
    }

    @Test
    fun readGrants_ofADamagedFile_isEmpty_andTheNextSaveReplacesIt() = runTest {
        store.save(testApp(id = "a1"))
        File(temp.root, "a1/grants.json").writeText("{ not json")

        assertEquals(AppGrants(), store.readGrants(AppId("a1")))

        store.updateGrants(AppId("a1")) { AppGrants(model = SavedModelId("m1")) }
        assertEquals(AppGrants(model = SavedModelId("m1")), store.readGrants(AppId("a1")))
    }

    // Such as a grant from a newer version, restored from a backup.
    @Test
    fun readGrants_withAFieldItDoesNotKnow_stillReadsTheRest() = runTest {
        store.save(testApp(id = "a1"))
        File(temp.root, "a1/grants.json").writeText("""{"model":"m1","later":true}""")

        assertEquals(AppGrants(model = SavedModelId("m1")), store.readGrants(AppId("a1")))
    }

    @Test
    fun readGrants_savedBeforeTheHomeNetworkMark_readsTheHostsAsNotOnIt() = runTest {
        store.save(testApp(id = "a1"))
        File(temp.root, "a1/grants.json").writeText("""{"hosts":{"a.example":{"allowed":true}}}""")

        assertEquals(
            mapOf("a.example" to HostGrant(allowed = true, homeNetwork = false)),
            store.readGrants(AppId("a1")).hosts,
        )
    }

    @Test
    fun grants_areKept_whenTheAppIsSavedAgain() = runTest {
        store.save(testApp(id = "a1"))
        store.updateGrants(AppId("a1")) { AppGrants(model = SavedModelId("m1")) }

        store.save(testApp(id = "a1", html = "<main>new</main>"))

        assertEquals(AppGrants(model = SavedModelId("m1")), store.readGrants(AppId("a1")))
    }

    @Test
    fun delete_deletesTheGrantsToo() = runTest {
        store.save(testApp(id = "a1"))
        store.updateGrants(AppId("a1")) { AppGrants(model = SavedModelId("m1")) }

        store.delete(AppId("a1"))

        assertEquals(AppGrants(), store.readGrants(AppId("a1")))
        assertFalse(File(temp.root, "a1").exists())
    }

    // A call can end after its app was deleted. Its folder must not come back.
    @Test
    fun updateGrants_forAnUnknownApp_doesNothing() = runTest {
        store.updateGrants(AppId("nope")) { AppGrants(model = SavedModelId("m1")) }

        assertFalse(File(temp.root, "nope").exists())
    }

    @Test
    fun delete_ofAnUnknownApp_doesNothing() = runTest {
        store.save(testApp(id = "a1"))

        store.delete(AppId("nope"))

        assertEquals(listOf(AppId("a1")), store.list().map { it.id })
    }

    private fun App.changedOnPhone() =
        copy(info = info.copy(changedOnPhone = true), spec = "# Changed")

    private companion object {
        val OLD = testApp(name = "Tally", html = "<main>old</main>", spec = "# Tally")
        val NEW = testApp(name = "Counter", html = "<main>new</main>", spec = null)
    }
}
