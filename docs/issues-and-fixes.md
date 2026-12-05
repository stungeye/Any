# Issue Log

Open issues only. Each entry gives just enough context to fix it without repeating the investigation. Fix one with a mend brief from `docs/mind-meld.md`, or schedule it in a plan.

Next issue number: 47. Numbers are never reused.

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

Kotlin paths below are relative to `app/src/main/kotlin/com/stungeye/any/` unless they start with `app/` or `llm/`.

Issues 28 to 44 come from the whole-codebase review of 2026-12-05. Those not listed here are in `docs/no-fix-issues.md`. "Not reproduced" means the reviewer traced the code but the library or device behaviour it relies on is unconfirmed; the first test of the fix settles it.

---

## Issue 46: An app named "Any" gets page dialogs titled "Any says" (Low)

Status: NEEDS DECISION. Identified: 2026-12-05. Effort: Small.

- Files: `ui/app/JsDialog.kt`, `apps/AppImporter.kt`
- Page dialogs are titled "*name* says" (issue 29), and the name comes from the app's own `app.json`. An imported app named "Any", or "Any settings", can still pose as Any.
- Found by the Phase 1 code review of the review fixes plan.
- Possible direction: accept it and say so in `docs/spec/runtime.md`, or add something a page cannot set, such as a mark beside the title.
- Acceptance: the human decides; if fixed, a Robolectric test that an app named "Any" cannot get a dialog that reads as Any's.

## Issue 45: A WebView that throws partway through being set up is never destroyed (Low)

Status: OPEN. Identified: 2026-12-05. Effort: Small.

- Files: `runtime/AppWebView.kt`, `ui/app/AppScreen.kt`
- `newAppWebView` builds the WebView, then calls `addDocumentStartJavaScript`, `CookieManager`, and `addWebMessageListener`. If one of those throws, the screen shows "WebView is not available" (issue 31), but the half-built WebView is never destroyed, since the factory returns a plain view and `onRelease` destroys only a WebView.
- Unlikely: once `WebView(context)` succeeds, WebView is loaded.
- Possible direction: in `newAppWebView`, destroy the WebView and rethrow if setting it up throws.
- Acceptance: a test that a WebView whose setup throws is destroyed.

## Issue 44: `FakeLlm` differs from the library on the default model and the host (Low)

Status: PLANNED (Phase 2). Identified: 2026-12-05. Effort: Small.

- Files: `app/src/test/kotlin/com/stungeye/any/testing/FakeLlm.kt`
- `addModel` says "Like the real one, the first model becomes the default", but sets a default whenever there is none. The real library sets one only when no models are saved, so deleting the default leaves none even after another save (`FileLlmSettingsTest`).
- Its `Provider.host` uses `java.net.URI`, the rule before issue 15. The library now uses OkHttp's host, so they differ for underscore and IPv6 hosts.
- App tests can pass on the fake where the real library behaves differently.
- Possible direction: match both rules, or run these ViewModel tests on the real `FileLlmSettings` with the memory vault from `llm/src/testFixtures`.
- Acceptance: a fake test that deleting the default and saving a model leaves no default, and the fake's host matches `Provider.host` for an underscore host.

## Issue 43: The 15-second connect limit does not cover the DNS lookup (Low)

Status: PLANNED (Phase 2). Identified: 2026-12-05. Effort: Small.

- Files: `llm/src/main/kotlin/com/stungeye/llm/HttpLlmClient.kt`, `docs/spec/llm.md` (Calls)
- The spec says a call times out after 15 seconds without a connection. `connectTimeout` covers only the socket connect. OkHttp puts no limit on `Dns.lookup`, and `call.cancel()` cannot stop one, so on a bad network a Test can wait well past 15 s before it says Offline. `runtime/BridgeHttp.kt` already wraps its calls in `withTimeoutOrNull`.
- Not reproduced: in a JVM test, a `Dns` that sleeps 30 s should delay the first event by about 30 s.
- Possible direction: a coroutine time limit around the connect, as `BridgeHttp` has, or reword the spec to say the 15 s starts once the host is found.
- Acceptance: a JVM test with a slow `Dns` that gets Offline within about 15 s, or a spec that matches the code.

## Issue 42: A key with a space or line break inside is saved, then "not accepted" (Low)

Status: PLANNED (Phase 2). Identified: 2026-12-05. Effort: Small.

- Files: `ui/provider/ProviderViewModel.kt`, `llm/src/main/kotlin/com/stungeye/llm/StoredApiKeys.kt`, `llm/src/main/kotlin/com/stungeye/llm/HttpLlmClient.kt`
- Save checks only that the key is not blank. A key pasted from a wrapped terminal can hold a line break, which the single-line field keeps and draws as a space. Settings says "Key saved". `HttpLlmClient.prepare` then refuses any character outside visible ASCII and returns `BAD_KEY` without sending, so every Test says "The provider did not accept the key." though no request went out.
- Possible direction: reject such a key at Save with its own form error (trimmed ends are fine, as today).
- Acceptance: a ViewModel test that a key with an inner space or line break is not saved and the form says why.

## Issue 41: A model effort its type lacks, from a hand-edited file, crashes Any on Save (Low)

Status: PLANNED (Phase 2). Identified: 2026-12-05. Effort: Small.

- Files: `ui/model/ModelViewModel.kt`, `ui/provider/ProviderViewModel.kt`, `ui/settings/SettingsViewModel.kt`, `llm/src/main/kotlin/com/stungeye/llm/SettingsFile.kt`
- `SettingsFile.decode` checks none of the save-time rules, so a file can hold a Claude model at effort `NONE`, through a hand edit or a later change to `effortChoices`. Open that model, change only the name, Save: `saveModel` throws `IllegalArgumentException`. The three ViewModels catch only `IOException` inside `viewModelScope.launch`, so Any crashes. The bridge would also send that effort.
- Possible direction: in `ModelViewModel.load`, show an effort the type lacks as model default, as an unsaved change. Or report `IllegalArgumentException` as not saved.
- Acceptance: a ViewModel test that loads such a model and saves it without a crash.

## Issue 40: The model's delete dialog names the typed name, not the saved one (Low)

Status: PLANNED (Phase 2). Identified: 2026-12-05. Effort: Small.

- Files: `ui/model/ModelScreen.kt`
- The dialog uses `state.name`. Open saved model "Fast", change the name to "Faster" or clear it, tap Delete: it asks "Delete Faster?" or "Delete ?", and Yes removes "Fast". The provider form uses `state.saved?.name`, and a screen test pins it.
- Possible direction: use `state.saved?.name`, as the provider form does.
- Acceptance: a Robolectric test like the provider's, with an edited name.

## Issue 39: A failed model Save or Delete puts back an old copy of a running Test (Low)

Status: PLANNED (Phase 2). Identified: 2026-12-05. Effort: Small.

- Files: `ui/model/ModelViewModel.kt` (`change`)
- `change()` copies the form when it starts and puts that copy back on `IOException`. Save and Delete stay enabled while a Test runs, and `changeTest` keeps writing to the live state while the save waits, so a failure throws those Test events away. The screen then shows the Test still running, with Stop, after the call has ended. A Stop tapped during the save is undone the same way.
- To see it: `FakeLlm` with `gate` set and `saveModelFails = true`. Start a Test, change the name, Save, send `Text("Hi")` and `Done`, then open the gate.
- Possible direction: on failure, copy from the current state with `isBusy = false` and the failure, rather than the busy copy.
- Acceptance: that scenario as a ViewModel test, ending with the Test done and its reply shown.
