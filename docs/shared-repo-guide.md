# Apps for Any

This repo holds small apps for Any, an Android app that runs each one in its own sandboxed web page. Any's Sync button installs and updates them on the user's phone.

This file is a copy of `docs/shared-repo-guide.md` in `stungeye/Any`. Change it there, then copy it here.

## Before you write or change an app

Any's generator prompt describes the app format. Print it, and read all of the output, not a summary of it:

```sh
curl -fsS https://raw.githubusercontent.com/stungeye/Any/main/app/src/main/assets/generator/system.md
```

If that fails, stop and tell the user. Do not work from memory.

The prompt is written for an LLM that replies with text, not files. Here is how to read each section:

- `# The app format`, `# The page's limits`, `# Styling`, `# The bridge`, and `# Time and sound` apply as written.
- `# Changing an app` applies, except what it says about the message and the tagged blocks: read and edit the files here.
- `# Your reply` does not apply.

## Where apps go

One folder per app, under the folder set in Any's settings. Use `apps/` unless the user names another, and tell them which you used. Apps can be at any depth. Name a folder in lower case with hyphens, such as `word-keeper`.

```text
apps/
  tally/
    app.json
    app.html
    spec.md
```

- File names must match exactly, in lower case.
- Every folder with an `app.json` is an app, so put that file nowhere else.
- Any reads only these three files. Put all styles, scripts, and images inside `app.html`.
- Never move or rename an app's folder unless the user agrees. Any takes it for a new app with no saved data, and the old one stops updating. To change the name the user sees, change `name` in `app.json`.

## Check before you commit

Any refuses an app that breaks one of these. They are the outer limits: the prompt asks for more, such as a much shorter `spec.md`.

- `app.json` is valid JSON and has a `name` that is not blank.
- `app.html` exists and is at most 1 MB.
- `app.html` does not contain `<!doctype` or an `<html>` tag anywhere, even in a script or a comment.
- `spec.md`, if there is one, is at most 100 KB.

Then try the app in a browser at phone width, about 400 pixels. Make a throwaway test page outside the repo. It is a whole page with:

- `<html data-theme="light">` and a viewport tag.
- Any's two CSS files, in the order below. Download them and put them in the page: GitHub does not serve them as stylesheets.
- Made-up values for the `--any-*` colours the prompt lists. Without them, buttons and fields are invisible.
- A stand-in `any` that gives made-up answers and errors.
- `app.html`, inside `<body>`.

```text
https://raw.githubusercontent.com/stungeye/Any/main/app/src/main/assets/any/pico.classless.min.css
https://raw.githubusercontent.com/stungeye/Any/main/app/src/main/assets/any/any.css
```

Look at a screenshot of each screen, then again with `data-theme="dark"` and with a larger font on `<html>`. Watch the buttons: the base CSS makes `button[type=submit]` full width, and a plain `button { width: auto }` does not undo it.

Tell the user what you could not check, such as Any's own dialogs, and what to try on the phone.

## How apps reach the phone

- Any reads the branch set in its settings, usually `main`. Only pushed commits count. Commit each finished change, but push only if the user has said you may.
- The user taps Sync. Nothing updates by itself.
- An update keeps the app's saved data, model, and approved hosts.
- The user can also change an app on the phone. That version is not in this repo, and Any then skips the app when it changes here too. If Sync says an app was skipped, tell the user they can tap "Undo last change" in the app's menu, then Sync again. That drops their phone change. It goes back one step only. After two or more phone changes, importing the app's folder again does the same job and keeps its data, but works only for a public repo. In a private one, the app must be deleted and synced again, which loses its data.
- Deleting a folder here leaves the app on the phone. Deleting an app only on the phone brings it back at the next Sync, without its data.

## Keys and private data

- Never commit an API key, token, or password, not even in a private repo or a comment.
- `any.llm` needs no key: Any holds it.
- If a service called with `any.fetch` needs a key, have the app ask for it on the phone and keep it in `localStorage`. Never ask the user to paste it to you.
- If this repo is public, so is everything in an app. Leave out names, addresses, home server names, and other private details.
