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

Question: can each app get its own origin in the WebView, with nothing leaking to the real network? Time limit: 30 minutes of work, on the emulator, on branch `spike/app-origins`. If one origin per app does not work cleanly, stop and rethink before writing phases.

To find out:

1. Does WebView keep `localStorage` and IndexedDB apart for two hosts that are both served by `shouldInterceptRequest`?
2. Which host name to use? It must never resolve to someone else's site if the interceptor misses. Candidates: a subdomain of a domain we own (`<id>.apps.any.stungeye.com`), or a reserved name (`.test`, `.invalid`). Is the page a secure context, so `crypto.subtle` and similar APIs work?
3. If the interceptor answers every request, does anything still reach the network (service workers, prefetch, DNS)?
4. Does a CSP response header from the interceptor block `fetch` to an outside host?
5. Does `WebStorage.deleteOrigin` remove all of one app's stored data, and only that?

## Open questions

1. Decided 2026-12-02: import from a public GitHub repo folder, as the last phase. Private repos and tokens wait for Sync, since tokens fall under the encrypted-storage core rule.
2. Decided 2026-12-02: the app format is `app.html` (body fragment) plus `app.json`, in one folder per app. Generated apps do not suggest a model. The user assigns one in the bridge plan.
3. Decided 2026-12-02: the own-origin rule is built here, after a spike.
4. Decided 2026-12-02: no network for apps until the bridge.
5. Decided 2026-12-02: rotation keeps the app; process death reloads it. JS dialogs are Material dialogs; errors show a bar. Pico classless themed from Any. All navigation away is blocked.
6. Decided 2026-12-02: generated apps do not suggest models, so the model core rule changes (see Spec changes).
7. Decided 2026-12-02: three sample apps (tally, to-do, grid game), copied in on first launch. Any assigns app IDs. Re-importing a URL updates that app. Import checks and messages as in Constraints. Text follows the phone's font size.
8. Open: how to tell apart two apps with the same name? Suggested: each list row shows the name, with the description as a second line. Two apps with the same name and description are rare; rename (generator plan) fixes it.

## Progress log

- 2026-12-02: planning started. Round 1 answered: format, origins, no network, and the screens.
- 2026-12-02: round 2 answered: public GitHub import, lifecycle, dialogs and errors, base CSS, links.
- 2026-12-02: round 3 answered: sample apps, IDs and re-import, import checks, font size, spike time limit.

## Handoff

Planning, spike. Rounds 1 to 3 settled everything in Constraints. Question 8 (same-named apps) is open. Next: run the origin spike on `spike/app-origins`, write its answers here, then write the phases and ask for "mind meld confirmed".
