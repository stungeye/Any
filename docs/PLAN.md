# Plan: App runtime

Status: Phase 5 awaiting review.

## Goal

Build roadmap step 2: store apps on the phone and run each one in a WebView, in its own origin, with no network. It gives the bridge, the generator, and sync a place to put apps and a way to run them.

Done on the phone: the main screen lists apps by name. Tapping one opens it full-screen under a thin top bar with its name and a back arrow. Back returns to the list. An app can be deleted after a confirm. Each app keeps its own saved data, and cannot see another app's. An app can be imported from a folder in a public GitHub repo.

## Constraints

Format and storage:

- An app is two files in `filesDir/apps/<id>/`:
  - `app.html`: a body fragment: a `<style>` block, the markup, and a `<script>` block.
  - `app.json`: name, short description, and format version, as written by the app's author. Any's copy adds its own fields: a random ID, created and updated dates, shell version, and the source URL for an imported app.
- Any assigns each app a random ID, never reused.
- App folders and the apps' saved data are backed up like the settings file.

Running:

- Any owns the rest of the page: the shell (`<head>`, charset, viewport, title), the base CSS, the error hook, and later the bridge script. It builds the full page when the app loads.
- The base CSS is Pico's classless build, bundled in the APK. A thin layer sets its colours from Any's theme (dynamic colour), and light or dark follows the phone. It lays out the app frame: `body > header`, `main`, and `footer` make a full-height column, and only `main` scrolls. The LLM writes only the layout inside `main`.
- Each app runs at `https://<id>.apps.any.stungeye.com`, served by Any's request interceptor.
- Rotation keeps a running app as it is. If Android kills Any in the background, the app reloads from the start.
- Text in apps follows the phone's font size. The base CSS uses `rem`.
- `alert`, `confirm`, and `prompt` show as Material dialogs. An uncaught error or rejected promise shows a bar that can be dismissed and expanded to show the message. The shell captures these for the generator's fix loop later.

Isolation and network:

- Apps reach nothing outside their own origin, in three layers: a CSP header on every app page, an interceptor that answers every request itself, and a WebView proxy that points where nothing listens. Mixed content is blocked and cookies are off.
- Every navigation away from the app's page is blocked, links included.
- A script that runs before any app code removes the WebRTC APIs. This is not airtight (see the spike), and the gap is logged as a no-fix issue.
- Deleting an app first wipes its saved data with a page of Any's own at its origin, then calls `deleteOrigin`, then deletes its folder.

Screens and import:

- The list is sorted by name. Each row shows the name, with the description as a second line. "No apps yet" shows when it is empty.
- Three sample apps are copied in on first launch: a tally counter, a to-do list, and a small grid game. They can be deleted and do not come back.
- Apps can be imported from a folder in a public GitHub repo, by pasting its URL. Only simple branch names (no `/`) are supported. Files come from `raw.githubusercontent.com`.
- Importing the same URL again updates that app: new files, same ID, saved data kept. A different URL makes a new app.
- An import is rejected with a plain message if: the folder is not found, the repo is not public, the phone is offline, `app.html` is over 1 MB, `app.json` does not parse or has no name, or `app.html` is a full document (`<!doctype>` or `<html>`).

Not in this plan: the bridge, LLM calls, assigning a model to an app, generating or editing apps, rename, sync, private repos and tokens, opening links in the browser.

## Spec changes

- `docs/spec/runtime.md` is new: storing, listing, opening, importing, and deleting apps; the file format; the shell and base CSS; origins; no network; dialogs and errors.
- `docs/spec/overview.md`:
  - The model core rule becomes "Each app that needs an LLM uses one saved model, which the user assigns." Generated apps do not suggest models.
  - "Each app runs in its own origin" loses *(planned)* when built.
  - The network rule gains: until the bridge, apps have no network at all, except the WebRTC gap in `docs/no-fix-issues.md`.
- `docs/technical-details.md`: the runtime's pieces, the WebView setup, and the app folders and WebView data under Persistence and backup.
- `docs/no-fix-issues.md`: issue 17, the WebRTC gap.
- `docs/build-and-release.md`: the smoke test gains opening and deleting a sample app.

## Core rules touched

- *Each app runs in its own origin, so apps cannot read each other's data.* Built in Phase 2. Device test: app A writes `localStorage`, IndexedDB, and Cache Storage, app B reads none of it, and A's data is gone after A is deleted.
- *Apps reach the network only through Any.* Built in Phase 3, as no network at all. Device test: a test app tries `fetch`, XHR, an image, a beacon, a WebSocket, EventSource, an iframe, a form post, a worker, a service worker, `preconnect`, and a link, all aimed at a server in the test. The server receives nothing. WebRTC is the logged exception: the test checks only that `RTCPeerConnection` is gone from the page.

