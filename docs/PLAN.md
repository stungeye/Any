# Plan: Sync

Status: DRAFT 2026-12-12. Written in full. Waiting for the human's review.

## Goal

Install and update the apps that Claude Code pushes to one shared GitHub repo, with one tap, so no app needs its folder URL pasted into Import.

## Constraints

- One way only: repo to phone. Nothing on the phone is pushed to the repo.
- One shared repo. It may be private, so Any stores a GitHub token for it.
- Sync runs only when the user taps Sync. Nothing runs on launch or in the background.
- A phone change is never overwritten by Sync.
- Import looks and works the same: public repos only, and it never uses the token.
- Not in this plan: "Use repo version" for a skipped app, and more than one repo.

## Spec changes

`docs/spec/sync.md` (new):

- Sync finds every folder under the shared repo's folder that holds `app.json`. Each is one app, in the format in `runtime.md`. There is no manifest of apps.
- A new app is installed. An app whose files changed in the repo is updated, and keeps its saved data, model, hosts, and the old version for Undo. Only apps that changed are downloaded.
- Apps are matched by folder URL, as Import does, so an app imported from the shared repo is the same app.
- An app changed on the phone (Change app or Fix) and also changed in the repo is skipped and named. One changed only on the phone is left alone, with nothing said. Undo of the phone change lets it update again.
- An app imported before this version has no record of what was imported, so it counts as changed on the phone. Importing it again makes the record.
- Undo of a repo update does not count as a phone change: the next Sync updates the app again.
- An app removed from the repo stays on the phone. The result counts it. Apps from outside the shared folder are not counted.
- An app deleted on the phone comes back on the next Sync, as a new app with no saved data.
- Import's checks and size limits apply. An app that fails one is named with the reason, and the others still sync.
- If the phone goes offline or GitHub answers with an error, Sync stops and says why. Apps already saved stay, and are listed.
- Sync shows a dialog with a bar and Cancel, then the result. Cancel keeps the apps already saved.
- The token goes only to `api.github.com`, over HTTPS, and redirects are never followed. GitHub's own error text is never shown.

Other specs:

- `overview.md`: the core rule on tokens loses *(planned)*. Roadmap step 5 is done. `sync.md` joins the list, and its row says "repo layout", not "manifest format".
- `settings.md`: a Shared repo row in Settings opens a form with the folder URL and the token. The token field follows every rule of the provider key field.
- `llm.md`: the library can also keep a calling app's own secrets, apart from provider keys. Still, nothing public returns a provider key.
- `runtime.md`: the main screen gets a Sync button. The 2026-12-02 public-repos decision points to `sync.md`.

## Starting point

- `apps/AppImporter.kt` fetches from `raw.githubusercontent.com`, checks the files, and saves. Fetching, checking, and saving are private to it. Sync needs the last two.
- `apps/GitHubFolder.kt` gives one URL per folder. `AppInfo.sourceUrl` holds it.
- `Generator` saves a change with `app.info.copy(...)`, so a new `AppInfo` field carries over unless it is set there.
- `AppInfo` is read strictly: a new field needs a default, so older files still load.
- `:llm` encrypts keys with `EncryptedKeyFiles` and `KeystoreCipher`, both `internal`, in `noBackupFilesDir/llm/`.
- `ui/provider/` has the form to follow, with `TypedKey` and the secure field. `MainViewModel` has the import job and its Cancel.
- Checked against the live GitHub API on 2026-12-12, with a public repo:
  - `GET /repos/{owner}/{repo}/git/trees/{branch}?recursive=1` lists every file with its path, hash, and size, and a `truncated` flag.
  - `GET /repos/{owner}/{repo}/git/blobs/{hash}` with `Accept: application/vnd.github.raw+json` gives the raw file, and its git hash matches.
  - A bad token answers 401. A missing repo or branch answers 404. GitHub's docs say a private repo the token cannot read answers 404 too; not checked.

## Phases

### Phase 1: Shared repo settings

Goal: the user can save, change, and remove the shared repo and its token.
Needs from the human: nothing to start. At review, try the form on the phone.
Core rules: tokens are stored encrypted. Proved by the device tests in the first task. The rule on apps never seeing secrets is proved in Phase 2, when the token is first used.

