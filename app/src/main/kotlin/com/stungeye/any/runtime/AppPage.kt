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
    val head = buildString {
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
        appendLine("<script>")
        appendLine(ERROR_HOOK)
        appendLine("</script>")
        appendLine("</head>")
        appendLine("<body>")
    }
    val fragmentFirstLine = head.lines().size
    return buildString {
        append(head.replace(FIRST_LINE, fragmentFirstLine.toString()))
        appendLine(app.html)
        appendLine("</body>")
        appendLine("</html>")
    }
}

/** The name of the object the error hook posts to. Any adds it to the page. */
const val ERROR_HOOK_OBJECT = "anyErrors"

/** Stands in for the fragment's first line until it is known. The escaped title cannot hold it. */
private const val FIRST_LINE = "<first-line>"

/**
 * Sends each uncaught error and rejected promise to Any, as [parsePageError] reads it, with the
 * line the fragment starts on, so Any can give places in the app's `app.html`.
 */
private const val ERROR_HOOK =
    """(() => {
  const firstLine = $FIRST_LINE;
  const text = (value) => {
    if (value == null) return undefined;
    try {
      return String(value);
    } catch {
      return "(an object with no text)";
    }
  };
  const report = (error) => {
    try {
      $ERROR_HOOK_OBJECT.postMessage(JSON.stringify(error));
    } catch {}
  };
  addEventListener("error", (event) => report({
    message: text(event.message) ?? "Error",
    line: event.lineno,
    column: event.colno,
    stack: text(event.error?.stack),
    firstLine,
  }));
  addEventListener("unhandledrejection", (event) => report({
    message: "Uncaught (in promise) " + text(event.reason),
    stack: text(event.reason?.stack),
    firstLine,
  }));
})();"""

private fun escapeHtml(text: String) =
    text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")
