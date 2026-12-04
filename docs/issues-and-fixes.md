# Issue Log

Open issues only. Each entry gives just enough context to fix it without repeating the investigation. Fix one with a mend brief from `docs/mind-meld.md`, or schedule it in a plan.

Next issue number: 23. Numbers are never reused.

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

## Issue 20: Unchecked whether an app can leak data through DNS lookups (Medium)

Status: OPEN. Identified: 2026-12-03. Effort: Small.

- Files: `runtime/NetworkLock.kt`, `app/src/androidTest/kotlin/com/stungeye/any/AppNetworkTest.kt`
- `AppNetworkTest` counts TCP connections to an IP address, so it cannot see a DNS lookup. A page could add `<link rel="dns-prefetch" href="https://<data>.example.com">`. CSP does not cover `dns-prefetch`. With the proxy set, WebView should leave lookups to the proxy, but nobody has checked. Found in the Phase 3 code review.
- Possible direction: on the emulator, watch DNS queries (for example with `tcpdump` on the emulator's network, or a DNS server the emulator is pointed at) while an app prefetches a made-up host. If lookups happen, find a WebView setting or header that stops them, or log it with issue 17.
- Acceptance: a recorded check, and a device test if a lookup can be caught from the device.

## Issue 21: The main screen uses a deprecated `ListItem` (Low)

Status: OPEN. Identified: 2026-12-03. Effort: Small.

- Files: `ui/main/MainScreen.kt`
- The Kotlin compiler warns that the `ListItem` overload with `headlineContent` is deprecated, in favour of one where the headline is a trailing `content` lambda. Seen while building Phase 4; the warning was there before it. It does not fail the build, but a later Compose release may remove the overload.
- Possible direction: move to the new overload. Check the row still shows the name and the description.
- Acceptance: the build has no deprecation warning, and `MainScreenTest` passes.

## Issue 22: Audio keeps playing while Any is in the background (Low)

Status: OPEN. Identified: 2026-12-03. Effort: Small.

- Files: `runtime/AppWebView.kt`, `ui/app/AppScreen.kt`
- The fix for issue 18 pauses the WebView and its timers when Any stops, but audio plays on. Checked on the emulator with a probe app playing a WAV through `<audio>`: in the background, `dumpsys audio` still showed Any's player as `started`, and `currentTime` went from 1.0 s to 7.0 s over 5 seconds away.
- Possible direction: `WebViewCompat.setAudioMuted` (feature `MUTE_AUDIO`) silences it but does not pause it. Pausing needs a script that pauses every media element and suspends every `AudioContext` on stop, and resumes only the ones it paused on start. Decide first whether muting is enough.
- Acceptance: a device test that plays audio, sends Any to the background, and finds the audio has not moved on when it returns (or, if muting is chosen, that the WebView is muted while away).