- [ ] `:llm`: a small public secret store over `EncryptedKeyFiles`, with its own folder in `noBackupFilesDir` and its own Keystore alias prefix. Device tests first: the file does not hold the secret, it reads back after a restart, delete removes it, and neither a secret nor a provider key can be read through the other. Provider keys saved before still read.
- [ ] `:app`: `apps/SharedRepo.kt`, an interface and its file store. The folder URL is kept in `filesDir`, so it is backed up. The token goes to the secret store. JVM tests first: it saves the URL written one way, a missing or damaged file reads as no repo, and `toString` never shows the token.
- [ ] `ui/sharedrepo/`: route, form, and ViewModel, after `ui/provider/`. JVM and Robolectric tests first: a URL that is not a GitHub folder is refused, an empty token field keeps the saved token, a token with a space or line break is refused, "Token saved" shows with no way to see it, deleting asks first, and a failed save says so.
- [ ] Settings row and navigation. Robolectric test first for the row ("Not set", the URL, and "Token saved"). Device test first: save a repo and token, leave, return, and see both still set.

### Phase 2: Sync

Goal: one tap installs and updates the repo's apps, and says what it did.
Needs from the human, before the review: a private test repo with two or three apps, and a fine-grained token with read-only Contents access to it. The human types the token on the phone.
Core rules: apps never see the token, and it goes only to GitHub. Proved by the tests marked *(core)*.

#### Checkpoint 2a: The sync engine

- [ ] `AppInfo` gets the git hashes of the files it came from, and `changedOnPhone`, false by default. Tests first: an old `app.json` still loads, `AppImporter` records the hashes of the bytes it fetched and clears the mark, `Generator` sets the mark on a change or fix, and Undo puts back the old values.
- [ ] `apps/GitHubRepo.kt`: lists the tree and fetches a file by hash, with the token if there is one. `MockWebServer` tests first: 401, 404, other errors, offline, a truncated tree, a file over its limit, and a subfolder. *(core)* A redirect to a second server sends it nothing.
- [ ] `apps/AppSync.kt`: compares the repo with `AppStore` and installs, updates, skips, or leaves each app. One test first for each rule in `sync.md`, including that an unchanged app is not downloaded, and that apps saved before an error stay and are listed.
- [ ] *(core)* A JVM test with a fake GitHub that echoes the token in every answer: no sync result or saved file holds it. A test that `BridgeHttp` sends no `Authorization` header to `api.github.com` unless the app set one.

#### Checkpoint 2b: The Sync button

- [ ] `MainViewModel` and `MainUiState`: start, cancel, result. JVM tests first: with no repo set it says to set one in Settings, Cancel reads the list again, and the list shows new apps when Sync ends.
- [ ] `ui/main/SyncDialog.kt` and a Sync button in the top bar. Robolectric tests first for each state: running, up to date, a long mixed result that scrolls, and each error in plain words.
- [ ] Device check with the human's repo: the repo's apps install. One changed in the repo updates and keeps its data. One changed in both places is skipped and named. A bad token, airplane mode, and no repo set each give a plain message. Manual, because it needs a real private repo and token.

## Open questions

1. Open: does Claude Code need a guide in the shared repo, such as a `CLAUDE.md` with the app format and the bridge? Suggested: not in this plan. The format is in `runtime.md` and `bridge.md`. Write the guide once Sync works, as a small change of its own.
2. Open: Undo of a repo update is put back by the next Sync. Suggested: accept it. Sync only runs on a tap, and Undo works again after it.
3. Decided 2026-12-09: one way, repo to phone. Pushing back is bigger and can wait.
4. Decided 2026-12-09: a private repo with a stored token, and a Sync button only.
5. Decided 2026-12-09: an app changed in both places is skipped, and Sync says so.
6. Decided 2026-12-12: no manifest. The git tree lists the apps and the hash of each file.
7. Decided 2026-12-12: Any spots a phone change with a mark that `Generator` sets, not by hashing its own files. Any's `app.json` differs from the author's, and Import drops a byte order mark, so the hashes would not match. The user sees the same result, and Undo still clears it.
8. Decided 2026-12-12: an app removed from the repo stays. One deleted on the phone comes back.
9. Decided 2026-12-12: "Use repo version" waits for a later plan. The result names the skipped apps.
10. Decided 2026-12-12: the token uses `:llm`'s encryption through a small public store, so the cipher code is not copied.

## Progress log

- 2026-12-09: planning started. First round of questions answered.
- 2026-12-12: the human took every suggestion in round two. Checked the GitHub API. Phases written.

## Handoff

The plan is written and waits for the human's review. No code has changed. Once they accept it, follow the end of 4a in `docs/mind-meld.md`: set the status, write the spec changes into `docs/spec/` marked *(planned)*, and commit. Phase 1 then starts in a fresh session, with the `:llm` secret store and its device tests.
