package com.stungeye.llm

import java.io.File
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class FileLlmSettingsTest {

    @get:Rule val temp = TemporaryFolder()

    private val folder by lazy { File(temp.root, "llm") }
    private val file by lazy { File(folder, "settings.json") }
    private val vault = FakeKeyVault()
    private val p1 = ProviderId("p1")

    // Saving and reloading

    @Test
    fun `snapshots with nothing saved is empty`() = runTest {
        assertEquals(SettingsSnapshot(), open().now())
    }

    @Test
    fun `saved settings reload`() = runTest {
        val settings = open()
        val provider = testProvider(type = ProviderType.CLAUDE)
        val model = testModel(effort = Effort.XHIGH, tokenLimit = 5)
        settings.saveProvider(provider)
        settings.saveModel(model)

        assertEquals(SettingsSnapshot(listOf(provider), listOf(model), model.id), open().now())
    }

    @Test
    fun `the file carries a version number`() = runTest {
        open().saveProvider(testProvider())

        assertTrue(file.readText().startsWith("""{"version":1,"""))
    }

    @Test
    fun `a save reaches a collector`() = runTest {
        val settings = open()
        val seen = mutableListOf<Int>()
        settings.snapshots.onEach { seen += it.providers.size }.launchIn(backgroundScope)
        runCurrent()

        settings.saveProvider(testProvider())
        runCurrent()

        assertEquals(listOf(0, 1), seen)
    }

    // Providers

    @Test
    fun `renaming a provider keeps its ID and its models`() = runTest {
        val settings = openWithProviderAndModel()

        settings.saveProvider(testProvider(name = "Renamed"))

        val snapshot = settings.now()
        assertEquals(listOf(testProvider(name = "Renamed")), snapshot.providers)
        assertEquals(listOf(testModel()), snapshot.models)
    }

    @Test
    fun `saving an existing provider keeps its place in the list`() = runTest {
        val settings = open()
        settings.saveProvider(testProvider(id = "p1"))
        settings.saveProvider(testProvider(id = "p2"))

        settings.saveProvider(testProvider(id = "p1", name = "Renamed"))

        assertEquals(listOf("p1", "p2"), settings.now().providers.map { it.id.value })
    }

    @Test
    fun `an invalid provider is not saved`() = runTest {
        val settings = open()

        assertRejected { settings.saveProvider(testProvider(baseUrl = "http://example.com/v1")) }

        assertEquals(emptyList<Provider>(), settings.now().providers)
    }

    @Test
    fun `an invalid provider is not quoted in the error`() = runTest {
        val error = assertRejected {
            open().saveProvider(testProvider(baseUrl = "https://example.com/v1?key=made-up"))
        }

        assertFalse(error.toString().contains("made-up"))
    }

    @Test
    fun `a provider's type cannot change`() = runTest {
        val settings = openWithKey()

        assertRejected {
            settings.saveProvider(
                testProvider(type = ProviderType.CLAUDE, baseUrl = "https://other.example.com/v1")
            )
        }

        assertEquals(listOf(testProvider()), settings.now().providers)
        assertEquals(listOf(testProvider()), open().now().providers)
        assertTrue(vault.holdsKeyOf(p1))
    }

    @Test
    fun `deleting a provider deletes only its models`() = runTest {
        val settings = openWithProviderAndModel()
        settings.saveProvider(testProvider(id = "p2"))
        settings.saveModel(testModel(id = "m2", providerId = "p2"))

        settings.deleteProvider(ProviderId("p1"))

        val snapshot = settings.now()
        assertEquals(listOf("p2"), snapshot.providers.map { it.id.value })
        assertEquals(listOf("m2"), snapshot.models.map { it.id.value })
    }

    // The providers' keys

    @Test
    fun `saving a provider with a new host deletes its key`() = runTest {
        val settings = openWithKey()

        settings.saveProvider(testProvider(baseUrl = "https://other.example.com/v1"))

        assertFalse(vault.holdsKeyOf(p1))
    }

    @Test
    fun `saving a provider with the same host keeps its key`() = runTest {
        val settings = openWithKey()

        settings.saveProvider(testProvider(name = "Renamed", baseUrl = "https://EXAMPLE.com/v2"))

        assertTrue(vault.holdsKeyOf(p1))
    }

    @Test
    fun `saving a new provider deletes a key left under its ID`() = runTest {
        vault.write(p1, "example.com", "made-up-key")

        open().saveProvider(testProvider())

        assertFalse(vault.holdsKeyOf(p1))
    }

    @Test
    fun `an invalid provider with a new host keeps the key`() = runTest {
        val settings = openWithKey()

        assertRejected {
            settings.saveProvider(testProvider(baseUrl = "http://other.example.com/v1"))
        }

        assertTrue(vault.holdsKeyOf(p1))
    }

    @Test
    fun `deleting a provider deletes only its key`() = runTest {
        val settings = openWithKey()
        settings.saveProvider(testProvider(id = "p2"))
        vault.write(ProviderId("p2"), "example.com", "another-made-up-key")

        settings.deleteProvider(p1)

        assertFalse(vault.holdsKeyOf(p1))
        assertTrue(vault.holdsKeyOf(ProviderId("p2")))
    }

    @Test
    fun `the key is deleted before the new host is saved`() = runTest {
        val settings = openWithKey()
        var savedAtDelete = ""
        vault.beforeDelete = { savedAtDelete = file.readText() }

        settings.saveProvider(testProvider(baseUrl = "https://other.example.com/v1"))

        assertTrue(savedAtDelete.contains("https://example.com/v1"))
    }

    @Test
    fun `the key is deleted before its provider`() = runTest {
        val settings = openWithKey()
        var savedAtDelete = ""
        vault.beforeDelete = { savedAtDelete = file.readText() }

        settings.deleteProvider(p1)

        assertTrue(savedAtDelete.contains("https://example.com/v1"))
    }

    @Test
    fun `a new host is not saved if the key cannot be deleted`() = runTest {
        val settings = openWithKey()
        vault.failDeletes()

        assertSaveFails {
            settings.saveProvider(testProvider(baseUrl = "https://other.example.com/v1"))
        }

        assertEquals(listOf(testProvider()), settings.now().providers)
        assertEquals(listOf(testProvider()), open().now().providers)
    }

    @Test
    fun `a provider is not deleted if its key cannot be`() = runTest {
        val settings = openWithKey()
        vault.failDeletes()

        assertSaveFails { settings.deleteProvider(p1) }

        assertEquals(listOf(testProvider()), settings.now().providers)
        assertEquals(listOf(testProvider()), open().now().providers)
    }

    @Test
    fun `a save that fails after the key is deleted keeps the old host and needs the key again`() =
        runTest {
            val settings = openWithKey()
            blockTempFile()

            assertSaveFails {
                settings.saveProvider(testProvider(baseUrl = "https://other.example.com/v1"))
            }

            assertEquals(listOf(testProvider()), settings.now().providers)
            assertFalse(vault.holdsKeyOf(p1))
        }

    @Test
    fun `a delete that fails after the key is deleted keeps the provider and needs the key again`() =
        runTest {
            val settings = openWithKey()
            blockTempFile()

            assertSaveFails { settings.deleteProvider(p1) }

            assertEquals(listOf(testProvider()), settings.now().providers)
            assertFalse(vault.holdsKeyOf(p1))
        }

    // Models

    @Test
    fun `renaming a model keeps its ID and the default`() = runTest {
        val settings = openWithProviderAndModel()

        settings.saveModel(testModel(name = "Renamed"))

        val snapshot = settings.now()
        assertEquals(listOf(testModel(name = "Renamed")), snapshot.models)
        assertEquals(testModel().id, snapshot.defaultModelId)
    }

    @Test
    fun `the same provider model can be saved twice`() = runTest {
        val settings = openWithProviderAndModel()

        settings.saveModel(testModel(id = "m2", effort = Effort.HIGH))

        assertEquals(listOf("m1", "m2"), settings.now().models.map { it.id.value })
    }

    @Test
    fun `an invalid model is not saved`() = runTest {
        val settings = open()
        settings.saveProvider(testProvider())

        assertRejected { settings.saveModel(testModel(tokenLimit = 0)) }

        assertEquals(emptyList<SavedModel>(), settings.now().models)
    }

    @Test
    fun `a model with no saved provider is not saved`() = runTest {
        val settings = open()

        assertRejected { settings.saveModel(testModel()) }

        assertEquals(emptyList<SavedModel>(), settings.now().models)
    }

    @Test
    fun `a model with an effort its provider's type lacks is not saved`() = runTest {
        val settings = open()
        settings.saveProvider(testProvider(type = ProviderType.CLAUDE))

        assertRejected { settings.saveModel(testModel(effort = Effort.MINIMAL)) }

        assertEquals(emptyList<SavedModel>(), settings.now().models)
    }

    @Test
    fun `a model's provider cannot change`() = runTest {
        val settings = openWithProviderAndModel()
        settings.saveProvider(testProvider(id = "p2"))
        val before = settings.now()

        assertRejected { settings.saveModel(testModel(providerId = "p2")) }

        assertEquals(before, settings.now())
        assertEquals(before, open().now())
    }

    // The default model

    @Test
    fun `the first saved model becomes the default`() = runTest {
        val settings = openWithProviderAndModel()
        settings.saveModel(testModel(id = "m2"))

        assertEquals(SavedModelId("m1"), settings.now().defaultModelId)
    }

    @Test
    fun `the user can choose another default`() = runTest {
        val settings = openWithProviderAndModel()
        settings.saveModel(testModel(id = "m2"))

        settings.chooseDefaultModel(SavedModelId("m2"))

        assertEquals(SavedModelId("m2"), settings.now().defaultModelId)
    }

    @Test
    fun `a model that is not saved cannot be the default`() = runTest {
        val settings = openWithProviderAndModel()

        assertRejected { settings.chooseDefaultModel(SavedModelId("other")) }

        assertEquals(SavedModelId("m1"), settings.now().defaultModelId)
    }

    @Test
    fun `deleting the default leaves none, even after another model is saved`() = runTest {
        val settings = openWithProviderAndModel()
        settings.saveModel(testModel(id = "m2"))

        settings.deleteModel(SavedModelId("m1"))
        settings.saveModel(testModel(id = "m3"))

        assertEquals(listOf("m2", "m3"), settings.now().models.map { it.id.value })
        assertEquals(null, settings.now().defaultModelId)
    }

    @Test
    fun `deleting another model keeps the default`() = runTest {
        val settings = openWithProviderAndModel()
        settings.saveModel(testModel(id = "m2"))

        settings.deleteModel(SavedModelId("m2"))

        assertEquals(SavedModelId("m1"), settings.now().defaultModelId)
    }

    @Test
    fun `deleting the provider of the default leaves no default`() = runTest {
        val settings = openWithProviderAndModel()

        settings.deleteProvider(ProviderId("p1"))

        assertEquals(null, settings.now().defaultModelId)
    }

    // The file

    @Test
    fun `an unreadable file is set aside and settings start over`() = runTest {
        folder.mkdirs()
        file.writeText("not json")

        val snapshot = open().now()

        assertEquals(SettingsSnapshot(startedOver = true), snapshot)
        assertEquals("not json", File(folder, "settings-unreadable-1.json").readText())
        assertFalse(file.exists())
    }

    @Test
    fun `a file that the disk cannot read is not set aside`() = runTest {
        makeFileUnreadable()

        assertReadFails { open().now() }

        assertTrue(file.isDirectory)
        assertFalse(File(folder, "settings-unreadable-1.json").exists())
    }

    @Test
    fun `after a failed read, the settings load once the disk can read them`() = runTest {
        val saved = openWithProviderAndModel().now()
        val goodFile = File(temp.root, "good.json")
        assertTrue(file.renameTo(goodFile))
        makeFileUnreadable()
        val settings = open()
        assertReadFails { settings.now() }

        assertTrue(file.delete())
        assertTrue(goodFile.renameTo(file))

        assertEquals(saved, settings.now())
    }

    @Test
    fun `a file from a newer version is set aside`() = runTest {
        open().saveProvider(testProvider())
        file.writeText(file.readText().replace("\"version\":1", "\"version\":2"))

        assertEquals(SettingsSnapshot(startedOver = true), open().now())
    }

    @Test
    fun `startedOver lasts across restarts until something is saved`() = runTest {
        folder.mkdirs()
        file.writeText("not json")
        open().now()

        val restarted = open()
        assertTrue(restarted.now().startedOver)
        restarted.saveProvider(testProvider())

        assertFalse(restarted.now().startedOver)
        assertFalse(open().now().startedOver)
    }

    @Test
    fun `a second unreadable file does not replace the first`() = runTest {
        folder.mkdirs()
        listOf("first", "second").forEach {
            file.writeText(it)
            open().now()
        }

        assertEquals("first", File(folder, "settings-unreadable-1.json").readText())
        assertEquals("second", File(folder, "settings-unreadable-2.json").readText())
    }

    @Test
    fun `a save that fails partway keeps the old file and settings`() = runTest {
        val settings = openWithProviderAndModel()
        val before = settings.now()
        blockTempFile()

        assertSaveFails { settings.saveProvider(testProvider(name = "Renamed")) }

        assertEquals(before, settings.now())
        assertEquals(before, open().now())
    }

    @Test
    fun `a temp file left by a crash is ignored and replaced`() = runTest {
        openWithProviderAndModel()
        File(folder, "settings.json.tmp").writeText("{\"version\":1,\"prov")

        val settings = open()
        assertEquals(listOf(testModel()), settings.now().models)
        settings.saveModel(testModel(name = "Renamed"))

        assertEquals(listOf(testModel(name = "Renamed")), open().now().models)
    }

    private fun TestScope.open() =
        FileLlmSettings(folder, vault, StandardTestDispatcher(testScheduler))

    private suspend fun TestScope.openWithProviderAndModel() =
        open().apply {
            saveProvider(testProvider())
            saveModel(testModel())
        }

    private suspend fun TestScope.openWithKey() =
        open().apply {
            saveProvider(testProvider())
            vault.write(p1, "example.com", "made-up-key")
        }

    private suspend fun assertSaveFails(action: suspend () -> Unit) {
        try {
            action()
        } catch (_: IOException) {
            return
        }
        fail("The save should have failed")
    }

    private suspend fun assertReadFails(action: suspend () -> Unit) {
        try {
            action()
        } catch (_: IOException) {
            return
        }
        fail("The read should have failed")
    }

    /** A folder in the file's place is one thing that the disk cannot read. */
    private fun makeFileUnreadable() {
        file.mkdirs()
    }

    private suspend fun LlmSettings.now() = snapshots.first()

    /** Puts a folder where the temp file goes, so a save fails before it replaces anything. */
    private fun blockTempFile() {
        File(folder, "settings.json.tmp/full").mkdirs()
    }
}
