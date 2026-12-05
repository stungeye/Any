# Issue Log

Open issues only. Each entry gives just enough context to fix it without repeating the investigation. Fix one with a mend brief from `docs/mind-meld.md`, or schedule it in a plan.

Next issue number: 45. Numbers are never reused.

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

Issues 28 to 44 come from the whole-codebase review of 2026-12-05. "Not reproduced" means the reviewer traced the code but the library or device behaviour it relies on is unconfirmed; the first test of the fix settles it.

---

## Issue 44: `FakeLlm` differs from the library on the default model and the host (Low)

Status: OPEN. Identified: 2026-12-05. Effort: Small.

- Files: `app/src/test/kotlin/com/stungeye/any/testing/FakeLlm.kt`
- `addModel` says "Like the real one, the first model becomes the default", but sets a default whenever there is none. The real library sets one only when no models are saved, so deleting the default leaves none even after another save (`FileLlmSettingsTest`).
- Its `Provider.host` uses `java.net.URI`, the rule before issue 15. The library now uses OkHttp's host, so they differ for underscore and IPv6 hosts.
- App tests can pass on the fake where the real library behaves differently.
- Possible direction: match both rules, or run these ViewModel tests on the real `FileLlmSettings` with the memory vault from `llm/src/testFixtures`.
- Acceptance: a fake test that deleting the default and saving a model leaves no default, and the fake's host matches `Provider.host` for an underscore host.

## Issue 43: The 15-second connect limit does not cover the DNS lookup (Low)

Status: OPEN. Identified: 2026-12-05. Effort: Small.

- Files: `llm/src/main/kotlin/com/stungeye/llm/HttpLlmClient.kt`, `docs/spec/llm.md` (Calls)
- The spec says a call times out after 15 seconds without a connection. `connectTimeout` covers only the socket connect. OkHttp puts no limit on `Dns.lookup`, and `call.cancel()` cannot stop one, so on a bad network a Test can wait well past 15 s before it says Offline. `runtime/BridgeHttp.kt` already wraps its calls in `withTimeoutOrNull`.
- Not reproduced: in a JVM test, a `Dns` that sleeps 30 s should delay the first event by about 30 s.
- Possible direction: a coroutine time limit around the connect, as `BridgeHttp` has, or reword the spec to say the 15 s starts once the host is found.
- Acceptance: a JVM test with a slow `Dns` that gets Offline within about 15 s, or a spec that matches the code.

## Issue 42: A key with a space or line break inside is saved, then "not accepted" (Low)

Status: OPEN. Identified: 2026-12-05. Effort: Small.

- Files: `ui/provider/ProviderViewModel.kt`, `llm/src/main/kotlin/com/stungeye/llm/StoredApiKeys.kt`, `llm/src/main/kotlin/com/stungeye/llm/HttpLlmClient.kt`
- Save checks only that the key is not blank. A key pasted from a wrapped terminal can hold a line break, which the single-line field keeps and draws as a space. Settings says "Key saved". `HttpLlmClient.prepare` then refuses any character outside visible ASCII and returns `BAD_KEY` without sending, so every Test says "The provider did not accept the key." though no request went out.
- Possible direction: reject such a key at Save with its own form error (trimmed ends are fine, as today).
- Acceptance: a ViewModel test that a key with an inner space or line break is not saved and the form says why.

## Issue 41: A model effort its type lacks, from a hand-edited file, crashes Any on Save (Low)

Status: OPEN. Identified: 2026-12-05. Effort: Small.

- Files: `ui/model/ModelViewModel.kt`, `ui/provider/ProviderViewModel.kt`, `ui/settings/SettingsViewModel.kt`, `llm/src/main/kotlin/com/stungeye/llm/SettingsFile.kt`
- `SettingsFile.decode` checks none of the save-time rules, so a file can hold a Claude model at effort `NONE`, through a hand edit or a later change to `effortChoices`. Open that model, change only the name, Save: `saveModel` throws `IllegalArgumentException`. The three ViewModels catch only `IOException` inside `viewModelScope.launch`, so Any crashes. The bridge would also send that effort.
- Possible direction: in `ModelViewModel.load`, show an effort the type lacks as model default, as an unsaved change. Or report `IllegalArgumentException` as not saved.
- Acceptance: a ViewModel test that loads such a model and saves it without a crash.

## Issue 40: The model's delete dialog names the typed name, not the saved one (Low)

Status: OPEN. Identified: 2026-12-05. Effort: Small.

