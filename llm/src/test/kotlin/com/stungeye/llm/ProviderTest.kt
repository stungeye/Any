package com.stungeye.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
    fun `a host with an underscore has no problems and is the whole host`() {
        val provider = testProvider(baseUrl = "https://my_host.example.com/v1")

        assertEquals(emptySet<ProviderProblem>(), provider.problems())
        assertEquals("my_host.example.com", provider.host)
    }

    @Test
    fun `an IPv6 host is as OkHttp reads it`() {
        val provider = testProvider(baseUrl = "https://[0:0:0:0:0:0:0:1]:8443/v1")

        assertEquals(emptySet<ProviderProblem>(), provider.problems())
        assertEquals("::1", provider.host)
    }

    @Test
    fun `a call goes to the host its key is tied to`() {
        val baseUrls =
            listOf(
                "https://my_host.example.com/v1",
                "https://[0:0:0:0:0:0:0:1]:8443/v1",
                "https://[::ffff:127.0.0.1]/v1",
                "https://EXAMPLE.com./v1/",
                "https://%65xample.com/v1",
                "https://ex%C3%A4mple.com/v1",
            )
        for (baseUrl in baseUrls) {
            val provider = testProvider(baseUrl = baseUrl)

            assertEquals(baseUrl, emptySet<ProviderProblem>(), provider.problems())
            assertNotNull(baseUrl, provider.host)
            assertEquals(baseUrl, provider.host, provider.callUrl("chat/completions")?.host)
        }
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
    fun `problems with no slashes after the scheme says not HTTPS`() {
        assertUrlProblem(ProviderProblem.BASE_URL_NOT_HTTPS, "https:example.com/v1")
    }

    @Test
    fun `problems with no host says unusable`() {
        assertUrlProblem(ProviderProblem.BASE_URL_UNUSABLE, "https:///v1")
    }

    @Test
    fun `problems with a space says unusable`() {
        assertUrlProblem(ProviderProblem.BASE_URL_UNUSABLE, "https://example.com/v 1")
    }

    @Test
    fun `problems with a port out of range says unusable`() {
        assertUrlProblem(ProviderProblem.BASE_URL_UNUSABLE, "https://example.com:65536/v1")
    }

    @Test
    fun `problems with port 0 says unusable`() {
        assertUrlProblem(ProviderProblem.BASE_URL_UNUSABLE, "https://example.com:0/v1")
    }

    @Test
    fun `problems with a user name and port 0 says it has extras`() {
        assertUrlProblem(ProviderProblem.BASE_URL_HAS_EXTRAS, "https://user@example.com:0/v1")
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
