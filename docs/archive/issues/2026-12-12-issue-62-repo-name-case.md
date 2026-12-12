## Issue 62: An owner or repo name in another case makes Sync install every app again (Low)

Status: FIXED 2026-12-12. Identified: 2026-12-12. Effort: Small.

- Files: `apps/AppSync.kt`, `apps/AppInstaller.kt`, `apps/GitHubFolder.kt`
- GitHub ignores case in owner and repo names, but Any keeps them as typed. Say Tally was imported from `github.com/Owner/repo/...`, and the shared repo is set as `github.com/owner/repo/...`. Sync installs a second Tally with no saved data, and the first never updates again. `runtime.md` (2026-12-03) accepts this for Import, one app at a time. Sync does it to every app at once.
- Possible direction: compare the owner and repo without case when matching an app to its folder. Branches and paths do differ by case.
- Acceptance: a JVM test that Sync updates an app whose `sourceUrl` has the owner in another case, or the human decides to keep it.

### Repair

- The human decided to fix it, for Import too.
- `GitHubFolder.isAt` and `holds` are now the one place that says whether a URL is a folder's, or inside it. They ignore case in the owner and repo, and keep it in the branch and path.
- An app keeps the URL it was saved with until its next update.
- Phones that already have two copies keep both. Sync and Import then update the first by name.
- Tests: two in `AppSyncTest` (the app updates and keeps its ID, and is counted once it leaves the repo), two in `GitHubFolderTest`.
- Files: `apps/GitHubFolder.kt`, `apps/AppSync.kt`, `apps/AppInstaller.kt`, `docs/spec/runtime.md`, `docs/spec/sync.md`.
