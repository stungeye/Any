# Plan: Review fixes

Status: Phase 1 awaiting review.

## Goal

Fix the ten issues kept from the 2026-12-05 whole-codebase review: one test that guards a core rule, three app runtime and import bugs, and six in settings and the LLM library. Each is small; together they make the core-rule test trustworthy and remove crashes and misleading messages.

## Constraints

- Every fix starts with a failing test. Issue 28 changes a test, so its proof is that breaking a probe on purpose makes it fail.
- No tidying inside the phases. If the tidy-after check finds something, it gets its own `[tidy]` commit, as `docs/feature-forge.md` says.
- Out of scope: the seven issues set aside on 2026-12-05 (`docs/no-fix-issues.md`), the Claude and OpenRouter real-key runs, whether import should warn about other people's repos (issue 17), and whether a page can read the clipboard.
- The agent never handles a real key and makes no live calls to providers.

## Spec changes

`docs/spec/runtime.md`:

- Phase 1 (issue 29): "`alert`, `confirm`, and `prompt` show as Any's own dialogs." becomes "`alert`, `confirm`, and `prompt` show as Any's own dialogs, titled "*name* says", so a page cannot pose as Any."
- Phase 1 (issue 31): after the WebView offline rule, add "If WebView is not available, such as while it updates, the App screen says: "WebView is not available right now. It may be updating. Try again in a minute." Opening the app again tries again."
- Phase 1 (issue 35): under import, add "A byte order mark at the start of `app.json` or `app.html` is ignored."

`docs/spec/settings.md`:

- Phase 2 (issue 42): after the trimming rule, add "A key with a space or line break inside it is not saved. The form says: "The key has a space or line break in it. Paste it again.""
- Phase 2 (issue 41): add "A saved model whose effort its provider's type lacks, such as from a hand-edited file, opens with model default selected. Save stores that. Calls send the saved effort until then."

`docs/spec/llm.md`:

- Phase 2 (issue 43): "A call times out after 15 seconds without a connection" becomes "A call times out after 15 seconds without a connection once the phone has found the host". The code already does this, so it is written in Phase 2 with no *(planned)* marker.

## Starting point

- Issue 28: `app/src/androidTest/kotlin/com/stungeye/any/AppNetworkTest.kt` runs 12 probes, one per case. Each swallows its errors and sets `window.probed = "done"`; the test asserts the server saw only the `@Before` connection. The interceptor (`runtime/AppRequests.kt`) answers every request the WebView makes, including the app's own origin. The dead proxy is process-wide, so a plain WebView in the test process is locked too.
- Issue 29: `ui/app/JsDialog.kt` has no title. `AppScreen` knows the app's name (`AppUiState.Running`). `BridgeDialogs.kt` already names the app in its titles.
- Issue 31: `AppViewModel.init` calls `networkLock.lock()` in a bare `viewModelScope.launch`. `WebViewNetworkLock` sets the proxy in a `lazy`, which tries again on the next call if it throws. `AppScreen`'s factory calls `newAppWebView`, which can throw the same way. `AppUiState.CannotKeepOffline` tells the user to update WebView, which is wrong for this case.
- Issue 35: `AppImporter.fetch` returns `bytes.decodeToString()`, which keeps a leading U+FEFF.
- Issue 44: `app/src/test/kotlin/com/stungeye/any/testing/FakeLlm.kt` sets a default model whenever there is none, and reads a provider's host with `java.net.URI`. The library sets one only when no models are saved, and uses OkHttp's host.
- Issue 39: `ModelViewModel.change` puts back the form it copied at the start when a save fails, losing any Test events written since.
- Issue 40: `ModelScreen`'s `DeleteDialog` uses `state.name`. `ProviderScreen` uses `state.saved?.name`, pinned by `providerScreen_askingToDeleteTheProvider_namesTheSavedOne_andWhatGoesWithIt`.
- Issue 41: `SettingsFile.decode` checks no save-time rule. `ModelViewModel.load` copies the saved effort as is; `saveModel` then throws `IllegalArgumentException`, which only `IOException` catches miss. `ModelViewModel` already resets an effort a new provider lacks to model default.
- Issue 42: `ProviderViewModel.save` flags only a blank key (`keyIsBlank`). `HttpLlmClient.prepare` returns `BAD_KEY` for any character outside visible ASCII, without sending.
- Issue 43: `HttpLlmClient` sets `connectTimeout(15 s)`, which does not cover `Dns.lookup`. `runtime/BridgeHttp.kt` wraps its calls in `withTimeoutOrNull`.

