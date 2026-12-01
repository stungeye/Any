package com.stungeye.llm

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class StoredApiKeysTest {

    @get:Rule val temp = TemporaryFolder()

    private val vault = FakeKeyVault()

    @Test
    fun `save ties the key to the host of the saved provider`() = runTest {
        val keys = openWithProvider(baseUrl = "https://API.example.com:8443/v1")

        keys.save(p1, KEY)

        assertEquals(KEY, vault.read(p1, "api.example.com"))
    }

    @Test
    fun `save with a provider that is not saved is rejected, without quoting the key`() = runTest {
        val keys = openWithProvider()

        val error = assertRejected { keys.save(other, KEY) }

        assertFalse(error.toString().contains(KEY))
        assertFalse(vault.holdsKeyOf(other))
    }

    @Test
    fun `save with a blank key is rejected, and keeps the old key`() = runTest {
        val keys = openWithProvider()
        keys.save(p1, KEY)

        assertRejected { keys.save(p1, " \n") }

        assertEquals(KEY, vault.read(p1, HOST))
    }

    @Test
    fun `deleting the provider waits for a save, so no key is left behind`() = runTest {
        val settings = openSettings()
        settings.saveProvider(testProvider())
        vault.beforeWrite = {
            backgroundScope.launch { settings.deleteProvider(p1) }
            runCurrent()
        }

        StoredApiKeys(settings, vault).save(p1, KEY)
        runCurrent()

        assertEquals(emptyList<Provider>(), settings.snapshots.first().providers)
        assertFalse(vault.holdsKeyOf(p1))
    }

    @Test
    fun `has with a saved key is true`() = runTest {
        val keys = openWithProvider()
        keys.save(p1, KEY)

        assertTrue(keys.has(p1))
    }

    @Test fun `has with no key is false`() = runTest { assertFalse(openWithProvider().has(p1)) }

    @Test
    fun `has with a key tied to another host is false`() = runTest {
        val keys = openWithProvider()
        vault.write(p1, "other.example.com", KEY)

        assertFalse(keys.has(p1))
    }

    @Test
    fun `has with a provider that is not saved is false`() = runTest {
        val keys = openWithProvider()
        vault.write(other, HOST, KEY)

        assertFalse(keys.has(other))
    }

    @Test
    fun `has after a restart is true`() = runTest {
        openWithProvider().save(p1, KEY)

        assertTrue(StoredApiKeys(openSettings(), vault).has(p1))
    }

    @Test
    fun `delete deletes the key`() = runTest {
        val keys = openWithProvider()
        keys.save(p1, KEY)

        keys.delete(p1)

        assertNull(vault.read(p1, HOST))
    }

    private fun TestScope.openSettings() =
        FileLlmSettings(temp.root, vault, StandardTestDispatcher(testScheduler))

    private suspend fun TestScope.openWithProvider(baseUrl: String = "https://$HOST/v1"): ApiKeys {
        val settings = openSettings()
        settings.saveProvider(testProvider(baseUrl = baseUrl))
        return StoredApiKeys(settings, vault)
    }

    private companion object {
        const val HOST = "example.com"
        const val KEY = "made-up-key"
        val p1 = ProviderId("p1")
        val other = ProviderId("other")
    }
}
