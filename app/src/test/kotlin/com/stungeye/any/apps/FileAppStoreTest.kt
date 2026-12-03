package com.stungeye.any.apps

import com.stungeye.any.testing.testApp
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
    fun delete_ofAnUnknownApp_doesNothing() = runTest {
        store.save(testApp(id = "a1"))

        store.delete(AppId("nope"))

        assertEquals(listOf(AppId("a1")), store.list().map { it.id })
    }
}