## Phases

### Phase 1: App runtime and import

Goal: the network lockdown test proves each probe tries, page dialogs name their app, a missing WebView does not crash Any, and a byte order mark does not fail an import.
Needs from the human: nothing; Open questions 1 to 3 are decided.
Core rules: "Apps reach the network only through Any" (issue 28). `AppNetworkTest` must run and pass on the emulator.

- [x] Issue 28: in `AppNetworkTest.kt`, make each probe prove it tried (Open question 1). Acceptance: for each case, changing its probe's API call to a typo makes that case fail; restored, all pass with zero outside connections.
- [x] Issue 29: write a Robolectric test that an `alert`, a `confirm`, and a `prompt` each show "*name* says" as the title. Then pass the app's name to `JsDialog`. Acceptance: the test passes.
- [x] Issue 31: write an `AppViewModel` test with a `NetworkLock` that throws `RuntimeException`, expecting a new "WebView not available" state, not a crash. Then catch it, and catch the same in `AppScreen`'s factory. Acceptance: the test passes, and the next open tries the lock again.
- [x] Issue 35: write an `AppImporterTest` that an `app.json` and an `app.html` that start with a byte order mark import, without the mark in the stored HTML. Then drop one leading U+FEFF in `fetch`. Acceptance: the test fails first for the expected reason (or, if the parser already skips it, the `app.html` half still shows the mark), then passes.

Findings:

- Issue 28: the interceptor sees fetch, XHR, image, beacon, and EventSource at the app's own origin, and the navigation block sees the link. A recording `WebViewClient` in the test sees them, then Any's client is put back before the outside run. The policy blocks frames, forms, and workers even at the app's own origin, so those, the WebSocket, and the service worker prove themselves by a CSP violation. Preconnect checks its links are in the page. With a typo in every probe's API call, all 12 cases failed, each on its proof (the image case by timeout).
- Issue 35: the JSON parser does reject a leading U+FEFF.
- Issue 31: the "tries again" acceptance rests on `WebViewNetworkLock`'s `lazy`, which no test covers. A ViewModel test of it could not fail, so it was dropped. `AppScreen` now takes the WebView builder, so a test can make it throw.
- Checks: `standardCheck` passes, and all 88 device tests pass (54 app, 34 llm). One full run before that was cut short when Android itself crashed on the emulator, which left a test app behind for the next run.
- The code review found no core-rule risk. It led to the factory test above, and to issues 45 and 46.

### Phase 2: Settings and the LLM library

Goal: the test fake follows the library's rules, and the model and provider forms stop losing Test results, naming the wrong model, crashing on an effort the type lacks, and saving keys that cannot be sent.
Needs from the human: nothing; Open questions 4 to 6 are decided.
Core rules: none changes. Issue 42 touches key handling; the existing key tests (`KeyLeakTest`, `typedKey_isLostWhenAndroidKillsTheApp`, the device key-field tests) must stay green.

