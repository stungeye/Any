# Issue Log

Open issues only. Each entry gives just enough context to fix it without repeating the investigation. Fix one with a mend brief from `docs/mind-meld.md`, or schedule it in a plan.

Next issue number: 21. Numbers are never reused.

Statuses:

- `OPEN`: logged, not scheduled.
- `PLANNED (Phase N)`: scheduled in `docs/PLAN.md`.
- `NEEDS DECISION`: waiting on a decision from the human.

Fixed issues move to `docs/archive/issues/` with status `FIXED YYYY-MM-DD`. Issues decided as not worth fixing move to `docs/no-fix-issues.md` with status `NO FIX PLANNED`.

Entry format:

```markdown
## Issue NN: Short problem statement (High | Medium | Low)

Status: OPEN. Identified: YYYY-MM-DD. Effort: Small | Medium | Large.

- Files: paths
- What is wrong, and how to see it.
- Possible direction.
- Acceptance: how we will know it is fixed.
```

Kotlin paths below are relative to `app/src/main/kotlin/com/stungeye/any/` unless they start with `app/`.

---

## Issue 18: A running app is not paused when Any goes to the background (Low)

Status: OPEN. Identified: 2026-12-03. Effort: Small.

- Files: `ui/app/AppScreen.kt`
- The App screen never calls the WebView's `onPause` and `onResume`. WebView hides the page when Any leaves the screen, so timers slow down, but an app playing audio keeps playing. Found in the Phase 2 code review; not checked on a device.
- Possible direction: a lifecycle observer in the App screen that pauses and resumes the WebView. Decide first what an app should do in the background.
- Acceptance: a device test with an app that counts with `setInterval` shows the count stops while Any is in the background, and goes on when it returns.

## Issue 19: A crashed page takes Any down with it (Medium)

Status: OPEN. Identified: 2026-12-03. Effort: Small.

- Files: `runtime/AppWebView.kt`, `ui/app/`
- `AppWebViewClient` does not override `onRenderProcessGone`. If WebView's page renderer crashes or runs out of memory, for example in an app with a runaway loop that allocates, Android kills Any too. Lint's `MissingOnRenderProcessGone` (from androidx.webkit) found it in Phase 3; it is suppressed there until this is fixed.
- Possible direction: return `true`, destroy that WebView, and show the App screen in a new state such as "This app stopped." Phase 4 (errors) is a natural home.
- Acceptance: a device test that opens an app, then loads `chrome://crash` into its WebView, shows Any still running and the App screen saying the app stopped.

## Issue 20: Unchecked whether an app can leak data through DNS lookups (Medium)

Status: OPEN. Identified: 2026-12-03. Effort: Small.

- Files: `runtime/NetworkLock.kt`, `app/src/androidTest/kotlin/com/stungeye/any/AppNetworkTest.kt`
- `AppNetworkTest` counts TCP connections to an IP address, so it cannot see a DNS lookup. A page could add `<link rel="dns-prefetch" href="https://<data>.example.com">`. CSP does not cover `dns-prefetch`. With the proxy set, WebView should leave lookups to the proxy, but nobody has checked. Found in the Phase 3 code review.
- Possible direction: on the emulator, watch DNS queries (for example with `tcpdump` on the emulator's network, or a DNS server the emulator is pointed at) while an app prefetches a made-up host. If lookups happen, find a WebView setting or header that stops them, or log it with issue 17.
- Acceptance: a recorded check, and a device test if a lookup can be caught from the device.
