# Plan: App runtime

Status: DRAFT 2026-12-02.

## Goal

Build roadmap step 2: store apps on the phone and run each one in a WebView, in its own origin, with no network. It gives the bridge, the generator, and sync a place to put apps and a way to run them.

Done on the phone: the main screen lists apps by name. Tapping one opens it full-screen under a thin top bar with its name and a back arrow. Back returns to the list. An app can be deleted after a confirm. Each app keeps its own saved data, and cannot see another app's.

## Constraints

- An app is two files in `filesDir/apps/<id>/`:
  - `app.html`: a body fragment: a `<style>` block, the markup, and a `<script>` block.
  - `app.json`: name, short description, and format version, as written by the app's author. Any's copy adds its own fields: a random ID, created and updated dates, shell version, and the source URL for an imported app.
- Any owns the rest of the page: the shell (`<head>`, charset, viewport, CSP, title), the base CSS, and later the bridge script. It builds the full page when the app loads.
- The base CSS styles semantic HTML with no classes. It also lays out the app frame: `body > header`, `main`, and `footer` make a full-height column, and only `main` scrolls. The LLM writes only the layout inside `main`.
- Each app runs in its own `https://` origin, served by Any's request interceptor. Deleting an app deletes its stored data.
- Apps reach nothing outside their own origin. The CSP header and the interceptor both block it. The bridge plan opens controlled access later.
- App folders are backed up like the settings file.
- Any ships with a few sample apps. They may be removed later.
- Apps can also be imported from a folder in a public GitHub repo, by pasting its URL. Only simple branch names (no `/`) are supported. Files come from `raw.githubusercontent.com`, which avoids the API rate limit.
- Importing the same URL again updates that app: new files, same ID, saved data kept. A different URL makes a new app.
- An import is rejected with a plain message if: the folder is not found, the repo is not public, the phone is offline, `app.html` is over 1 MB, `app.json` does not parse or has no name, or `app.html` is a full document (`<!doctype>` or `<html>`).
- Three sample apps are copied in on first launch: a tally counter, a to-do list, and a small grid game. They can be deleted and do not come back.
- The list is sorted by name. "No apps yet" shows when it is empty.
- Text in apps follows the phone's font size. The base CSS uses `rem`. The top bar's back arrow has a TalkBack label.
- Rotation keeps a running app as it is. If Android kills Any in the background, the app reloads from the start.
- `alert`, `confirm`, and `prompt` show as Material dialogs. An uncaught error or rejected promise shows a bar that can be dismissed and expanded to show the message. The shell captures these for the generator's fix loop later.
- The base CSS is Pico's classless build, bundled in the APK. A thin layer sets its colours from Any's theme (dynamic colour). Light or dark follows the phone.
- Every navigation away from the app's page is blocked, links included. Opening a link in the browser waits for the bridge.
- Not in this plan: the bridge, LLM calls, assigning a model to an app, generating or editing apps, rename, sync, private repos and tokens, opening links in the browser.

## Spec changes

- `docs/spec/runtime.md` is new: storing, listing, opening, importing, and deleting apps; the file format; the shell and base CSS; origins; no network; dialogs and errors.
- `docs/spec/overview.md`:
  - Core rule "Each app uses one saved model. An app may suggest one, but the user's choice wins." becomes "Each app that needs an LLM uses one saved model, which the user assigns." Generated apps do not suggest models (decided 2026-12-02).
  - "Each app runs in its own origin" loses *(planned)* when built.
  - The network rule gains a line: until the bridge, apps have no network at all.
- `docs/technical-details.md`: the runtime's pieces, the WebView setup, and the app folders under Persistence and backup.

## Core rules touched

- *Each app runs in its own origin, so apps cannot read each other's data.* Built here. Device test: app A writes `localStorage` and IndexedDB, app B cannot read them, and A's data is gone after A is deleted.
- *Apps reach the network only through Any.* Built here in its strictest form: no network at all. Device test: an app's `fetch`, `XMLHttpRequest`, image, and form post to an outside host all fail, and nothing reaches the network.

## Spike: one origin per app

Question: can each app get its own origin in the WebView, with nothing leaking to the real network? Run 2026-12-02 on the emulator (WebView on API 36.1), branch `spike/app-origins`. A server on the host logged every TCP connection and UDP packet that reached it.

Answers:

1. **Own origin: yes.** Two hosts served by `shouldInterceptRequest` keep `localStorage` and IndexedDB apart. Both `<id>.any.test` and `<id>.apps.any.stungeye.com` behave the same. Pages are a secure context, and `crypto.subtle` works.
2. **The interceptor alone is not enough.** It sees `fetch`, XHR, beacons, EventSource, iframes, form posts, and worker fetches, and can block them. It never sees WebSocket connections, `<link rel=preconnect>`, or a service worker's script fetch. Those reached the network.
3. **The CSP header works** for everything it covers: `fetch`, XHR, images, beacons, WebSocket, EventSource, frames, forms, workers, service workers, prefetch. It does not cover `preconnect`, which still opened a connection.
4. **A dead proxy closes the rest.** `ProxyController` (androidx.webkit) sends all WebView network traffic to a proxy. With it on, WebSocket, `preconnect`, and the service worker fetch went to the proxy, not the network. WebView's own background calls (`content-autofill.googleapis.com`) did too. In Any, the proxy is an address where nothing listens, so all of it fails. Any's own OkHttp calls are not affected.
5. **WebRTC leaks, and nothing above stops it.** An `RTCPeerConnection` sent STUN packets over UDP with the CSP and the proxy both on. CSP's `webrtc 'block'` is not supported ("Unrecognized directive"). An app could send data out this way (in a STUN host name or TURN user name).
6. **`WebStorage.deleteOrigin` is not enough.** It removed IndexedDB but not `localStorage`, even after a restart. Leftover data cannot reach another app, since app IDs are random and never reused, but the rule says deleting an app deletes its data.
7. **WebView profiles also isolate.** With one profile per app, two apps on the same host could not see each other's data. Deleting a profile failed with "Cannot delete in-use profile", even after `destroy()`, in the same process.
8. Not tested: cookies. A cookie set for the parent domain would be shared by every app, so cookies must be turned off (`CookieManager.setAcceptCookie(false)`). The core rule asks for that anyway.