- [ ] Issue 44, first, so the later tests run on a fake that matches the library: write fake tests that deleting the default and saving another model leaves no default, and that an underscore host reads as the library reads it. Then fix `FakeLlm`. Acceptance: the tests pass, and no other app test changes outcome (or each that does is explained).
- [ ] Issue 39: write the `ModelViewModel` test from the issue (gate, `saveModelFails`, Test events during the save), expecting the Test done with its reply. Then build the failure state from the current form. Acceptance: the test passes, and a Stop tapped during a failed save stays stopped.
- [ ] Issue 40: write a Robolectric test like the provider's, with an edited name, expecting the saved name. Then use `state.saved?.name`. Acceptance: the test passes.
- [ ] Issue 41: write a `ModelViewModel` test that loads a Claude model at `NONE`, expecting model default selected, and that Save then stores model default without throwing (Open question 4). Acceptance: the test passes.
- [ ] Issue 42: write a `ProviderViewModel` test that a key with an inner space, and one with an inner line break, are not saved and the form says why (Open question 5). Then add the check beside `keyIsBlank`. Acceptance: the test passes, and a key with spaces only at its ends still saves trimmed.
- [ ] Issue 43: reword the timeout rule in `docs/spec/llm.md` as Spec changes says (Open question 6). No code or test changes. Acceptance: the spec matches `HttpLlmClient`'s timeouts.

## Open questions

1. Decided 2026-12-05 (issue 28, how a probe proves it tried): run each probe a second time against the app's own origin, where the interceptor records the request, and assert it arrived. Probes the interceptor cannot see (WebSocket, preconnect, service worker) check the API's own failure signal, or that the API exists. Not a plain-WebView control with the proxy cleared: the proxy is process-wide, and a failure mid-test could leave later tests unlocked.
2. Decided 2026-12-05 (issue 29, the title): "*name* says", as browsers do with the site's name. The message stays the body.
3. Decided 2026-12-05 (issue 31, the message): "WebView is not available right now. It may be updating. Try again in a minute." A new state, since `CannotKeepOffline` tells the user to update WebView.
4. Decided 2026-12-05 (issue 41, where an effort the type lacks is handled): in the model form only. It opens with model default selected and Save stores that. Calls keep the saved effort until then, which keeps the spec's "Any never swaps one level for another." Reading it as model default in the library would change calls silently.
5. Decided 2026-12-05 (issue 42, reject or clean the key): reject it with "The key has a space or line break in it. Paste it again." Inner spaces are more likely a bad paste than a key to fix.
6. Decided 2026-12-05 (issue 43, spec or code): reword the spec. A limit on the whole call would cut off long streams, and a limit on the lookup alone needs a `Dns` that runs it on another thread. Slow lookups are rare, and the 2-minute read limit still ends the call.

## Progress log

- 2026-12-05: review run; issues 28 to 44 logged, seven set aside, plan drafted for the ten kept.
- 2026-12-05: the human accepted the plan and every suggested answer.
- 2026-12-05: Phase 1 started. Change-cost check: no signal. Issue 35 done (uncommitted): the test failed first because the manifest did not parse, then passed. Work stopped at a usage limit.
- 2026-12-05: Phase 1 built. How changed, not what: issue 31's screen test needed `AppScreen` to take the WebView builder. The code review's points went into issues 45 and 46.

## Handoff

Phase 1 awaits the human's review: issues 28, 29, 31, and 35 are fixed and archived, in one `[feature]` commit. Issue 46 (an app named "Any" gets "Any says" dialogs) needs the human's decision; it is not part of this plan unless they add it.

Once Phase 1 is approved, Phase 2 is next. The human accepted every suggested answer in Open questions on 2026-12-05. The planned spec rules are in `docs/spec/settings.md`, marked *(planned)*. The issue 43 rewording in `docs/spec/llm.md` has no marker; write it in Phase 2.

First step: follow `docs/feature-forge.md` for Phase 2, starting with issue 44 (`app/src/test/kotlin/com/stungeye/any/testing/FakeLlm.kt`), so the later tests run on a fake that matches the library. Phase 2 needs no emulator work beyond the standard device run, but the key tests named under its Core rules must stay green.
