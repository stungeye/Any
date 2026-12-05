package com.stungeye.any.testing

import com.stungeye.llm.ProviderId
import com.stungeye.llm.SavedModelId
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The fake keeps the library's rules, so app tests that pass on it pass on the real one. */
class FakeLlmTest {

    private val llm = FakeLlm()

    @Test
    fun deletingTheDefault_leavesNone_evenAfterAnotherModelIsSaved() = runTest {
        llm.add(testProvider())
        llm.settings.saveModel(testModel(id = "m1"))
        llm.settings.saveModel(testModel(id = "m2"))

        llm.settings.deleteModel(SavedModelId("m1"))
        llm.settings.saveModel(testModel(id = "m3"))

        assertEquals(listOf("m2", "m3"), llm.snapshot.value.models.map { it.id.value })
        assertNull(llm.snapshot.value.defaultModelId)
    }

    @Test
    fun theFirstSavedModel_becomesTheDefault() = runTest {
        llm.add(testProvider())

        llm.settings.saveModel(testModel(id = "m1"))
        llm.settings.saveModel(testModel(id = "m2"))

        assertEquals(SavedModelId("m1"), llm.snapshot.value.defaultModelId)
    }

    // OkHttp reads a host with an underscore, where java.net.URI reads none.
    @Test
    fun aNewHostWithAnUnderscore_losesTheKey() = runTest {
        llm.add(testProvider(baseUrl = "https://old_host.example.com/v1"), key = TEST_KEY)

        llm.settings.saveProvider(testProvider(baseUrl = "https://new_host.example.com/v1"))

        assertNull(llm.savedKeys[ProviderId("p1")])
    }

    @Test
    fun theSameHostWithAnUnderscore_inOtherCase_keepsTheKey() = runTest {
        llm.add(testProvider(baseUrl = "https://my_host.example.com/v1"), key = TEST_KEY)

        llm.settings.saveProvider(testProvider(baseUrl = "https://MY_HOST.example.com/v2"))

        assertEquals(TEST_KEY, llm.savedKeys[ProviderId("p1")])
    }
}
