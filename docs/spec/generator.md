# Spec: Generator

## Purpose

- As the user, I want to describe an app in my own words and get one that works, so that I can make small tools on my phone.
- As the user, I want to ask for changes and fix errors the same way, and undo a change that went wrong, so that an app can grow without my writing code.
- As the LLM, I want each request to carry the app's code and a short spec of it, so that I change what was asked and keep the rest.

## Behaviour

Making an app:

- A New app button on the main screen opens a screen with a box for the description, a model picker that starts on the default saved model, and Make.
- With no saved models, the screen says "Add a model in Settings first." and Make is off.
- While the LLM writes, the screen shows about how many tokens have come and how long it has taken, with Stop. While the model thinks, only the time moves. Writing goes on while Any is in the background and through rotation. Back asks "Stop making this app?" first.
- When it is done, the new app opens in place of the screen, so Back goes to the list.
- A new app has no model or hosts yet, so its first call asks, as any app's does (`bridge.md`).

Changing and fixing an app:

- Change app, in the App screen's menu, opens the same screen, asking "What should change?". When it is done, the App screen loads the new version.
- Fix, on the error bar, opens it with the errors attached (up to 20 since the bar was last dismissed) and an optional note. The LLM gets each error's message, its place in `app.html`, and its full stack, with places in Any's shell marked as such, and an error with no place, such as a rejected promise, marked as having none *(planned)*. The note may be left blank.
- A change or fix keeps the app's saved data, model, and hosts.
- Undo last change, in the App screen's menu, puts back the version before the last save (a change, a fix, or a re-import), after asking. It shows only when there is one, and undoes one step. Saved data, model, and hosts stay as they are.
- App settings shows the real tokens in and out (thinking included) of the last make, change, or fix, when the provider sent them: "The last make or change used 12,100 tokens in and 3,450 out." A change that asked the LLM twice counts both calls. Undo puts back the earlier version's counts, and a re-import clears them. *(planned)*

The spec of an app:

- Each app may have `spec.md`: what it is for, the data it keeps and where, and how it behaves, in under about 40 lines.
- The LLM writes it with a new app, and rewrites it with each change or fix. An app without one gets one on its first change.
- Each sample app comes with one.
- App settings shows it, read-only and selectable, under "About this app".

Checks and failures:

- Nothing is saved unless the reply passes every check: it has every part, `app.json` parses and has a name, and `app.html` is a fragment (no `<!doctype` or `<html>`) under 1 MB.
- A change's edits apply all or none. If one does not match the current `app.html` exactly once, Any asks the LLM once more, saying which failed. If that fails too, nothing changes.
- A failed call, a failed check, or Stop saves nothing. The screen says why, and keeps what the user typed.
- A reply cut off by the model's token limit says: "The reply was cut off by the model's token limit. Raise it in Settings and try again."
- If Android kills Any while the LLM writes, the work is lost and nothing is saved.

What the prompt tells the LLM about apps:

- The app format and the page's limits (`runtime.md`), and the bridge (`bridge.md`). Never name or suggest a model.
- Measure elapsed time from `Date.now()`, not by counting timer ticks, because Any pauses an app's timers in the background.
- Pause sound when the page is hidden (`visibilitychange`), because Any only mutes it.
- On a change, keep saved data readable: keep storage keys and formats, or move old data to the new form.
- Any's CSS already lays out the `header`, `main`, and `footer` frame, so do not style `body`, `header`, `main`, or `footer` for layout. *(planned)*

## Contracts

`spec.md` is an optional third file in an app's folder, beside `app.json` and `app.html` (`runtime.md`). Import fetches it when the folder has one. It is plain Markdown for people and LLMs; nothing in Any reads its structure.

```markdown
# Pomodoro

A focus timer: 25 minutes of work, then a 5-minute break.

## Data
- `localStorage.sessions`: a JSON list of finished sessions, `{ start, minutes }`.

## Behaviour
- Start begins a work period. The time left is worked out from `Date.now()`.
- A chime plays when a period ends, and pauses while the page is hidden.
```

## Decisions

- 2026-12-05: the generator checks the reply, not the running app. Runtime errors are fixed through Fix on the error bar. A hidden test run may come later.
- 2026-12-05: changes come back as search/replace edits, not a whole new file, so small changes are quick and cheap and leave the rest alone. Plain-text edits need no tool calls in `:llm`.
- 2026-12-05: the LLM keeps a short `spec.md` for each app, so later requests know what the app is for and what data it keeps. It is a file, not a field in `app.json`, so people and Claude Code can read and edit it in a repo.
- 2026-12-05: one previous version, not a history. It covers the common case, a change that went wrong.
- 2026-12-05: the saved model's token limit is always sent, for generating too. A cut-off reply says to raise it.
- 2026-12-06: Any shows token counts, not cost. Only OpenRouter reports a cost, and a price list in Any would go stale. Counts cover the last save, not a running total, so they match what Undo puts back.