## Spike findings

Run 2026-12-02 on the emulator (WebView on API 36.1). Code on branch `spike/app-origins`. A server on the host logged every TCP connection and UDP packet that reached it.

- **Own origins work.** Hosts served by `shouldInterceptRequest` keep `localStorage` and IndexedDB apart. `<id>.any.test` and `<id>.apps.any.stungeye.com` behave the same. Pages are a secure context, so `crypto.subtle` works.
- **The interceptor alone leaks.** It never sees WebSocket, `<link rel=preconnect>`, or a service worker's script fetch.
- **The CSP header** blocks everything it covers, but not `preconnect`. CSP's `webrtc` directive is not supported.
- **A dead proxy** (`ProxyController`, androidx.webkit) catches WebSocket, `preconnect`, the service worker fetch, and WebView's own autofill calls. Use `removeImplicitRules()` so loopback goes to the proxy too. It does not affect Any's OkHttp calls.
- **WebRTC leaks** past all three layers (UDP). A document-start script removes the APIs from the page and `srcdoc` iframes, but not from a new `about:blank` iframe or one filled by `document.write`. `window[0]` and `javascript:` URLs cannot be patched from JS. androidx.webkit 1.18 has no WebRTC setting.
- **Deleting data:** `deleteOrigin` alone leaves `localStorage`. Wiping first (clear `localStorage`, `sessionStorage`, IndexedDB, Cache Storage from a page at the origin), then `deleteOrigin`, left nothing readable after a restart, and another app's data was untouched. Old bytes stay in LevelDB's log until it compacts. Deleting a WebView profile did not work as tried.
- Not tested: cookies. A cookie set for the parent domain would be shared by every app, so cookies are off.

## Starting point

- `MainScreen` (`ui/main/`) is stateless and shows only "No apps yet" and the gear. It has no ViewModel. `MainNavigation` has entries for Main, Settings, EditProvider, and EditModel.
- `AnyApplication` builds the one `Llm`. Nothing else is built there yet.
- No WebView, androidx.webkit, or assets yet. `:app` has `INTERNET` through `:llm`.
- Backup rules are empty, so `filesDir` and `app_webview` are both backed up.
- Tests: `MainScreenTest` (Robolectric), `MainNavigationTest`, `NavigationTest`, `MainActivityTest` (device), and a shared `MainDispatcherRule` and `FakeLlm` in `testing/`.
- androidx.webkit 1.18.0 is the latest stable on Google Maven (2026-12-02).

## Phases

### Phase 1: Store and list apps

Goal: the main screen lists stored apps, the samples arrive on first launch, and an app can be deleted.
Needs from the human: the wording of the delete confirm. Decided 2026-12-02: "Delete <name>?", then "Its saved data is deleted too. The data cannot be restored."
Core rules: none.

- [x] `apps/AppStore.kt`: an interface to list, read, save, and delete apps. `apps/FileAppStore.kt` keeps them in `filesDir/apps/<id>/`, and writes each file to a temporary file first, then moves it into place. First tests (JVM, temp folder): a saved app lists back with its fields; the list is sorted by name; a folder with a bad or missing `app.json` is left out, not fatal.
- [x] `apps/SampleApps.kt`: copies the three samples from `assets/samples/` on first launch, once. Tests: they appear on the first run; a deleted sample does not come back on the next run. Sample content can stay simple until Phase 2 can run it.
- [x] `ui/main/`: a `MainViewModel` and `MainRoute`. `MainScreen` takes the list: name and description per row, or "No apps yet". A row menu offers Delete, with a confirm. Tests: ViewModel (JVM), screen states (Robolectric).
- [x] Device test: on a fresh install the three samples are listed; deleting one removes it from the list and its folder.

Findings:

- Device tests share one install per run. `AppListTest` puts back the sample it deletes, so other tests still see all three. New device tests that delete apps should do the same.
- The grid game sample is Grid Flip. Phase 2 rewrites all three samples against the shell.
- Not checked: the release build. `kotlinx.serialization` is new in `:app`, so the next release smoke test checks the list there.

### Phase 2: Run an app in its own origin

Goal: tapping an app runs it, themed, in its own origin, and deleting it wipes its saved data.
Needs from the human: a look at the three samples on the phone, light and dark.
Core rules: own origin. Device test as in Core rules touched.

