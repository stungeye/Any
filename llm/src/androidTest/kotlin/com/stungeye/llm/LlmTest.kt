package com.stungeye.llm

import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.security.KeyStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LlmTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val folder = File(context.filesDir, "llm")
    private val keyFolder = File(context.noBackupFilesDir, "llm")
    private val secretFolder = File(context.noBackupFilesDir, "llm-secrets")
    private val provider =
        Provider(ProviderId.random(), "Claude", ProviderType.CLAUDE, "https://example.com/v1")

    @Before
    @After
    fun deleteAll() {
        folder.deleteRecursively()
        keyFolder.deleteRecursively()
        secretFolder.deleteRecursively()
        secretAliases().forEach { keystore().deleteEntry(it) }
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

        assertEquals(listOf(keyFolder), filesChangedSince(before).map { it.parentFile })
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

    // The caller's own secrets. Core rule: tokens are stored encrypted

    @Test
    fun savingASecret_changesFilesOnlyInItsOwnNoBackupFolder() = runBlocking {
        val llm = Llm(context)
        val before = dataFiles()

        llm.secrets.save(NAME, SECRET)

        assertEquals(listOf(secretFolder), filesChangedSince(before).map { it.parentFile })
    }

    @Test
    fun savingASecret_leavesItInNoFile() = runBlocking {
        val llm = Llm(context)

        llm.secrets.save(NAME, SECRET)

        assertEquals(SECRET, llm.secrets.read(NAME))
        assertEquals(emptyList<File>(), dataFiles().filterValues { SECRET in it }.keys.toList())
    }

    @Test
    fun secrets_lastAcrossRestarts() = runBlocking {
        Llm(context).secrets.save(NAME, SECRET)

        assertEquals(SECRET, Llm(context).secrets.read(NAME))
    }

    @Test
    fun deletingASecret_deletesItsFileAndItsAesKey() = runBlocking {
        val llm = Llm(context)
        llm.secrets.save(NAME, SECRET)
        assertEquals(1, secretAliases().size)

        llm.secrets.delete(NAME)

        assertNull(llm.secrets.read(NAME))
        assertEquals(emptyList<File>(), secretFolder.listFiles().orEmpty().toList())
        assertEquals(emptyList<String>(), secretAliases())
    }

    @Test
    fun aProvidersKey_cannotBeReadAsASecret_evenFromItsFile() = runBlocking {
        val llm = Llm(context)
        llm.settings.saveProvider(provider)
        llm.keys.save(provider.id, KEY)
        assertNull(llm.secrets.read(provider.id.value))

        // Once there is a secret with the provider's ID as its name, swap in the key's file.
        llm.secrets.save(provider.id.value, SECRET)
        keyFolder.onlyFile().copyTo(secretFolder.onlyFile(), overwrite = true)

        assertNull(llm.secrets.read(provider.id.value))
    }

    @Test
    fun aSecret_cannotBeUsedAsAProvidersKey_evenFromItsFile() = runBlocking {
        val llm = Llm(context)
        llm.settings.saveProvider(provider)
        llm.secrets.save(provider.id.value, SECRET)
        assertFalse(llm.keys.has(provider.id))

        llm.keys.save(provider.id, KEY)
        secretFolder.onlyFile().copyTo(keyFolder.onlyFile(), overwrite = true)

        assertFalse(llm.keys.has(provider.id))
    }

    @Test
    fun deletingASecret_keepsAProvidersKeyWithTheSameName() = runBlocking {
        val llm = Llm(context)
        llm.settings.saveProvider(provider)
        llm.keys.save(provider.id, KEY)
        llm.secrets.save(provider.id.value, SECRET)

        llm.secrets.delete(provider.id.value)

        assertTrue(llm.keys.has(provider.id))
    }

    private fun File.onlyFile(): File = listFiles().orEmpty().single()

    private fun keystore() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun secretAliases(): List<String> =
        keystore().aliases().toList().filter { it.startsWith("com.stungeye.llm.secret.") }

    private fun filesChangedSince(before: Map<File, String>): List<File> =
        dataFiles()
            .filter { (file, content) -> before[file] != content }
            // Android itself writes here, at any time.
            .filterKeys { !it.startsWith(context.codeCacheDir) }
            .keys
            .toList()

    /** Every file the app has stored, with its content one character per byte. */
    private fun dataFiles(): Map<File, String> =
        context.dataDir
            .walk()
            .filter { it.isFile }
            .associateWith { it.readText(Charsets.ISO_8859_1) }

    private companion object {
        const val KEY = "made-up-key-1234567890"
        const val NAME = "made-up-name"
        const val SECRET = "made-up-secret-1234567890"
    }
}
