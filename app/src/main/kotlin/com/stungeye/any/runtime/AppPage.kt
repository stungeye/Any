package com.stungeye.any.runtime

import com.stungeye.any.apps.App

/** Any's colours for an app's page. [colours] maps a role, such as `on-primary`, to ARGB. */
data class PageTheme(val dark: Boolean, val colours: Map<String, Int>)

/**
 * The whole page for [app]: Any's shell around the app's body fragment. The shell's `<head>` is
 * Any's, so an app cannot leave out or change what it sets.
 */
fun buildAppPage(app: App, theme: PageTheme): String {
    val scheme = if (theme.dark) "dark" else "light"
    return buildString {
        appendLine("<!doctype html>")
        appendLine("<html data-theme=\"$scheme\">")
        appendLine("<head>")
        appendLine("<meta charset=\"utf-8\">")
        appendLine("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
        appendLine("<meta name=\"color-scheme\" content=\"$scheme\">")
        appendLine("<meta name=\"any-shell-version\" content=\"${app.info.shellVersion}\">")
        appendLine("<title>${escapeHtml(app.info.name)}</title>")
        appendLine("<link rel=\"stylesheet\" href=\"$BASE_CSS_PATH\">")
        appendLine("<style>")
        appendLine(":root {")
        theme.colours.forEach { (role, argb) ->
            appendLine("  --any-$role: #%06x;".format(argb and 0xFFFFFF))
        }
        appendLine("}")
        appendLine("</style>")
        appendLine("</head>")
        appendLine("<body>")
        appendLine(app.html)
        appendLine("</body>")
        appendLine("</html>")
    }
}

private fun escapeHtml(text: String) =
    text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")
