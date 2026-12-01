package com.stungeye.llm

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class EncryptedKeyFilesTest {

    @get:Rule val temp = TemporaryFolder()

    @Test
    fun `write authenticates both the host and the ID of the provider`() {
        val cipher = FakeKeyCipher()
        val keys = EncryptedKeyFiles(temp.root, cipher)

        keys.write(ProviderId("p1"), "example.com", "made-up-key")
        keys.write(ProviderId("p2"), "example.com", "made-up-key")
        keys.write(ProviderId("p1"), "other.example.com", "made-up-key")

        assertEquals(3, cipher.contexts.toSet().size)
    }
}