- [x] `runtime/AppPage.kt`: builds the full page from the fragment, the app's name, the shell version, and the theme colours. Plain Kotlin. Tests: the fragment sits inside `<body>`; the title is the app's name, escaped; theme colours appear as CSS variables.
- [x] `runtime/AppRequests.kt`: answers every request for `https://<id>.apps.any.stungeye.com`: `/` is the page, `/any/base.css` is Pico plus Any's layer, and everything else is 404. Never returns `null`. Tests (JVM): each path, and a request for another host.
- [x] `ui/app/`: `AppRoute` and `AppScreen` with a top bar (name, back arrow with a TalkBack label) over the WebView. A new `OpenApp(id)` key in `NavigationKeys.kt`. WebView settings: JavaScript and DOM storage on; file and content access off. Text follows the phone's font size. Rotation keeps the page (device test: a counter's value survives rotation).
- [x] Deleting an app wipes its data: Any loads its own wipe page at the app's origin, then calls `deleteOrigin`, then deletes the folder.
- [x] Device test for the own-origin rule, with two test apps.
- [x] Check once on the emulator that a backup and restore brings back an app and its saved data (steps in `docs/build-and-release.md`, Backup check).
- [x] The three samples, written against the shell and base CSS.

Findings:

- Rotation keeps the page because `MainActivity` declares `configChanges` for size and orientation, so the activity is not recreated (matters for Phase 4's dialogs). Light or dark, and font scale, still recreate it.
- Device tests must wait on a page through the Compose rule (`awaitInApp`). A plain loop stops Compose drawing frames, so a tap never opens the app.
- An ID with capitals gets only 404s, and a test keeps it so: lower-casing it would let two apps share an origin. IDs come only from `AppId.random()`; Phase 5's import must keep it that way.
- Not checked: the release build, still (see Phase 1).

### Phase 3: Lock down the network

Goal: apps reach nothing outside their own origin.
Needs from the human: none.
Core rules: network. Device test as in Core rules touched.

- [x] The CSP header on every app page, from `AppRequests`. Test (JVM): the header is present and has no outside source.
- [x] Set a dead WebView proxy (`ProxyController`, `removeImplicitRules()`) once, before the first WebView. If the phone's WebView lacks the feature, apps do not open, and the screen says why.
- [x] Cookies off. Mixed content never allowed. Every navigation away from the app's page is blocked.
- [x] The document-start script that removes the WebRTC APIs.
- [x] The network device test, with a server on the device as the outside server.
- [x] Log issue 17 in `docs/no-fix-issues.md`: the WebRTC gap, and what would reopen it (a public release; the fix is a second APK with no `INTERNET` permission).

Findings:

- Each layer is needed: before it, a case of `AppNetworkTest` failed. The outside server counts TCP connections (`testing/OutsideServer.kt`); add a case there for any new way out.
- If WebView cannot run the WebRTC script, `newAppWebView` leaves JavaScript off. Robolectric's WebView cannot, so screen tests run with JavaScript off.
- Issue 19 (a crashed renderer takes Any down) has its lint suppressed in `AppWebView.kt`; Phase 4 is a natural home. Issue 20 (DNS lookups unchecked) is open.
- Not checked: the release build, still (see Phase 1).

### Phase 4: Dialogs and errors

Goal: JS dialogs look native, and app errors show instead of failing silently.
Needs from the human: the wording of the error bar. Decided 2026-12-03: "Something went wrong in this app." The bar keeps the first error since it was last dismissed, and counts the rest. Issue 19 joins this phase.
Core rules: none.

- [x] `alert`, `confirm`, and `prompt` as Material dialogs, through `WebChromeClient`. Rotation with a dialog open does not leave the page stuck.
- [x] The shell's error hook (`error` and `unhandledrejection`) reports to Any. The error bar can be dismissed and expanded. Tests: the parsing in plain Kotlin; the bar in Robolectric; a device test with an app that throws.
- [x] Issue 19: a crashed renderer no longer takes Any down. The App screen says "This app stopped." Device test: load `chrome://crash` into an app's WebView.

Findings:

- Dialogs, errors, and crashes reach the ViewModel through `PageListener`. Its state lives only as long as the WebView: `onClosed` cancels an open dialog and clears the errors.
- Errors reach Any through a `WebMessageListener` named `anyErrors`, limited to the app's origin. The bridge can use the same mechanism.
- Not checked: the release build, still (see Phase 1).

### Phase 5: Import from GitHub

Goal: paste a public GitHub folder URL and get the app.
Needs from the human: a public repo folder to try on the phone. Decided 2026-12-03: Any's own Tally sample, `https://github.com/stungeye/Any/tree/main/app/src/main/assets/samples/tally`.
Core rules: none.

- [x] `apps/GitHubFolder.kt`: parses `github.com/<owner>/<repo>/tree/<branch>/<path>` into raw file URLs. Tests: good URLs, a branch with `/`, other hosts, and junk.
- [x] `apps/AppImporter.kt`: fetches both files with OkHttp, checks them, and saves or updates the app. Tests with `MockWebServer`: each rejection in Constraints, a new import, and a re-import that keeps the ID.
- [x] An Import action on the main screen, with a URL field, progress, and the error messages.

Findings:

- A tidying first: `AppManifest.toInfo` builds Any's copy, for the samples and imports.
- In `app.json`, only `name` is required now; `formatVersion` defaults to 1 and `description` to empty. Unknown fields, such as an `id`, are ignored. The plan rejects only a missing name, so the rest needed defaults.
- GitHub answers 404 for a private repo, so "not found" and "not public" share one message. Two more failures had no message in the plan: GitHub answering with another error (such as 429), and a failed save.
- A done message ("Imported *name*." or "Updated *name*.") shows after an import, so a re-import that changes nothing visible still says it worked. Not in the plan's task list.
- `MainViewModel` used to replace the whole state when it re-read the list, which would close an open import dialog when a delete finished. It now updates only the list.
- Not checked: the release build, still (see Phase 1). The smoke test gains an import step, which also checks R8 with `AppManifest`'s defaults and OkHttp in `:app`.

## Open questions

1. Decided 2026-12-02: import from a public GitHub repo folder, as the last phase. Private repos and tokens wait for Sync, since tokens fall under the encrypted-storage core rule.
2. Decided 2026-12-02: the format is `app.html` (body fragment) plus `app.json`, in one folder per app. Generated apps do not suggest a model, so the model core rule changes. The user assigns one in the bridge plan.
3. Decided 2026-12-02: own origins and no network are built here.
4. Decided 2026-12-02: rotation keeps the app; process death reloads it. JS dialogs are Material dialogs; errors show a bar. Pico classless themed from Any. All navigation away is blocked.
5. Decided 2026-12-02: three samples, copied in on first launch. Any assigns IDs. Re-importing a URL updates that app. Text follows the phone's font size.
6. Decided 2026-12-02: WebRTC: remove the APIs with a document-start script, and log the gap as a no-fix issue. A second APK with no `INTERNET` permission would close it; revisit before any public release.
7. Decided 2026-12-02: list rows show the description under the name; deletion wipes, then `deleteOrigin`; the host is `<id>.apps.any.stungeye.com`.
8. Decided 2026-12-02: the apps' saved data is backed up, since it is what the user typed into them. Phase 2 checks a backup and restore once on the emulator.

## Progress log

- 2026-12-02: planning started. Three rounds of questions answered.
- 2026-12-02: two spikes run on `spike/app-origins`. Own origins work; the network needs three layers; WebRTC cannot be fully blocked from JS; wiping then `deleteOrigin` deletes data.
- 2026-12-02: WebRTC gap accepted for now. Phases written.
- 2026-12-02: plan accepted. `docs/spec/runtime.md` written, with its rules marked *(planned)*.
- 2026-12-02: Phase 1 built: app store, samples, and the list with delete. Delete confirm wording from the human.
- 2026-12-02: Phase 1 approved by the human.
- 2026-12-03: Phase 2 built: apps run in their own origin, themed with Pico, and deleting wipes their data. androidx.webkit moved to Phase 3, since the wipe does not need it.
- 2026-12-03: Phase 2 approved by the human.
- 2026-12-03: Phase 3 built: CSP, dead proxy, navigation block, cookies off, and WebRTC removed. The network device test uses a plain socket server instead of `MockWebServer` (see Phase 3 findings).
- 2026-12-03: Phase 3 approved by the human.
- 2026-12-03: Phase 4 started. Error bar wording from the human. Issue 19 joins Phase 4.
- 2026-12-03: Phase 4 built: Material dialogs, the error bar, and a crashed page no longer takes Any down (issue 19 fixed).
- 2026-12-03: from the human's review, the error bar became a floating card in a banner layout, with clearer details. A second pass dropped the stack's places and the Hide details button, and centred the headline on its icon. A third put the X on the headline row. Sending errors to an LLM for repair is noted under the Generator in the roadmap.
- 2026-12-03: Phase 4 approved by the human.
- 2026-12-03: Phase 5 started. The human picked Any's own Tally sample folder for the phone check.
- 2026-12-03: Phase 5 built: import from a public GitHub folder, with a done message and a message for each failure.

## Handoff

Phase 5 awaits the human's review. It is the last phase; once it is approved, finish the plan (`docs/feature-forge.md`, step 7), and delete the `spike/app-origins` branch.

To try it: tap the import button on the main screen and paste `https://github.com/stungeye/Any/tree/main/app/src/main/assets/samples/tally`.
