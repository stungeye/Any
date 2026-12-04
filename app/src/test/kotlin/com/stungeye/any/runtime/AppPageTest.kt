package com.stungeye.any.runtime

import com.stungeye.any.testing.testApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppPageTest {

    private val light = PageTheme(dark = false, colours = mapOf("primary" to 0xFF6750A4.toInt()))

    @Test
    fun buildAppPage_putsTheFragmentInsideTheBody() {
        val page = buildAppPage(testApp(html = "<main><p>Hi</p></main>"), light)

        assertTrue(page, page.contains("<body>\n<main><p>Hi</p></main>\n</body>"))
    }

    @Test
    fun buildAppPage_isAWholePage_withCharsetAndViewport() {
        val page = buildAppPage(testApp(), light)

        assertTrue(page, page.startsWith("<!doctype html>"))
        assertTrue(page, page.contains("<meta charset=\"utf-8\">"))
        assertTrue(page, page.contains("<meta name=\"viewport\""))
    }

    @Test
    fun buildAppPage_titleIsTheAppsName() {
        val page = buildAppPage(testApp(name = "Tally"), light)

        assertTrue(page, page.contains("<title>Tally</title>"))
    }

    @Test
    fun buildAppPage_escapesTheName() {
        val page = buildAppPage(testApp(name = "<b>Tom & \"Jo's\"</b>"), light)

        assertTrue(
            page,
            page.contains("<title>&lt;b&gt;Tom &amp; &quot;Jo&#39;s&quot;&lt;/b&gt;</title>"),
        )
        assertFalse(page, page.contains("<b>Tom"))
    }

    @Test
    fun buildAppPage_linksTheBaseCss() {
        val page = buildAppPage(testApp(), light)

        assertTrue(page, page.contains("<link rel=\"stylesheet\" href=\"/any/base.css\">"))
    }

    @Test
    fun buildAppPage_setsEachThemeColour_asACssVariable() {
        val theme =
            PageTheme(
                dark = false,
                colours =
                    mapOf("primary" to 0xFF6750A4.toInt(), "on-primary" to 0xFFFFFFFF.toInt()),
            )

        val page = buildAppPage(testApp(), theme)

        assertTrue(page, page.contains("--any-primary: #6750a4;"))
        assertTrue(page, page.contains("--any-on-primary: #ffffff;"))
    }

    @Test
    fun buildAppPage_inTheLight_setsTheLightTheme() {
        val page = buildAppPage(testApp(), light)

        assertTrue(page, page.contains("<html data-theme=\"light\">"))
        assertTrue(page, page.contains("<meta name=\"color-scheme\" content=\"light\">"))
    }

    @Test
    fun buildAppPage_inTheDark_setsTheDarkTheme() {
        val page = buildAppPage(testApp(), light.copy(dark = true))

        assertTrue(page, page.contains("<html data-theme=\"dark\">"))
        assertTrue(page, page.contains("<meta name=\"color-scheme\" content=\"dark\">"))
    }

    @Test
    fun buildAppPage_namesTheShellVersion() {
        val app = testApp()

        val page = buildAppPage(app.copy(info = app.info.copy(shellVersion = 7)), light)

        assertTrue(page, page.contains("<meta name=\"any-shell-version\" content=\"7\">"))
    }

    @Test
    fun buildAppPage_hooksErrors_beforeTheAppsCode() {
        val page = buildAppPage(testApp(html = "<main id=\"first\"></main>"), light)

        val hook = page.indexOf("addEventListener(\"error\"")
        assertTrue(page, hook >= 0)
        assertTrue(page, page.indexOf("addEventListener(\"unhandledrejection\"") >= 0)
        assertTrue(page, hook < page.indexOf("<main id=\"first\">"))
    }

    @Test
    fun buildAppPage_definesAny_afterTheErrorHook_andBeforeTheAppsCode() {
        val page = buildAppPage(testApp(html = "<main id=\"first\"></main>"), light)

        val bridge = page.indexOf("globalThis.$BRIDGE_OBJECT")
        assertTrue(page, bridge > page.indexOf("addEventListener(\"unhandledrejection\""))
        assertTrue(
            page,
            page.indexOf("Object.freeze") in bridge..page.indexOf("<main id=\"first\">"),
        )
        assertTrue(page, page.contains("llm:"))
        assertTrue(page, page.contains("fetch:"))
    }

    @Test
    fun buildAppPage_errorHook_countsLinesFromTheFragmentsFirstLine() {
        val theme =
            PageTheme(
                dark = false,
                colours = mapOf("primary" to 0, "on-primary" to 0, "surface" to 0),
            )
        val app = testApp(name = "Two\nlines", html = "<main id=\"first\"></main>\n<p>2</p>")

        val page = buildAppPage(app, theme)

        val fragmentLine = page.lines().indexOf("<main id=\"first\"></main>") + 1
        assertEquals(
            "const firstLine = $fragmentLine;",
            page.lines().single { it.trim().startsWith("const firstLine") }.trim(),
        )
    }
}
