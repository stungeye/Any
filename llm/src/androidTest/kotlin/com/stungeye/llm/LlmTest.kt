package com.stungeye.llm

import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LlmTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val folder = File(context.filesDir, "llm")
    private val keyFolder = File(context.noBackupFilesDir, "llm")
    private val provider =
        Provider(ProviderId.random(), "Claude", ProviderType.CLAUDE, "https://example.com/v1")

    @Before
    @After
    fun deleteAll() {
        folder.deleteRecursively()
        keyFolder.deleteRecursively()
    }

    @Test
    fun settings_areStoredInFilesDir_andReload() = runBlocking {
        Llm(context).settings.saveProvider(provider)

        assertTrue(File(folder, "settings.json").isFile)
        assertEquals(listOf(provider), Llm(context).settings.snapshots.first().providers)
    }

    // Core rule: keys are stored encrypted

    @Test
    fun savingAKey_changesFilesOnlyInTheNoBackupFolder() = runBlocking {
        val llm = Llm(context)
        llm.settings.saveProvider(provider)
        val before = dataFiles()

        llm.keys.save(provider.id, KEY)

        val changed =
            dataFiles()
                .filter { (file, content) -> before[file] != content }
                // Android itself writes here, at any time.
                .filterKeys { !it.startsWith(context.codeCacheDir) }
                .keys
        assertEquals(listOf(keyFolder), changed.map { it.parentFile })
    }

    @Test
    fun savingAKey_leavesItInNoFile() = runBlocking {
        val llm = Llm(context)
        llm.settings.saveProvider(provider)

        llm.keys.save(provider.id, KEY)

        assertTrue(llm.keys.has(provider.id))
        assertEquals(emptyList<File>(), dataFiles().filterValues { KEY in it }.keys.toList())
    }

    @Test
    fun keys_lastAcrossRestarts() = runBlocking {
        val llm = Llm(context)
        llm.settings.saveProvider(provider)
        llm.keys.save(provider.id, KEY)

        assertTrue(Llm(context).keys.has(provider.id))
    }

    // Every name here is written out, because changing any of them loses every saved key.
    @Test
    fun aKeySavedByAnEarlierVersion_isStillThere() = runBlocking {
        val llm = Llm(context)
        llm.settings.saveProvider(provider.copy(id = ProviderId("p1")))
        val hash = "f64551fcd6f07823cb87971cfb91446425da18286b3ab1ef935e0cbd7a69f68a"
        val encrypted =
            KeystoreCipher()
                .encrypt(
                    "com.stungeye.llm.api-key.$hash",
                    KEY.toByteArray(),
                    "example.com\np1".toByteArray(),
                )
        File(context.noBackupFilesDir, "llm").mkdirs()
        File(context.noBackupFilesDir, "llm/$hash").writeBytes(encrypted)

        assertTrue(llm.keys.has(ProviderId("p1")))
    }

    @Test
    fun changingTheHost_deletesTheKeyFile() = runBlocking {
        val llm = Llm(context)
        llm.settings.saveProvider(provider)
        llm.keys.save(provider.id, KEY)

        llm.settings.saveProvider(provider.copy(baseUrl = "https://other.example.com/v1"))

        assertFalse(llm.keys.has(provider.id))
        assertEquals(emptyList<File>(), keyFolder.listFiles().orEmpty().toList())
    }

    /** Every file the app has stored, with its content one character per byte. */
    private fun dataFiles(): Map<File, String> =
        context.dataDir
            .walk()
            .filter { it.isFile }
            .associateWith { it.readText(Charsets.ISO_8859_1) }

    private companion object {
        const val KEY = "made-up-key-1234567890"
    }
}