Proposed design: three layers. The CSP header on every app page. An interceptor that answers every request and never returns `null`. A dead proxy for all WebView traffic. Mixed content stays blocked, and cookies are off.

Second spike, same day and branch:

9. **Removing WebRTC with a script is not airtight.** A document-start script (`WebViewCompat.addDocumentStartJavaScript`) removed the WebRTC APIs from the page and from `srcdoc` iframes. It does not run in a new `about:blank` iframe, or one filled by `document.write`. The app took `RTCPeerConnection` from such an iframe and sent STUN packets. Patching more ways in from JS is a losing game: `window[0]` and `javascript:` URLs cannot be patched. androidx.webkit 1.18 has no WebRTC setting.
10. **Wiping first, then `deleteOrigin`, works.** A page of Any's own at the app's origin cleared `localStorage`, `sessionStorage`, IndexedDB, and Cache Storage. After a restart the app's origin read nothing back, and another app's data was untouched. The old values stay in LevelDB's log file on disk until it compacts, but no web API can read them.
11. **Deleting a profile did not work as tried.** At the next launch, `deleteProfile` returned `false` and the data stayed. Not worth chasing, since wiping works.

## Open questions

1. Decided 2026-12-02: import from a public GitHub repo folder, as the last phase. Private repos and tokens wait for Sync, since tokens fall under the encrypted-storage core rule.
2. Decided 2026-12-02: the app format is `app.html` (body fragment) plus `app.json`, in one folder per app. Generated apps do not suggest a model. The user assigns one in the bridge plan.
3. Decided 2026-12-02: the own-origin rule is built here, after a spike.
4. Decided 2026-12-02: no network for apps until the bridge.
5. Decided 2026-12-02: rotation keeps the app; process death reloads it. JS dialogs are Material dialogs; errors show a bar. Pico classless themed from Any. All navigation away is blocked.
6. Decided 2026-12-02: generated apps do not suggest models, so the model core rule changes (see Spec changes).
7. Decided 2026-12-02: three sample apps (tally, to-do, grid game), copied in on first launch. Any assigns app IDs. Re-importing a URL updates that app. Import checks and messages as in Constraints. Text follows the phone's font size.
8. Open: how to tell apart two apps with the same name? Suggested: each list row shows the name, with the description as a second line. Two apps with the same name and description are rare; rename (generator plan) fixes it.
9. Open: what to do about WebRTC? Choices:
   - **A. Accept the gap for now (suggested).** Remove the WebRTC APIs from the page with the document-start script, so ordinary code cannot use them. Log the gap in `docs/no-fix-issues.md`: an app written to get around this can still send data out over WebRTC. It can never send keys, which apps never see. The generator's check step can flag `RTCPeerConnection` and `about:blank` iframes. Revisit before any public release.
   - **B. Close it fully.** Run apps in a second, small APK with no `INTERNET` permission, so its WebView cannot open any socket. The bridge then talks to Any across processes. Airtight, but two installs, and much more work.
10. Open: how to delete an app's data? Suggested: load a wipe page of Any's own at the app's origin, then `deleteOrigin` (proven in the second spike).
11. Open: which host name? Suggested: `<id>.apps.any.stungeye.com`. Both worked the same, and with the dead proxy neither is ever looked up. A domain we own can never belong to someone else.

## Progress log

- 2026-12-02: planning started. Round 1 answered: format, origins, no network, and the screens.
- 2026-12-02: round 2 answered: public GitHub import, lifecycle, dialogs and errors, base CSS, links.
- 2026-12-02: round 3 answered: sample apps, IDs and re-import, import checks, font size, spike time limit.
- 2026-12-02: origin spike run. Own origins work. Network needs CSP, interceptor, and a dead proxy. WebRTC and data deletion need a second short spike.
- 2026-12-02: second spike run. Wiping then `deleteOrigin` deletes an app's data. WebRTC cannot be fully blocked from JS.

## Handoff

Planning, after both spikes. Rounds 1 to 3 settled everything in Constraints. The spikes (branch `spike/app-origins`, results above) showed own origins work, that blocking the network needs three layers, that wiping then `deleteOrigin` deletes data, and that WebRTC cannot be fully blocked from JS. Open: questions 8 to 11, with question 9 (WebRTC) the big one. Next: the human answers them. Then write the phases and ask for "mind meld confirmed".
