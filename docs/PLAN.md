# Plan: Sync

Status: Phase 2 awaiting review. Accepted 2026-12-12.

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

Written into `docs/spec/` and marked *(planned)*: all of `sync.md`, the Shared repo form in `settings.md`, the callers' own secrets in `llm.md`, and the Sync button in `runtime.md`. Building Phase 1 also takes *(planned)* off the repo-token core rule in `overview.md`.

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

- [x] `:llm`: a small public secret store over `EncryptedKeyFiles`, with its own folder in `noBackupFilesDir` and its own Keystore alias prefix. Device tests first: the file does not hold the secret, it reads back after a restart, delete removes it, and neither a secret nor a provider key can be read through the other. Provider keys saved before still read.
- [x] `:app`: `apps/SharedRepo.kt`, an interface and its file store. The folder URL is kept in `filesDir`, so it is backed up. The token goes to the secret store. JVM tests first: it saves the URL written one way, a missing or damaged file reads as no repo, and `toString` never shows the token.
- [x] `ui/sharedrepo/`: route, form, and ViewModel, after `ui/provider/`. JVM and Robolectric tests first: a URL that is not a GitHub folder is refused, an empty token field keeps the saved token, a token with a space or line break is refused, "Token saved" shows with no way to see it, deleting asks first, and a failed save says so.
- [x] Settings row and navigation. Robolectric test first for the row ("Not set", the URL, and "Token saved"). Device test first: save a repo and token, leave, return, and see both still set.

Findings:

- `SharedRepo.read()` says only whether there is a token. Phase 2 has to add a way to read it, as a `GitHubToken`, whose `toString` hides it.

### Phase 2: Sync

Goal: one tap installs and updates the repo's apps, and says what it did.
Needs from the human, before the review: a private test repo with two or three apps, and a fine-grained token with read-only Contents access to it. The human types the token on the phone.
Core rules: apps never see the token, and it goes only to GitHub. Proved by the tests marked *(core)*.

#### Checkpoint 2a: The sync engine

- [x] `AppInfo` gets the git hashes of the files it came from, and `changedOnPhone`, false by default. Tests first: an old `app.json` still loads, `AppImporter` records the hashes of the bytes it fetched and clears the mark, `Generator` sets the mark on a change or fix, and Undo puts back the old values.
- [x] `apps/GitHubRepo.kt`: lists the tree and fetches a file by hash, with the token if there is one. `MockWebServer` tests first: 401, 404, other errors, offline, a truncated tree, a file over its limit, a subfolder, and a token with a character a header cannot hold, which counts as refused and never throws. *(core)* A redirect to a second server sends it nothing.
- [x] `apps/AppSync.kt`: compares the repo with `AppStore` and installs, updates, skips, or leaves each app. One test first for each rule in `sync.md`, including that an unchanged app is not downloaded, and that apps saved before an error stay and are listed.
- [x] *(core)* A JVM test with a fake GitHub that echoes the token in every answer: no sync result or saved file holds it. A test that `BridgeHttp` sends no `Authorization` header to `api.github.com` unless the app set one.

Findings:

- Tidied first: Import's checks and save moved to `apps/AppInstaller.kt`, so Sync follows the same rules.
- `AppSync.sync()` gives a `SyncResult`: the names of the apps in each group, a count of those gone from the repo, and why it stopped, if it did.
- Added while building: a shared folder with no apps in it (or that is not there) stops with `NO_APPS`, because "up to date" would hide a wrong URL. A 403 with a token counts as refused, unless it is a rate limit, because that is what GitHub's docs give for a token without Contents access. A redirect, which GitHub sends for a renamed repo, counts as not found.
- The core test made a check needed: an answer that holds the token is refused whole, so no app file or name can hold it.
- The review found no leak of the token, and no way to crash. It found two ways a phone change could be overwritten, now fixed: a change half-saved (the mark is now written first), and one saved while a sync runs (each app is now looked up just before it is compared). Any still cannot see a change saved while that same app downloads, so the Sync dialog must block the rest of Any while it runs.
- Accepted: GitHub can answer 403 for too many requests with nothing to say so, which then reads as a refused token. A symbolic link in the repo installs as its path text, as with Import.
- Issue 62 needs a decision: an owner or repo name typed in another case makes second copies.
- With no token, GitHub allows 60 calls an hour. A public repo with over about 25 new apps stops partway, and a later sync goes on from there.

