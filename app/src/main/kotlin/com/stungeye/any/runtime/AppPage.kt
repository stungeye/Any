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
        appendLine("<script>")
        appendLine(BRIDGE)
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

/** The name of the object the bridge posts calls to and hears answers from. Any adds it. */
const val BRIDGE_OBJECT = "anyBridge"

/**
 * Defines the frozen `any`, which the app calls Any through. Each call posts to Any as
 * [readBridgeCall] reads it, and settles from the answers [BridgeAnswer] sends. A part for `onText`
 * that throws is the app's own error, so it is not caught. `fetch` takes headers in any form the
 * page's own `fetch` does, such as a `Headers` object, which JSON would turn into `{}`.
 */
private const val BRIDGE =
    """(() => {
  const bridge = globalThis.$BRIDGE_OBJECT;
  const calls = new Map();
  let lastId = 0;
  const failure = (code, message) => Object.assign(new Error(message), { code });
  if (bridge) {
    bridge.onmessage = (event) => {
      let answer;
      try {
        answer = JSON.parse(event.data);
      } catch {
        return;
      }
      const call = calls.get(answer.id);
      if (!call) return;
      if (answer.type === "text") {
        call.onText?.(answer.text);
        return;
      }
      calls.delete(answer.id);
      if (answer.type === "done") call.resolve(answer.value);
      else call.reject(failure(answer.code, answer.message));
    };
  }
  const send = (call, onText) =>
    new Promise((resolve, reject) => {
      const id = ++lastId;
      try {
        bridge.postMessage(JSON.stringify({ ...call, id }));
        calls.set(id, { resolve, reject, onText });
      } catch {
        reject(failure("failed", "Any could not take the call."));
      }
    });
  const any = Object.freeze({
    llm: (call) => {
      const { system, messages, onText } = call ?? {};
      return send({ kind: "llm", system, messages }, onText);
    },
    fetch: (url, options) => {
      const { method, headers, body } = options ?? {};
      let byName;
      try {
        byName = headers == null ? undefined : Object.fromEntries(new Headers(headers));
      } catch {
        return Promise.reject(failure("bad-request", "headers must be names and text values."));
      }
      return send({ kind: "fetch", url, method, headers: byName, body });
    },
  });
  Object.defineProperty(globalThis, "any", { value: any, enumerable: true });
})();"""

private fun escapeHtml(text: String) =
    text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")
