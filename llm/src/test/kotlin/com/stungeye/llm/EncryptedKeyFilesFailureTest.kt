package com.stungeye.llm

import java.io.File
import java.io.IOException
import java.security.InvalidKeyException
import java.security.KeyStoreException
import java.security.ProviderException
import java.security.UnrecoverableKeyException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** What a device test cannot cause: a Keystore or a disk that fails. */
class EncryptedKeyFilesFailureTest {

    @get:Rule val temp = TemporaryFolder()

    private val folder by lazy { File(temp.root, "keys") }
    private val cipher = FakeKeyCipher()
    private val keys by lazy { EncryptedKeyFiles(folder, cipher) }

    /** IllegalStateException is what Android throws while the Keystore service restarts. */
    private val failures =
        listOf(
            IllegalStateException("made-up failure"),
            ProviderException("made-up failure"),
            KeyStoreException("made-up failure"),
            InvalidKeyException("made-up failure"),
            UnrecoverableKeyException("made-up failure"),
            IOException("made-up failure"),
        )

    @Test
    fun `write with a failing Keystore throws IOException that does not quote the key`() {
        failures.forEach { failure ->
            cipher.failure = failure

            val thrown = assertThrows(IOException::class.java) { keys.write(P1, HOST, KEY) }

            assertFalse(thrown.stackTraceToString().contains(KEY))
        }
    }

    @Test
    fun `write with a Keystore that fails before it makes an AES key loses no key`() {
        keys.write(P1, HOST, KEY)
        keys.write(P2, HOST, OTHER_KEY)

        failures.forEach { failure ->
            cipher.failure = failure
            assertThrows(IOException::class.java) { keys.write(P1, HOST, "a third made-up key") }
        }

        cipher.failure = null
        assertEquals(KEY, keys.read(P1, HOST))
        assertEquals(OTHER_KEY, keys.read(P2, HOST))
    }

    @Test
    fun `write with a Keystore that fails after it makes an AES key loses only that old key`() {
        keys.write(P1, HOST, KEY)
        keys.write(P2, HOST, OTHER_KEY)
        cipher.failureAfterNewAesKey = InvalidKeyException("made-up failure")

        assertThrows(IOException::class.java) { keys.write(P1, HOST, "a third made-up key") }

        assertNull(keys.read(P1, HOST))
        assertEquals(OTHER_KEY, keys.read(P2, HOST))
    }

    @Test
    fun `write after one that failed partway saves the key`() {
        keys.write(P1, HOST, KEY)
        cipher.failureAfterNewAesKey = InvalidKeyException("made-up failure")
        assertThrows(IOException::class.java) { keys.write(P1, HOST, OTHER_KEY) }
        cipher.failureAfterNewAesKey = null

        keys.write(P1, HOST, OTHER_KEY)

        assertEquals(OTHER_KEY, keys.read(P1, HOST))
    }

    @Test
    fun `write with a disk that fails loses only that provider's old key`() {
        keys.write(P1, HOST, KEY)
        val p1File = files().single()
        keys.write(P2, HOST, OTHER_KEY)
        // A folder where the temp file goes makes the write fail.
        File(tempFileOf(p1File), "full").mkdirs()

        assertThrows(IOException::class.java) { keys.write(P1, HOST, "a third made-up key") }

        assertNull(keys.read(P1, HOST))
        assertEquals(OTHER_KEY, keys.read(P2, HOST))
    }

    @Test
    fun `read with a failing Keystore returns null, and the key is back when it recovers`() {
        keys.write(P1, HOST, KEY)

        failures.forEach { failure ->
            cipher.failure = failure
            assertNull("$failure", keys.read(P1, HOST))
        }

        cipher.failure = null
        assertEquals(KEY, keys.read(P1, HOST))
    }

    @Test
    fun `delete with a failing Keystore still deletes the file`() {
        failures.forEach { failure ->
            cipher.failure = null
            keys.write(P1, HOST, KEY)
            cipher.failure = failure

            keys.delete(P1)

            assertEquals(emptyList<File>(), files())
        }
    }

    @Test
    fun `delete with a disk that fails throws, and keeps the AES key`() {
        keys.write(P1, HOST, KEY)
        val file = files().single()
        // A folder with something in it cannot be deleted like a file.
        file.delete()
        File(file, "full").mkdirs()

        assertThrows(IOException::class.java) { keys.delete(P1) }

        assertTrue(EncryptedKeyFiles.keystoreAliasOf(P1) in cipher.aliases)
    }

    private fun files(): List<File> = folder.listFiles().orEmpty().toList()

    private companion object {
        const val HOST = "example.com"
        const val KEY = "made-up-key"
        const val OTHER_KEY = "another-made-up-key"
        val P1 = ProviderId("p1")
        val P2 = ProviderId("p2")
    }
}