#### Checkpoint 2b: The Sync button

- [x] `MainViewModel` and `MainUiState`: start, cancel, result. JVM tests first: with no repo set it says to set one in Settings, Cancel reads the list again, and the list shows new apps when Sync ends.
- [x] `ui/main/SyncDialog.kt` and a Sync button in the top bar. Robolectric tests first for each state: running, up to date, a long mixed result that scrolls, and each error in plain words.
- [x] Device check with the human's repo: the repo's apps install. One changed in the repo updates and keeps its data. One changed in both places is skipped and named. A bad token, airplane mode, and no repo set each give a plain message. Manual, because it needs a real private repo and token.

Findings:

- Tidied first: the main screen was one long function, so its top bar and list are now their own.
- Checked on the test emulator against the real GitHub, with the public samples folder and a throwaway test: six apps installed, a second sync was up to date, an app with other hashes updated and kept its grants, and one marked as changed on the phone was skipped. A made-up token, a folder with no apps, and airplane mode each gave their message.
- Checked by the human on the phone, 2026-12-12, with the private repo `stungeye/any-sync-test` and a read-only token: three apps installed and ran, one changed in the repo updated and kept its data, one changed in both places was skipped, and a bad token and airplane mode each gave their message. The message with no repo set is covered by a device test.
- The dialog alone does not block the rest of Any: it takes a moment to show, and so does the next screen. `Navigation.kt` now checks at each tap. A tap outside the dialog does nothing, because a second tap on the Sync button would have stopped the sync.
- The review found no leak and no likely way to overwrite a phone change. It found that a cancelled import or sync could still be saving when a sync or delete began, which could install an app twice or bring a deleted one back. Now a sync or a delete waits for the earlier ones, and `AppSync` allows one sync at a time. So a sync or delete just after a cancelled import may wait for that import's last call to end. Import itself does not wait, so it works as before: cancelling a sync mid-save, then importing the same new app before that save ends, could still make two.
- Accepted: if Android ever runs two copies of the main screen at once, one could change an app while the other syncs. Nothing in Any opens a second one.
- The reviewer checked the fixes too, and found that Cancel had to wait for a hung name lookup, such as on Wi-Fi with no DNS. `GitHubRepo` now makes its calls on OkHttp's threads, so Cancel never waits.
- Issue 63 logged: Import and Delete can be tapped while another screen opens. Issue 64 logged: after an emulator crash, the device tests rerun with old data.

## Open questions

1. Decided 2026-12-12: no guide for Claude Code in the shared repo in this plan. Once Sync works, write one (the app format and the bridge) as a small change of its own.
2. Decided 2026-12-12: after Undo of a repo update, the next Sync updates the app again. Sync only runs on a tap, and Undo works again after it.
3. Decided 2026-12-09: one way, repo to phone. Confirmed 2026-12-12: sending changes back is roadmap step 6, a plan of its own. The stored hashes and the phone-change mark are what it needs, so build nothing extra for it now. It will have to revisit decision 2.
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
- 2026-12-12: plan accepted. Two-way sync joined the roadmap as step 6.
- 2026-12-12: Phase 1 built and reviewed. The review found no leak. Issues 60 and 61 logged.
- 2026-12-12: the human OK'd Phase 1.
- 2026-12-12: checkpoint 2a built and reviewed. Issue 62 logged.
- 2026-12-12: checkpoint 2b built and reviewed, all but the check with the human's private repo. Issues 63 and 64 logged.
- 2026-12-12: the human's check with a private repo passed on the phone.

## Handoff

Phase 2 is built and waits for the human's OK. Sync works from the main screen, and is checked with a public and a private repo.

Left to do, with the human:

1. Issue 62 needs their decision: should Sync ignore the case of owner and repo names? If so, the rule for which app came from a folder is in `AppSync` (twice) and `AppInstaller`, so put it in one place first.
2. Their OK for Phase 2. It is the last phase, so then follow step 7 of `docs/feature-forge.md`.

Gotcha: key and secret files, Keystore aliases, and the name `github-token` must not change, or what is saved is lost (`docs/technical-details.md`, Persistence and backup).
