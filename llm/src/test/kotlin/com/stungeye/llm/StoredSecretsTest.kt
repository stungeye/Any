package com.stungeye.llm

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StoredSecretsTest {

    private val vault = FakeKeyVault()

    @Test
    fun `save replaces the secret, and leaves the others`() = runTest {
        val secrets = secrets()
        secrets.save("a", "old-made-up-secret")
        secrets.save("b", "made-up-secret-b")

        secrets.save("a", "made-up-secret-a")

        assertEquals("made-up-secret-a", secrets.read("a"))
        assertEquals("made-up-secret-b", secrets.read("b"))
    }

    @Test
    fun `save with a blank secret throws, and keeps the old one`() = runTest {
        val secrets = secrets()
        secrets.save("a", "made-up-secret")

        val thrown = runCatching { secrets.save("a", " \n") }.exceptionOrNull()

        assertTrue("$thrown", thrown is IllegalArgumentException)
        assertEquals("made-up-secret", secrets.read("a"))
    }

    @Test
    fun `delete leaves the other secrets`() = runTest {
        val secrets = secrets()
        secrets.save("a", "made-up-secret-a")
        secrets.save("b", "made-up-secret-b")

        secrets.delete("a")

        assertNull(secrets.read("a"))
        assertEquals("made-up-secret-b", secrets.read("b"))
    }

    // Partway through a save, the new AES key cannot decrypt the old file.
    @Test
    fun `read during a save waits for it, and gives the new secret`() = runBlocking {
        val secrets = StoredSecrets(vault, Dispatchers.IO)
        val writing = CountDownLatch(1)
        val reading = CountDownLatch(1)
        vault.beforeWrite = {
            writing.countDown()
            // A read that does not wait gets here well within this time, and finds no secret.
            reading.await(500, TimeUnit.MILLISECONDS)
        }
        vault.beforeRead = { reading.countDown() }

        val save = launch(Dispatchers.IO) { secrets.save("a", "made-up-secret") }
        assertTrue(writing.await(5, TimeUnit.SECONDS))
        val read = secrets.read("a")
        save.join()

        assertEquals("made-up-secret", read)
    }

    private fun TestScope.secrets() = StoredSecrets(vault, StandardTestDispatcher(testScheduler))
}