- Files: `ui/model/ModelScreen.kt`
- The dialog uses `state.name`. Open saved model "Fast", change the name to "Faster" or clear it, tap Delete: it asks "Delete Faster?" or "Delete ?", and Yes removes "Fast". The provider form uses `state.saved?.name`, and a screen test pins it.
- Possible direction: use `state.saved?.name`, as the provider form does.
- Acceptance: a Robolectric test like the provider's, with an edited name.

## Issue 39: A failed model Save or Delete puts back an old copy of a running Test (Low)

Status: OPEN. Identified: 2026-12-05. Effort: Small.

- Files: `ui/model/ModelViewModel.kt` (`change`)
- `change()` copies the form when it starts and puts that copy back on `IOException`. Save and Delete stay enabled while a Test runs, and `changeTest` keeps writing to the live state while the save waits, so a failure throws those Test events away. The screen then shows the Test still running, with Stop, after the call has ended. A Stop tapped during the save is undone the same way.
- To see it: `FakeLlm` with `gate` set and `saveModelFails = true`. Start a Test, change the name, Save, send `Text("Hi")` and `Done`, then open the gate.
- Possible direction: on failure, copy from the current state with `isBusy = false` and the failure, rather than the busy copy.
- Acceptance: that scenario as a ViewModel test, ending with the Test done and its reply shown.

## Issue 38: A configuration change while Any is in the background may leave timers running (Low)

Status: OPEN. Identified: 2026-12-05. Effort: Small.

- Files: `ui/app/AppScreen.kt`
- `onRelease` calls `resumeApp()`, which resumes timers for the whole process. If the activity is recreated while stopped, such as for dark mode, the new WebView is made after `ON_STOP` has passed, so nothing pauses it. The spec says a running app's timers stop in the background.
- Not reproduced: open the counter test app, press Home, run `adb shell cmd uimode night yes`, wait, return, and see whether the count moved.
- Possible direction: in the factory, pause the new WebView when the lifecycle is below `STARTED`.
- Acceptance: a device test that recreates the activity while stopped and checks the count did not move.

## Issue 37: Two equal dialogs in a row can share state (Low)

Status: OPEN. Identified: 2026-12-05. Effort: Small.

- Files: `ui/app/AppScreen.kt` (`key(question)`), `ui/app/BridgeDialogs.kt`, `ui/app/JsDialog.kt`
- Dialog state is keyed by the question's equality. If the user ticks "home network", dismisses, and the app asks for the same host again within one frame, the old dialog stays composed with the box ticked. Two identical `prompt`s in a row can show the first answer. The code's comment says nothing carries over.
- Not reproduced: a Robolectric test with `mainClock.autoAdvance = false` that shows `Host("h")`, ticks the box, sets the question to null and back without advancing, then checks the box.
- Possible direction: give each question and page dialog an ID and key on that.
- Acceptance: that test passing.

## Issue 36: A bad date in a stored `app.json` may crash the app list (Low)

Status: OPEN. Identified: 2026-12-05. Effort: Small.

- Files: `apps/FileAppStore.kt` (`readInfo`)
- `readInfo` catches `IOException` and `SerializationException`. A `created` that `Instant` cannot parse throws a plain `IllegalArgumentException`, which would make `list()` throw and Any crash on every launch. `AppImporter.parseManifest` already catches `IllegalArgumentException`. The test covers only `"{ not json"`.
- Not reproduced: whether kotlinx-serialization wraps the `Instant` error.
- Possible direction: catch `IllegalArgumentException`, the parent of `SerializationException`.
- Acceptance: a `FileAppStoreTest` that an `app.json` with `"created":"nope"` is left out of the list.

## Issue 35: An `app.json` that starts with a byte order mark may fail to import (Low)

Status: OPEN. Identified: 2026-12-05. Effort: Small.

- Files: `apps/AppImporter.kt`
- `decodeToString()` keeps a leading U+FEFF, which the JSON parser likely rejects, so the import says the manifest does not parse. Windows tools add one easily, PowerShell 5.1's `Out-File -Encoding utf8` among them.
- Not reproduced: the parser's handling of U+FEFF.
- Possible direction: drop one leading U+FEFF from fetched text before use.
- Acceptance: an `AppImporterTest` that an `app.json` with a byte order mark imports.

## Issue 34: A sample copy that fails partway makes duplicate samples on the next launch (Low)

Status: OPEN. Identified: 2026-12-05. Effort: Small.

- Files: `apps/SampleApps.kt`
- Each sample gets a new random ID, and the marker is written only after all six are saved. If one fails, those before it are already saved, and the next launch copies all six again. The spec's "the next launch tries again" reads as no duplicates.
- Possible direction: skip samples already copied, by a marker per sample or fixed IDs.
- Acceptance: a `SampleAppsTest` whose asset reader fails once on the fourth sample; after two runs each sample is listed once.

