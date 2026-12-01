package com.stungeye.llm

import org.junit.Assert.assertEquals
import org.junit.Test

class SavedModelTest {

    @Test
    fun `problems with a valid model is empty`() {
        assertEquals(emptySet<SavedModelProblem>(), testModel(tokenLimit = 1).problems())
    }

    @Test
    fun `problems with a blank name says so`() {
        assertEquals(setOf(SavedModelProblem.NAME_EMPTY), testModel(name = " ").problems())
    }

    @Test
    fun `problems with a blank provider model ID says so`() {
        assertEquals(
            setOf(SavedModelProblem.PROVIDER_MODEL_ID_EMPTY),
            testModel(providerModelId = " ").problems(),
        )
    }

    @Test
    fun `problems with a token limit of 0 says so`() {
        assertEquals(
            setOf(SavedModelProblem.TOKEN_LIMIT_NOT_POSITIVE),
            testModel(tokenLimit = 0).problems(),
        )
    }
}
