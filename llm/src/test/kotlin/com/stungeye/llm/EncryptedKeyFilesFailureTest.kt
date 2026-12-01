package com.stungeye.llm

import java.io.File
import java.io.IOException
import java.security.ProviderException
import java.security.UnrecoverableKeyException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** What a device test cannot cause: a Keystore that fails, for good or only once. */
class EncryptedKeyFilesFailureTest {

    @get:Rule val temp = TemporaryFolder()
    @get:Rule val keystore = FakeAndroidKeystore()

    private val keys by lazy { EncryptedKeyFiles(File(temp.root, "keys"), KeystoreCipher()) }

    /** IllegalStateException is what Android throws while the Keystore service restarts. */
    private val failures =
        listOf(
            IllegalStateException("made-up failure"),
            ProviderException("made-up failure"),
            java.security.KeyStoreException("made-up failure"),
            IOException("made-up failure"),
        )

    @Test
    fun `write with a failing Keystore throws IOException that does not quote the key`() {
        failures.forEach { failure ->
            keystore.beforeGetKey = { throw failure }

            val thrown = assertThrows(IOException::class.java) { keys.write(ID, HOST, KEY) }

            assertFalse(thrown.stackTraceToString().contains(KEY))
        }
    }

    @Test
    fun `write with a failing Keystore keeps the old key`() {
        keys.write(ID, HOST, KEY)
        keystore.beforeGetKey = { throw failures.first() }

        runCatching { keys.write(ID, HOST, "another-made-up-key") }

        keystore.beforeGetKey = {}
        assertEquals(KEY, keys.read(ID, HOST))
    }

    @Test
    fun `read with a failing Keystore returns null, and the key is back when it recovers`() {
        keys.write(ID, HOST, KEY)

        failures.forEach { failure ->
            keystore.beforeGetKey = { throw failure }
            assertNull("$failure", keys.read(ID, HOST))
        }

        keystore.beforeGetKey = {}
        assertEquals(KEY, keys.read(ID, HOST))
    }

    /** A new Keystore key would lose every other provider's key, and this fake cannot make one. */
    @Test
    fun `write with a Keystore key that fails once tries it again before it makes a new one`() {
        var uses = 0
        keystore.beforeGetKey = { if (uses++ == 0) throw UnrecoverableKeyException("made-up") }

        keys.write(ID, HOST, KEY)

        assertEquals(KEY, keys.read(ID, HOST))
    }

    private companion object {
        const val HOST = "example.com"
        const val KEY = "made-up-key"
        val ID = ProviderId("p1")
    }
}
