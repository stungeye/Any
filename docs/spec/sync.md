# Spec: Sync

## Purpose

- As the user, I want the apps Claude Code pushes to my shared repo on my phone with one tap, so that I never paste a folder URL for each.
- As the user, I want to keep that repo private, so that my apps are not public.
- As Claude Code, I want to push an app as a plain folder, so that there is no list of apps to keep up to date.

## Behaviour

The shared repo and its token are set in Settings (`settings.md`).

Running a sync:

- Sync runs only when the user taps the Sync button on the main screen.
- A dialog shows a bar and Cancel, then the result. Cancel stops the sync and keeps the apps already saved. A tap outside the dialog does nothing.
- Nothing else in Any can be opened until the dialog closes, so no app is changed while a sync runs.
- With no shared repo set, it says to set one in Settings.
- The result names each app installed, updated, skipped, or failed. If nothing changed, it says everything is up to date. It says why an app was skipped.

What happens to each app:

- A new app in the repo is installed.
- An app whose files changed in the repo is updated. It keeps its saved data, model, and hosts, and the old version for Undo last change (`generator.md`). Only apps that changed are downloaded.
- Apps are matched by folder URL, as Import does (`runtime.md`), so an app imported from the shared repo is the same app.
- An app changed on the phone (Change app or Fix) and also in the repo is skipped. One changed only on the phone is left alone, and the result does not mention it. Undoing the phone change lets it update again.
- An app imported by a version of Any without Sync has no record of what was imported, so it counts as changed on the phone. Importing it again makes the record. Import reads only public repos, so in a private one such an app stays skipped, unless it is deleted and synced again.
- Undoing a repo update does not count as a phone change. The next sync updates the app again.
- An app removed from the repo stays on the phone, and the result counts it. Apps from outside the shared folder are not counted.
- An app deleted on the phone comes back on the next sync, as a new app with no saved data. To remove it for good, remove it from the repo too.

When something goes wrong:

- Import's checks and size limits apply (`runtime.md`). An app that fails one is named with the reason (by its folder, if it is not on the phone), and the others still sync.
- If the phone is offline, GitHub refuses the token, the repo or branch is not found, the repo has too many files for GitHub to list, or GitHub answers with another error, the sync stops and says why. Apps already saved stay, and are listed.
- If the shared folder holds no app, or is not there, the sync says so instead of "up to date".
- GitHub's own error text is never shown.

The token:

- It goes only to `api.github.com`, over HTTPS. Redirects are never followed.
- Apps never see it, and Import never uses it. An answer that holds it is refused, so it can never end up in an app.

## Contracts

The shared repo holds one folder per app, at any depth under the folder set in Settings. Every folder with an `app.json` is an app. The files in it are described in `runtime.md`.

```text
apps/
  tally/
    app.json
    app.html
    spec.md     (optional)
  weather/
    app.json
    app.html
```

Moving or renaming a folder makes a new app. The old one stays on the phone and stops syncing.

`docs/shared-repo-guide.md` tells Claude Code how to write these apps. Copy it into each shared repo as its `CLAUDE.md`, and again when it changes.

A fine-grained GitHub token with read-only Contents access to the one repo is enough. A public repo needs no token.

## Decisions

- 2026-12-09: one way, repo to phone. Saving phone changes to the repo is a later step, because it needs a token that can write, a way to settle conflicts, and folder names for apps made on the phone.
- 2026-12-09: a Sync button only. The user sees it run and what changed.
- 2026-12-09: an app changed in both places is skipped, so a phone change is never lost.
- 2026-12-12: no manifest of apps. GitHub lists the repo's files with a hash for each, so there is nothing to keep in step.
- 2026-12-12: an app removed from the repo stays, because deleting it would delete its saved data.
- 2026-12-12: the guide for Claude Code links to the generator prompt on GitHub and does not repeat the app format, so there is one copy to keep right. It needs Any's repo to stay public. A test fails if the prompt moves or its sections change.
