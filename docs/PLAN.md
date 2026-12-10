# Plan: Sync

Status: DRAFT 2026-12-09.

## Goal

Install and update the apps that Claude Code pushes to one shared private GitHub repo, with one tap, so no app needs its folder URL pasted into Import.

## Constraints

- One way only: repo to phone. Nothing on the phone is pushed to the repo. Pushing back waits for a later plan.
- One shared repo. It may be private, so Any stores a GitHub token for it.
- Sync runs only when the user taps Sync. Nothing runs on launch or in the background.
- An app changed on the phone since its last sync is skipped, and Sync says so. The repo never overwrites a phone change.
- The token is encrypted, kept out of backups, sent only to GitHub, and never seen by apps (core rule in `docs/spec/overview.md`).
- Import by URL stays as it is: public repos only.

## Spec changes

- `docs/spec/sync.md` (new): Sync's purpose, behaviour, the repo layout Claude Code writes, and decisions.
- `docs/spec/overview.md`: the repo-token core rule loses *(planned)* once built. Roadmap step 5 marked done at the end. Add `sync.md` to the "exist so far" line.
- `docs/spec/settings.md`: Settings gets a shared repo section: the repo URL and its token.
- `docs/spec/runtime.md`: the main screen gets a Sync button. The 2026-12-02 decision "Private repos need a stored token, which waits for Sync" points to `sync.md`.

## Starting point

- `apps/AppImporter.kt` fetches `app.json`, `app.html`, and `spec.md` from `raw.githubusercontent.com` with no auth, checks them, and saves a new app or updates the one with the same `AppInfo.sourceUrl`. Its checks and limits are the ones Sync needs.
- `apps/GitHubFolder.kt` parses `github.com/<owner>/<repo>/tree/<branch>/<path>` and writes it one way (`url`).
- `apps/FileAppStore.kt` keeps one previous version per app for Undo. A save does not touch `grants.json`.
- `ui/main/` has the import dialog and its cancel handling in `MainViewModel`.
- Encrypted storage is in `:llm` and all `internal`: `KeyVault`, `EncryptedKeyFiles`, `KeyCipher`, `KeystoreCipher`. It ties each key to a provider's ID and host. `:app` has no way to store a secret yet.

## Phases

Not written yet. Waiting on the open questions.

## Open questions

1. Open: how does Any find the apps in the repo? Suggested: no manifest. Any lists the repo with one GitHub API call (the git tree) and treats each folder holding `app.json` as an app. Claude Code has nothing extra to keep in step, and the tree gives each file's hash, so Any fetches only apps that changed. Alternative: a manifest file at the repo root that lists each app's folder.
2. Open: how does Any know an app changed on the phone? Suggested: on each sync, store the git hashes of the files it saved in the app's `app.json`. Next time, hash the app's own files the same way. If they differ, the phone changed it. Undo back to the synced version makes them match again.
3. Open: what is set in Settings? Suggested: a "Shared repo" section with the repo's folder URL, in the same form as Import (`https://github.com/owner/repo/tree/main`, or a subfolder to sync only that), and a token field like the provider key field. A fine-grained token with read-only Contents access to that one repo is enough.
4. Open: an app removed from the repo. Suggested: it stays on the phone with its data, and stops syncing. Sync's result counts it ("1 app is no longer in the repo").
5. Open: an app deleted on the phone that is still in the repo. Suggested: the next Sync installs it again, as a new app with no saved data. To remove it for good, remove it from the repo.
6. Open: how does the user get the repo version of a skipped app? Suggested: not in this plan. Sync's result names the skipped apps. A later plan can add "Use repo version".
7. Open: where does the token's encrypted storage live? Suggested: give `:llm`'s vault a small public secret store that `:app` can use, rather than copy the cipher code. Decide when writing the phases.
8. Open: what tells you it works on the device? Suggested: set the repo and token in Settings, tap Sync, and the repo's apps appear. Change one in the repo and Sync: it updates and keeps its data. Change one on the phone, change it in the repo, and Sync: it is skipped and named. Bad token, offline, and no repo set each give a plain message.
9. Decided 2026-12-09: one way, repo to phone. Pushing back is bigger and can wait.
10. Decided 2026-12-09: a private repo with a stored token, which builds the planned repo-token core rule.
11. Decided 2026-12-09: a Sync button only. Nothing runs on launch or in the background.
12. Decided 2026-12-09: an app changed on the phone is skipped, and Sync says so, so a phone change is never lost.

## Progress log

- 2026-12-09: planning started. First round of questions answered (decisions 9 to 12).

## Handoff

Planning, round 2. Decisions 9 to 12 are settled. Questions 1 to 8 wait on the human. Once they are answered and the human says "mind meld confirmed", write the phases, then `docs/spec/sync.md`, following `docs/mind-meld.md` 4a. No code has changed.
