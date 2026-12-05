package com.stungeye.any.apps

import com.stungeye.any.testing.FakeAppStore
import java.io.File
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SampleAppsTest {

    @get:Rule val temp = TemporaryFolder()

    private val store = FakeAppStore()

    private val assets = AssetReader { path ->
        val folder = path.removePrefix("samples/").substringBefore("/")
        when (path.substringAfterLast("/")) {
            "app.json" ->
                """{ "formatVersion": 1, "name": "$folder", "description": "About $folder" }"""
            "spec.md" -> "# $folder"
            else -> "<main>$folder</main>"
        }
    }

    private fun sampleApps() =
        SampleApps(store, assets, File(temp.root, "samples-copied"), now = { NOW })

    @Test
    fun copyOnFirstLaunch_savesEachSample_withAnyFields() = runTest {
        sampleApps().copyOnFirstLaunch()

        val tally = store.apps.values.single { it.info.name == "tally" }
        assertEquals("About tally", tally.info.description)
        assertEquals("<main>tally</main>", tally.html)
        assertEquals("# tally", tally.spec)
        assertEquals(1, tally.info.formatVersion)
        assertEquals(SHELL_VERSION, tally.info.shellVersion)
        assertEquals(NOW, tally.info.created)
        assertEquals(NOW, tally.info.updated)
        assertEquals(null, tally.info.sourceUrl)
    }

    @Test
    fun copyOnFirstLaunch_savesEverySample_eachWithItsOwnId() = runTest {
        sampleApps().copyOnFirstLaunch()

        assertEquals(
            setOf("tally", "todo", "grid-game", "chat", "weather", "home"),
            store.apps.values.map { it.info.name }.toSet(),
        )
        assertEquals(6, store.apps.keys.size)
    }

    @Test
    fun copyOnFirstLaunch_onTheNextLaunch_doesNotBringADeletedSampleBack() = runTest {
        sampleApps().copyOnFirstLaunch()
        val tally = store.apps.values.single { it.info.name == "tally" }.info.id
        store.delete(tally)

        sampleApps().copyOnFirstLaunch()

        assertEquals(
            setOf("todo", "grid-game", "chat", "weather", "home"),
            store.apps.values.map { it.info.name }.toSet(),
        )
    }

    private companion object {
        val NOW = Instant.parse("2026-12-02T12:00:00Z")
    }
}
