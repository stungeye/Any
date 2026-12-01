package com.stungeye.llm

import org.junit.Assert.assertEquals
import org.junit.Test

class ProviderTest {

    @Test
    fun `problems with a valid provider is empty`() {
        assertEquals(emptySet<ProviderProblem>(), testProvider().problems())
    }

    @Test
    fun `problems with a port is empty`() {
        val provider = testProvider(baseUrl = "https://example.com:8443/v1")

        assertEquals(emptySet<ProviderProblem>(), provider.problems())
    }

    @Test
    fun `problems with a blank name says so`() {
        assertEquals(setOf(ProviderProblem.NAME_EMPTY), testProvider(name = " ").problems())
    }

    @Test
    fun `problems with a blank base URL says so`() {
        assertUrlProblem(ProviderProblem.BASE_URL_EMPTY, " ")
    }

    @Test
    fun `problems with plain HTTP says not HTTPS`() {
        assertUrlProblem(ProviderProblem.BASE_URL_NOT_HTTPS, "http://example.com/v1")
    }

    @Test
    fun `problems with no scheme says not HTTPS`() {
        assertUrlProblem(ProviderProblem.BASE_URL_NOT_HTTPS, "example.com/v1")
    }

    @Test
    fun `problems with no host says not HTTPS`() {
        assertUrlProblem(ProviderProblem.BASE_URL_NOT_HTTPS, "https:///v1")
    }

    @Test
    fun `problems with a space says not HTTPS`() {
        assertUrlProblem(ProviderProblem.BASE_URL_NOT_HTTPS, "https://example.com/v 1")
    }

    @Test
    fun `problems with a port out of range says not HTTPS`() {
        assertUrlProblem(ProviderProblem.BASE_URL_NOT_HTTPS, "https://example.com:65536/v1")
    }

    @Test
    fun `problems with a user name says it has extras`() {
        assertUrlProblem(ProviderProblem.BASE_URL_HAS_EXTRAS, "https://user:pass@example.com/v1")
    }

    @Test
    fun `problems with a query says it has extras`() {
        assertUrlProblem(ProviderProblem.BASE_URL_HAS_EXTRAS, "https://example.com/v1?key=abc")
    }

    @Test
    fun `problems with a fragment says it has extras`() {
        assertUrlProblem(ProviderProblem.BASE_URL_HAS_EXTRAS, "https://example.com/v1#abc")
    }

    @Test
    fun `problems lists every problem`() {
        assertEquals(
            setOf(ProviderProblem.NAME_EMPTY, ProviderProblem.BASE_URL_EMPTY),
            testProvider(name = "", baseUrl = "").problems(),
        )
    }

    private fun assertUrlProblem(expected: ProviderProblem, baseUrl: String) {
        assertEquals(setOf(expected), testProvider(baseUrl = baseUrl).problems())
    }
}
