# Issue Log

Open issues only. Each entry gives just enough context to fix it without repeating the investigation. Fix one with a mend brief from `docs/mind-meld.md`, or schedule it in a plan.

Next issue number: 65. Numbers are never reused.

Statuses:

- `OPEN`: logged, not scheduled.
- `PLANNED (Phase N)`: scheduled in `docs/PLAN.md`.
- `NEEDS DECISION`: waiting on a decision from the human.

Fixed issues move to `docs/archive/issues/` with status `FIXED YYYY-MM-DD`. Issues decided as not worth fixing move to `docs/no-fix-issues.md` with status `NO FIX PLANNED`.

Entry format:

```markdown
## Issue NN: Short problem statement (High | Medium | Low)

Status: OPEN. Identified: YYYY-MM-DD. Effort: Small | Medium | Large.

- Files: paths
- What is wrong, and how to see it.
- Possible direction.
- Acceptance: how we will know it is fixed.
```

Kotlin paths below are relative to `app/src/main/kotlin/com/stungeye/any/` unless they start with `app/` or `llm/`.

---

## Issue 61: The provider form's Back comment is wrong, and its busy test skips the text fields (Low)

Status: OPEN. Identified: 2026-12-12. Effort: Small.

- Files: `ui/provider/ProviderScreen.kt`, `app/src/test/kotlin/com/stungeye/any/ui/provider/ProviderScreenTest.kt`, `app/src/test/kotlin/com/stungeye/any/MainNavigationTest.kt`
- The comment says leaving would cancel the save. It would not: the save runs in `NonCancellable`. Someone could remove that as not needed. Also, `providerScreen_whileBusy_cannotBeLeftOrChanged` passes with the text fields left on.
- Possible direction: copy the comment and the field checks from `ui/sharedrepo/`.
- Acceptance: the comment is right, and the test fails if a field is on while busy.

## Issue 62: An owner or repo name in another case makes Sync install every app again (Low)

Status: NEEDS DECISION. Identified: 2026-12-12. Effort: Small.

- Files: `apps/AppSync.kt`, `apps/AppInstaller.kt`, `apps/GitHubFolder.kt`
- GitHub ignores case in owner and repo names, but Any keeps them as typed. Say Tally was imported from `github.com/Owner/repo/...`, and the shared repo is set as `github.com/owner/repo/...`. Sync installs a second Tally with no saved data, and the first never updates again. `runtime.md` (2026-12-03) accepts this for Import, one app at a time. Sync does it to every app at once.
- Possible direction: compare the owner and repo without case when matching an app to its folder. Branches and paths do differ by case.
- Acceptance: a JVM test that Sync updates an app whose `sourceUrl` has the owner in another case, or the human decides to keep it.

## Issue 63: Import or Delete tapped while another screen opens waits behind it (Low)

Status: OPEN. Identified: 2026-12-12. Effort: Small.

- Files: `Navigation.kt`, `ui/main/MainScreen.kt`
- The main screen can still be tapped for a moment while another screen opens. Tap Settings, then Import before Settings has covered it: the import dialog is open when you come back. A row's Delete does the same. Nothing is lost, because both dialogs still wait for an answer.
- Possible direction: check that the main screen is on top, as Sync does in `Navigation.kt`.
- Acceptance: a test like `sync_whileAnotherScreenOpens_doesNotStart` for both.

## Issue 64: A device test rerun after an emulator crash starts with the last run's apps (Low)

Status: OPEN. Identified: 2026-12-12. Effort: Small.

- Files: `tools/device.ps1`
- If the test emulator dies during a run, `test` cold-boots it and runs the tests once more. The debug build and its data are still there, so an app a test had not deleted yet is listed twice. Seen once: `AppOriginTest` failed in the rerun because it found two "Origin A" rows. The next full run, on a clean device, is the one to trust.
- Possible direction: uninstall `com.stungeye.any.debug` and its test package before the rerun.
- Acceptance: kill the test emulator during a run, and the rerun starts with no debug build installed.