## Issue 33: A failed update can leave the new HTML with the old `app.json` (Low)

Status: OPEN. Identified: 2026-12-05. Effort: Small.

- Files: `apps/FileAppStore.kt` (`save`), `apps/AppImporter.kt`
- `save` replaces `app.html`, then `app.json`. On an update, if the second write fails, the import says not saved, but the app now runs the new HTML under the old name and description. The spec says a failed import changes nothing.
- Possible direction: write both temp files first, then move both. Or soften the spec for updates.
- Acceptance: a `FileAppStoreTest` where the `app.json` write fails on an update, and `read(id)` still gives the old HTML.

## Issue 32: Re-importing an app while it is being deleted says "Updated", then the app is gone (Low)

Status: OPEN. Identified: 2026-12-05. Effort: Small.

- Files: `ui/main/MainViewModel.kt` (`confirmDelete`, `import`), `apps/AppImporter.kt`, `apps/FileAppStore.kt`
- `confirmDelete` hides the app, wipes its data (up to 10 s), then deletes its folder. During the wipe, `AppImporter.save` still finds the app in `store.list()`, saves into the same folder, and reports an update. Then the delete removes it. `save` does not take the lock `delete` takes, so the two at once can also leave a folder with only some files.
- To see it: a test whose wipe waits on a `CompletableDeferred`. Confirm the delete, import the same folder, release the wipe: the result is `isUpdate = true` and `read(id)` is null.
- Possible direction: block import while a delete runs, or treat an app being deleted as not there.
- Acceptance: that test ending with the imported app listed.

## Issue 31: Opening an app while WebView is missing or updating crashes Any (Low)

Status: OPEN. Identified: 2026-12-05. Effort: Small.

- Files: `runtime/NetworkLock.kt`, `ui/app/AppViewModel.kt`, `ui/app/AppScreen.kt`
- `WebViewFeature` and `ProxyController` load the WebView provider, as does `WebView(context)`. Each throws `AndroidRuntimeException` while WebView is disabled or mid-update. `lock()` runs in a bare `viewModelScope.launch`, so the throw crashes Any. The delete path already catches this case.
- Not reproduced on a device.
- Possible direction: catch `RuntimeException` around `lock()` and treat it as `CannotKeepOffline`, or a new state. Do the same for the WebView constructor.
- Acceptance: an `AppViewModel` test with a `NetworkLock` that throws, ending in that state.

## Issue 30: A huge bridge or error message can run Any out of memory (Low)

Status: OPEN. Identified: 2026-12-05. Effort: Small.

- Files: `runtime/AppWebView.kt`, `runtime/BridgeMessages.kt`, `runtime/BridgeHttp.kt`
- The 1 MB body limit is checked only after the whole message is a Java string, parsed into a JSON tree, and turned into bytes. A page that posts a fetch with a body of about 100 million characters makes several copies of hundreds of MB. `docs/technical-details.md` says no app can take Any down.
- Not reproduced: whether a phone's heap survives it.
- Possible direction: reject a message longer than about 1.5 million characters before parsing, answering `too-big` if its ID can be read.
- Acceptance: a JVM test that an oversized message gets `too-big` without being parsed, and a device test that Any survives one.

## Issue 29: Page dialogs do not name the app, so a page can pose as Any (Low)

Status: OPEN. Identified: 2026-12-05. Effort: Small.

- Files: `ui/app/JsDialog.kt`
- `alert`, `confirm`, and `prompt` show with no title. The bridge's questions name the app; these do not. A page can `prompt("Your Claude key was rejected. Paste it again.")` and send the answer to any host it may reach. CSP allows inline script, so text an app writes into `innerHTML` could do the same.
- Possible direction: title each with the app's name, as browsers name the site ("Tally says").
- Acceptance: a Robolectric test that each page dialog shows the app's name.

## Issue 28: The network lockdown test passes even if a probe never tries (Medium)

Status: OPEN. Identified: 2026-12-05. Effort: Small.

- Files: `app/src/androidTest/kotlin/com/stungeye/any/AppNetworkTest.kt`
- This test guards the core rule that apps reach the network only through Any. Each probe's errors are swallowed and the test asserts only zero connections. A probe broken by a typo (`fetchh(...)`) or a renamed API reports "done" and passes. The `@Before` check proves the server answers, not that each probe makes an attempt. The link probe is the one that proves itself.
- Medium because a broken probe would hide a core-rule break.
- Possible direction: have each probe set a marker right before its attempt and assert it. Or run the probes once in a plain WebView with no lock and expect a connection.
- Acceptance: breaking a probe on purpose makes the test fail.
