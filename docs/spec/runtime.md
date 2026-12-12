# Spec: Runtime

## Purpose

- As the user, I want to see my apps in a list and open one with a tap, so that using an app is quick.
- As the user, I want each app to keep its own data, safe from the others and from the network, so that I can trust what I put in it.
- As the user, I want to import an app from a GitHub folder, so that apps written elsewhere (for example by Claude Code) reach my phone.
- As the bridge, the generator, and sync, I want one app format and one way to run it, so that each can build on it.

## Behaviour

The list:

- The main screen lists apps sorted by name. Each row shows the name, with the description as a second line. "No apps yet" shows when there are none.
- Six sample apps (a tally counter, a to-do list, a small grid game, and a chat, a weather app, and a home dashboard that use the bridge) are copied in on first launch. A deleted sample does not come back.
- A Sync button installs and updates the apps in the shared repo (`sync.md`).
- A New app button opens the generator, which writes an app from a description (`generator.md`).
- Deleting an app, from its row's menu, asks first: "Delete *name*?", then "Its saved data is deleted too. The data cannot be restored." It deletes the app's saved data, then the app.

Running an app:

- Tapping an app opens it full-screen under a thin top bar with its name, a back arrow, and a menu with App settings (`bridge.md`). Back returns to the list. The menu also has Change app and Undo last change (`generator.md`).
- Any builds the page from its own shell and the app's fragment. The base CSS styles plain HTML in Any's colours, light or dark as the phone is. Text follows the phone's font size.
- Rotation keeps the app as it is. If Android kills Any in the background, the app starts again from the beginning. Switching between light and dark, or changing the font size, also starts it again, in the new colours or size.
- While Any is in the background, the running app's timers stop. They go on when Any comes back. Audio is muted, but plays on silently, so it comes back further along.
- An app whose files cannot be read shows "This app could not be opened."
- `alert`, `confirm`, and `prompt` show as Any's own dialogs, titled "*name* says", so a page cannot pose as Any. The app waits until one is answered. Rotation keeps an open dialog.
- An uncaught error or rejected promise shows a bar: "Something went wrong." More errors before it is dismissed add a count, such as "(3 errors)". The bar floats over the bottom of the app. It keeps up to 20 errors, each with its full stack; a message or stack over 2,000 characters is cut short. Details shows the first error's message, its line and column in `app.html`, and the named functions that led to it. Fix sends the errors to the LLM (`generator.md`). The X dismisses the bar.
- If the page crashes or runs out of memory, Any keeps running, and the App screen says "This app stopped." Opening the app again starts it afresh.

Isolation and network:

- Each app has its own origin, so it cannot read another app's saved data.
- Apps reach nothing outside their own origin: no requests, no sockets, no links that leave the page. The bridge (`bridge.md`) is the one way out.
- WebRTC is removed from the app's page. An app written to get around this can still send data out over WebRTC (issue 17 in `docs/no-fix-issues.md`), and perhaps through DNS lookups (issue 20). It can never send keys, which apps never see.
- Cookies are off.
- If the phone's WebView cannot keep apps offline, no app opens. The App screen says: "Apps cannot open, because this phone's WebView cannot keep them offline. Updating Android System WebView may fix this."
- If WebView is not available, such as while it updates, the App screen says: "WebView is not available right now. It may be updating. Try again in a minute." Opening the app again tries again.
- Apps and their saved data are backed up.

Import:

- The main screen's import button asks for the URL of a folder in a public GitHub repo, such as `https://github.com/owner/repo/tree/main/apps/tally`, and imports the app in it. Only branch names without `/` work. A bar shows while it imports; Cancel stops it.
- Importing the same folder again updates that app and keeps its saved data, and keeps the old version for Undo last change (`generator.md`). The same folder written another way (without `https://`, with `www.` or a trailing `/`, or with the owner or repo name in another case) counts as the same. A different folder makes a new app, even with the same name.
- When it is done, the dialog closes and a message says "Imported *name*." or "Updated *name*."
- An import fails with a plain message under the URL, and changes nothing, if the URL is not a GitHub folder, the folder or a file is not found or the repo is not public (GitHub answers the same for both), the phone is offline, GitHub answers with another error, `app.html` is over 1 MB, `app.json` does not parse or has no name, or `app.html` is a whole page rather than a fragment (it has `<!doctype` or an `<html>` tag).
- If the folder has `spec.md`, it is imported too. One over 100 KB fails the import.
- A byte order mark at the start of `app.json` or `app.html` is ignored.

## Contracts

An app is a folder with two files, and an optional third, `spec.md`, which describes the app for people and LLMs (`generator.md`). The author writes:

`app.json`:

```json
{ "formatVersion": 1, "name": "Tally", "description": "Count things with one tap." }
```

Only `name` is needed. `formatVersion` is 1 if left out, and `description` is empty. Other fields are ignored, so an `id` in an imported `app.json` is never used.

`app.html`, a fragment that Any puts inside `<body>`. Use `header`, `main`, and `footer` for the frame; only `main` scrolls. Any's top bar shows the app's name, so the page does not repeat it.

```html
<style>
  main { display: grid; place-items: center; }
</style>
<main><button id="add">0</button></main>
<footer><button id="reset" type="reset">Reset</button></footer>
<script>
  const add = document.getElementById("add");
  add.textContent = localStorage.getItem("count") ?? "0";
  add.onclick = () => localStorage.setItem("count", (add.textContent = +add.textContent + 1));
  document.getElementById("reset").onclick = () => localStorage.setItem("count", (add.textContent = 0));
</script>
```

Uncaught errors and rejected promises are reported with their line in `app.html`, so line 1 is the fragment's first line.

The page may load only from its own origin, and may use inline `<style>` and `<script>`, plus `data:` and `blob:` images and media. It cannot load frames or workers, submit forms, use `eval`, or follow links.

The base CSS is Pico's classless build, which styles elements, not classes. A `type="reset"` button gets the secondary colours. Any's colours are CSS variables named after Material's colour roles, such as `--any-primary` and `--any-on-surface`. Pico's own variables, such as `--pico-primary-background`, are set from them.

Any adds its own fields to its copy of `app.json`: the app's ID, created and updated dates, shell version, the source URL of an imported or synced app, the git hash of each of its files, whether it was changed on the phone since (`sync.md`), and the token counts of the last make, change, or fix. Each app runs at `https://<id>.apps.any.stungeye.com`.

## Decisions

- 2026-12-02: the LLM writes a body fragment, not a whole page. Any owns `<head>`, so the parts that enforce the core rules cannot be left out or changed, and the output is smaller.
- 2026-12-02: the base CSS is Pico's classless build plus a thin layer of Any's colours and app frame. Plain HTML looks right with no classes, which saves tokens. Tailwind needs a build step the phone does not have.
- 2026-12-02: import from public repos only. Private repos need a stored token, which only Sync uses (`sync.md`).
- 2026-12-02: the WebRTC gap is accepted for now, because the only full fix is a second APK with no `INTERNET` permission. Revisit before any public release.
- 2026-12-03: an imported app is matched to an earlier import by its folder URL, written one way. Upper and lower case count in the branch and path, as they do on GitHub.
- 2026-12-05: the error bar keeps up to 20 errors since it was last dismissed, each with its full stack, and counts the rest, so Fix can send them all. Details still shows the first, which is usually the cause. This replaces the 2026-12-03 decision to keep only the first.
- 2026-12-12: upper and lower case do not count in the owner and repo names, because GitHub ignores case there. Otherwise one capital letter in the shared repo's URL would make Sync install every app again.
