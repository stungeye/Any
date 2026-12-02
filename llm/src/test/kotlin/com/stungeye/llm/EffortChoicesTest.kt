package com.stungeye.llm

import org.junit.Assert.assertEquals
import org.junit.Test

class EffortChoicesTest {

    @Test
    fun `Claude offers model default and low to max`() {
        assertEquals(
            listOf(
                Effort.MODEL_DEFAULT,
                Effort.LOW,
                Effort.MEDIUM,
                Effort.HIGH,
                Effort.XHIGH,
                Effort.MAX,
            ),
            ProviderType.CLAUDE.effortChoices,
        )
    }

    @Test
    fun `OpenAI-compatible offers every effort`() {
        assertEquals(Effort.entries, ProviderType.OPENAI_COMPATIBLE.effortChoices)
    }

    @Test
    fun `OpenRouter offers every effort`() {
        assertEquals(Effort.entries, ProviderType.OPENROUTER.effortChoices)
    }

    @Test
    fun `OpenAI offers every effort`() {
        assertEquals(Effort.entries, ProviderType.OPENAI.effortChoices)
    }

    @Test
    fun `Gemini offers model default and minimal to xhigh`() {
        assertEquals(
            listOf(
                Effort.MODEL_DEFAULT,
                Effort.MINIMAL,
                Effort.LOW,
                Effort.MEDIUM,
                Effort.HIGH,
                Effort.XHIGH,
            ),
            ProviderType.GEMINI.effortChoices,
        )
    }
}
