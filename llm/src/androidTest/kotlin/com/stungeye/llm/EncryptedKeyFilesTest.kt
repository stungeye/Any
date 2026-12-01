package com.stungeye.llm

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyInfo
import android.security.keystore.KeyProperties
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class EncryptedKeyFilesTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val folder = File(context.cacheDir, "keys")
    private val keys = EncryptedKeyFiles(folder, KeystoreCipher())

    @Before
    @After
    fun clear() {
        folder.deleteRecursively()
        aliases().forEach { keystore().deleteEntry(it) }
    }

    // Core rule: keys are stored encrypted

    @Test
    fun write_storesOneFile_thatDoesNotContainTheKey() {
        keys.write(P1, HOST, KEY)

        val stored = onlyFile().readBytes()
        assertFalse(String(stored, Charsets.ISO_8859_1).contains(KEY))
    }

    @Test
    fun write_twice_storesDifferentBytes() {
        keys.write(P1, HOST, KEY)
        val first = onlyFile().readBytes().toList()

        keys.write(P1, HOST, KEY)

        assertNotEquals(first, onlyFile().readBytes().toList())
    }

    @Test
    fun keystoreKey_isAes256Gcm_andCannotBeExported() {
        keys.write(P1, HOST, KEY)

        val secretKey = keystore().getKey(EncryptedKeyFiles.keystoreAliasOf(P1), null) as SecretKey
        val info =
            SecretKeyFactory.getInstance(secretKey.algorithm, "AndroidKeyStore")
                .getKeySpec(secretKey, KeyInfo::class.java) as KeyInfo
        assertEquals("AES", secretKey.algorithm)
        assertEquals(256, info.keySize)
        assertEquals(listOf(KeyProperties.BLOCK_MODE_GCM), info.blockModes.toList())
        assertNull(secretKey.encoded)
    }

    // Saving and reading back

    @Test
    fun read_afterARestart_returnsTheKey() {
        keys.write(P1, HOST, KEY)

        assertEquals(KEY, EncryptedKeyFiles(folder, KeystoreCipher()).read(P1, HOST))
    }

    @Test
    fun read_withNoKey_returnsNull() {
        assertNull(keys.read(P1, HOST))
    }

    @Test
    fun write_replacesTheKey() {
        keys.write(P1, HOST, KEY)

        keys.write(P1, HOST, OTHER_KEY)

        assertEquals(OTHER_KEY, keys.read(P1, HOST))
    }

    @Test
    fun write_forAnotherProvider_keepsTheFirstKey() {
        keys.write(P1, HOST, KEY)

        keys.write(P2, HOST, OTHER_KEY)

        assertEquals(KEY, keys.read(P1, HOST))
        assertEquals(OTHER_KEY, keys.read(P2, HOST))
    }

    @Test
    fun write_withAnIdLikeAPath_staysInTheFolder() {
        val id = ProviderId("../../outside/id")

        keys.write(id, HOST, KEY)

        assertEquals(1, files().size)
        assertEquals(KEY, keys.read(id, HOST))
    }

    @Test
    fun delete_deletesOnlyThatKey() {
        keys.write(P1, HOST, KEY)
        keys.write(P2, HOST, OTHER_KEY)

        keys.delete(P1)

        assertNull(keys.read(P1, HOST))
        assertEquals(OTHER_KEY, keys.read(P2, HOST))
        assertEquals(1, files().size)
    }

    @Test
    fun delete_alsoDeletesWhatACrashLeft() {
        keys.write(P1, HOST, KEY)
        val file = onlyFile()
        file.copyTo(tempFileOf(file))

        keys.delete(P1)

        assertEquals(emptyList<File>(), files())
    }

    // One AES key for each provider

    @Test
    fun write_forTwoProviders_makesAnAesKeyForEach() {
        keys.write(P1, HOST, KEY)
        keys.write(P2, HOST, OTHER_KEY)

        val expected = setOf(P1, P2).map { EncryptedKeyFiles.keystoreAliasOf(it) }.toSet()
        assertEquals(2, expected.size)
        assertEquals(expected, aliases().toSet())
    }

    @Test
    fun write_again_makesAFreshAesKey() {
        keys.write(P1, HOST, KEY)
        val file = onlyFile()
        val oldBytes = file.readBytes()
        keys.write(P1, HOST, OTHER_KEY)

        file.writeBytes(oldBytes)

        assertNull(keys.read(P1, HOST))
    }

    @Test
    fun write_withAnUnusableAesKey_keepsTheOtherProvidersKey() {
        keys.write(P2, HOST, OTHER_KEY)
        putUnusableKeystoreKey()

        keys.write(P1, HOST, KEY)

        assertEquals(OTHER_KEY, keys.read(P2, HOST))
    }

    @Test
    fun write_again_keepsTheOtherProvidersKey() {
        keys.write(P1, HOST, KEY)
        keys.write(P2, HOST, OTHER_KEY)

        keys.write(P1, HOST, KEY)

        assertEquals(OTHER_KEY, keys.read(P2, HOST))
    }

    @Test
    fun delete_deletesOnlyThatProvidersAesKey() {
        keys.write(P1, HOST, KEY)
        keys.write(P2, HOST, OTHER_KEY)

        keys.delete(P1)

        assertEquals(listOf(EncryptedKeyFiles.keystoreAliasOf(P2)), aliases())
    }

    @Test
    fun delete_withNoKey_doesNothing() {
        keys.delete(P1)

        assertEquals(emptyList<String>(), aliases())
    }

    // What counts as no key

    @Test
    fun read_withAnotherHost_returnsNull() {
        keys.write(P1, HOST, KEY)

        assertNull(keys.read(P1, "other.example.com"))
    }

    @Test
    fun read_withAnotherProvidersFile_returnsNull() {
        keys.write(P1, HOST, KEY)
        val p1File = onlyFile()
        keys.write(P2, HOST, OTHER_KEY)
        p1File.copyTo(files().single { it != p1File }, overwrite = true)

        assertNull(keys.read(P2, HOST))
    }

    @Test
    fun read_withAChangedByte_returnsNull() {
        keys.write(P1, HOST, KEY)
        val file = onlyFile()
        val bytes = file.readBytes()
        bytes[bytes.lastIndex] = (bytes.last() + 1).toByte()
        file.writeBytes(bytes)

        assertNull(keys.read(P1, HOST))
    }

    @Test
    fun read_withAFileCutShort_returnsNull() {
        keys.write(P1, HOST, KEY)
        val file = onlyFile()
        val bytes = file.readBytes()

        // Empty, inside the IV, all of the IV, inside the tag, and one byte short.
        listOf(0, 5, 12, 20, bytes.size - 1).forEach { size ->
            file.writeBytes(bytes.copyOf(size))
            assertNull("$size bytes", keys.read(P1, HOST))
        }
    }

    @Test
    fun read_withAFileThatTheDiskCannotRead_returnsNull() {
        keys.write(P1, HOST, KEY)
        val file = onlyFile()
        file.delete()
        // A folder in the file's place is one thing that cannot be read.
        file.mkdirs()

        assertNull(keys.read(P1, HOST))
    }

    @Test
    fun read_withTheKeystoreKeyLost_returnsNull() {
        keys.write(P1, HOST, KEY)
        loseKeystoreKey()

        assertNull(keys.read(P1, HOST))
    }

    @Test
    fun write_withTheKeystoreKeyLost_savesAgain() {
        keys.write(P1, HOST, KEY)
        loseKeystoreKey()

        keys.write(P1, HOST, OTHER_KEY)

        assertEquals(OTHER_KEY, keys.read(P1, HOST))
    }

    @Test
    fun read_withAnUnusableKeystoreKey_returnsNull() {
        keys.write(P1, HOST, KEY)
        putUnusableKeystoreKey()

        assertNull(keys.read(P1, HOST))
    }

    @Test
    fun write_withAnUnusableKeystoreKey_savesAgain() {
        putUnusableKeystoreKey()

        keys.write(P1, HOST, KEY)

        assertEquals(KEY, keys.read(P1, HOST))
    }

    private fun files(): List<File> = folder.listFiles().orEmpty().toList()

    private fun onlyFile(): File = files().single()

    private fun keystore() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun aliases(): List<String> =
        keystore().aliases().toList().filter { it.startsWith("com.stungeye.llm.") }

    private fun loseKeystoreKey() = keystore().deleteEntry(EncryptedKeyFiles.keystoreAliasOf(P1))

    /** A key that may sign but not encrypt: the nearest a test gets to a broken one. */
    private fun putUnusableKeystoreKey() {
        val spec =
            KeyGenParameterSpec.Builder(
                    EncryptedKeyFiles.keystoreAliasOf(P1),
                    KeyProperties.PURPOSE_SIGN,
                )
                .build()
        KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, "AndroidKeyStore").run {
            init(spec)
            generateKey()
        }
    }

    private companion object {
        const val HOST = "example.com"
        const val KEY = "made-up-key-1234567890"
        const val OTHER_KEY = "another-made-up-key"
        val P1 = ProviderId("p1")
        val P2 = ProviderId("p2")
    }
}
