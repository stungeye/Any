package com.stungeye.llm

import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LlmTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val folder = File(context.filesDir, "llm")

    @Before
    @After
    fun deleteSettings() {
        folder.deleteRecursively()
    }

    @Test
    fun settings_areStoredInFilesDir_andReload() = runBlocking {
        val provider =
            Provider(ProviderId.random(), "Claude", ProviderType.CLAUDE, "https://example.com/v1")

        Llm(context).settings.saveProvider(provider)

        assertTrue(File(folder, "settings.json").isFile)
        assertEquals(listOf(provider), Llm(context).settings.snapshots.first().providers)
    }
}
