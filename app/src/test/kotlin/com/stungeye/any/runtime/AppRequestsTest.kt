package com.stungeye.any.runtime

import com.stungeye.any.apps.AppId
import com.stungeye.any.apps.AssetReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppRequestsTest {

    private val assets = AssetReader { path ->
        when (path) {
            "any/pico.classless.min.css" -> "pico"
            "any/any.css" -> "layer"
            else -> error("No asset $path")
        }
    }

    private val requests = AppRequests(AppId("a1"), page = "<p>page</p>", assets)

    @Test
    fun origin_isTheAppsOwnHost() {
        assertEquals("https://a1.apps.any.stungeye.com", AppId("a1").origin)
    }

    // WebView asks in lower case. Serving "A1" there would share an origin with an app "a1".
    @Test
    fun answer_forAnIdWithCapitals_isNotFound() {
        val requests = AppRequests(AppId("A1"), page = "<p>page</p>", assets)

        assertEquals(NOT_FOUND, requests.answer("https://a1.apps.any.stungeye.com/"))
    }

    @Test
    fun pageUrl_isTheRootOfTheAppsOrigin() {
        assertEquals("https://a1.apps.any.stungeye.com/", requests.pageUrl)
    }

    @Test
    fun answer_forTheRoot_isThePage() {
        assertEquals(
            AppResponse(200, "text/html", "<p>page</p>"),
            requests.answer("https://a1.apps.any.stungeye.com/"),
        )
    }

    @Test
    fun answer_forTheRootWithAQuery_isThePage() {
        assertEquals(
            AppResponse(200, "text/html", "<p>page</p>"),
            requests.answer("https://a1.apps.any.stungeye.com/?from=link"),
        )
    }

    @Test
    fun answer_forTheBaseCss_isPicoThenAnysLayer() {
        assertEquals(
            AppResponse(200, "text/css", "pico\nlayer"),
            requests.answer("https://a1.apps.any.stungeye.com/any/base.css"),
        )
    }

    @Test
    fun answer_forAnyOtherPath_isNotFound() {
        assertEquals(NOT_FOUND, requests.answer("https://a1.apps.any.stungeye.com/app.js"))
    }

    @Test
    fun answer_forAnotherAppsHost_isNotFound() {
        assertEquals(NOT_FOUND, requests.answer("https://a2.apps.any.stungeye.com/"))
    }

    @Test
    fun answer_forAnOutsideHost_isNotFound() {
        assertEquals(NOT_FOUND, requests.answer("https://example.com/any/base.css"))
    }

    @Test
    fun answer_overPlainHttp_isNotFound() {
        assertEquals(NOT_FOUND, requests.answer("http://a1.apps.any.stungeye.com/"))
    }

    @Test
    fun answer_forABadUrl_isNotFound() {
        assertEquals(NOT_FOUND, requests.answer("https://a1.apps.any.stungeye.com/a b"))
    }

    @Test
    fun contentSecurityPolicy_allowsNoOutsideSource() {
        val local = setOf("'self'", "'none'", "'unsafe-inline'", "data:", "blob:", ORIGIN)

        val sources = policy().split(";").flatMap { it.trim().split(" ").drop(1) }

        assertEquals(emptyList<String>(), sources.filterNot { it in local })
    }

    // These do not fall back to default-src.
    @Test
    fun contentSecurityPolicy_allowsNoFormsAndNoBaseUrl() {
        val directives = policy().split(";").map { it.trim() }

        assertTrue("form-action 'none'" in directives)
        assertTrue("base-uri 'none'" in directives)
    }

    // 'self' would let a WebSocket reach the app's own host, which only the network can answer.
    @Test
    fun contentSecurityPolicy_letsTheAppConnectOnlyToItsOwnOriginOverHttps() {
        val directives = policy().split(";").map { it.trim() }

        assertTrue("connect-src $ORIGIN" in directives)
    }

    @Test
    fun contentSecurityPolicy_fallsBackToTheAppsOwnOrigin() {
        assertTrue(policy().startsWith("default-src 'self';"))
    }

    private fun policy() = checkNotNull(requests.headers["Content-Security-Policy"])

    private companion object {
        const val ORIGIN = "https://a1.apps.any.stungeye.com"
        val NOT_FOUND = AppResponse(404, "text/plain", "")
    }
}
