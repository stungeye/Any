# Plan: Generator follow-ups

Status: Phase 3 awaiting review.

## Goal

Fix the four issues still open after the generator plan: tell the LLM the app frame is already styled (Issue 48), save and show each app's real token counts (Issue 49), stop a hung device-test run (Issue 51), and stop telling the LLM a rejected promise is "not in app.html" (Issue 53).

## Constraints

- Token counts only, no cost. Only OpenRouter reports a cost, and a price list in Any would go stale.
- Counts cover the last make, change, or fix, not a running total.
- The counts are a new optional field in Any's own copy of `app.json`. `AppInfo` is read without `ignoreUnknownKeys`, so an older build cannot read an app saved with counts. Installing an older build over a newer one is not supported (Issue 24), so this is accepted.
- `device.ps1` restarts the emulator only when its health check fails, under the device lock, since other sessions share it. A slow run alone never restarts it.

## Spec changes

`docs/spec/generator.md`:

- Fix: "with places in Any's shell marked as such" gains "and an error with no place, such as a rejected promise, marked as having none".
- New rule, under Changing and fixing: App settings shows the real tokens in and out (thinking included) of the last make, change, or fix, when the provider sent them. A change that asked the LLM twice counts both calls. Undo puts back the earlier version's counts, and a re-import clears them.
- New prompt rule: Any's CSS already lays out the `header`, `main`, and `footer` frame, so an app does not style `body`, `header`, `main`, or `footer` for layout.
- Decision 2026-12-06: counts, not cost, for the reason above.

`docs/spec/runtime.md`: Any's own fields in its copy of `app.json` gain the token counts of the last make or change.

## Starting point

- `generator/Generator.kt`: `streamReply` reads `LlmEvent.Done` for its stop reason only, and drops `inputTokens` and `outputTokens`. `changeRequest` writes "Place: not in app.html" whenever `PageError.line` is null.
- `runtime/PageError.kt`: `line` is null both for a place in Any's shell (`appLine` gives null) and for an error with no place (the `unhandledrejection` hook in `runtime/AppPage.kt` sends no line). Tests in `PageErrorTest`.
- `apps/App.kt`: `AppInfo`, written by `FileAppStore.save` with plain `Json`, so a null field with a default is not written. `AppImporter` builds a fresh `AppInfo` with `toInfo`.
- `ui/app/AppSettingsSheet.kt`: "About this app" shows the spec, only when there is one. Robolectric tests in `AppScreenTest`.
- `assets/generator/system.md`: line 15 names the frame but not that it is styled. A prompt test in `GeneratorReplyTest` reads the file.
- `tools/device.ps1`: `Invoke-Gradle` pipes Gradle's output with no time limit. No PowerShell test harness exists.

## Phases

### Phase 1: What the LLM is told

Goal: a fix request gives the right place for every error, and the prompt says the frame is styled.
Needs from the human: after the phase, make two or three apps on the phone with a real model, and check that none styles `body` for layout (Issue 48's acceptance).
Core rules: none.

- [x] Issue 53: `runtime/PageError.kt` tells an error with no place from one in Any's shell. Test first in `PageErrorTest`: a report with no line has no place; a line before the fragment is in the shell. The new field has a default, since `PageError` rides in the `ChangeApp` key.
- [x] Issue 53: `generator/Generator.kt` `changeRequest` says "Place: in Any's shell" for the shell and "Place: unknown, see the stack" for no place. Test first in `GeneratorTest`: a rejection with no line, whose stack names `app.html`, does not say "not in app.html". Update `fix_sendsEachErrorsMessagePlaceAndStack_withTheFiles`. Match `system.md`'s fix paragraph (line 78) to the new wording.
- [x] Issue 48: one line in `system.md`: Any's CSS already makes this frame, so do not style `body`, `header`, `main`, or `footer` for layout; a canvas game may still fill `main`. Guard test beside the prompt test in `GeneratorReplyTest`.
- [x] Write the spec changes for 48 and 53 into `generator.md`.

Done and OK'd 2026-12-06. Issues 48 and 53 are archived.

### Phase 2: Token counts

Goal: App settings shows the real tokens of the app's last make, change, or fix.
Needs from the human: after the phase, make or change an app on the phone and read the counts in App settings.
Core rules: none.

- [x] `apps/App.kt`: an optional `tokens` field on `AppInfo`, each count nullable. Test first in `FileAppStoreTest`: counts save and read back, and an `app.json` without them reads as none.
- [x] `generator/Generator.kt`: `streamReply` gives `Done`'s counts with the text. Make and change save them in the app's info, replacing any earlier ones. A retry adds both calls; a count missing from either call is unknown. Tests first in `GeneratorTest`: `Made` and the saved app carry the counts; a retry sums them; a missing count stays unknown.
- [x] `ui/app/AppSettingsSheet.kt`: a line under "About this app", such as "The last make or change used 12,100 tokens in and 3,450 out." The section shows when there is a spec or counts. Robolectric tests in `AppScreenTest`: the line shows with counts, and not without.
- [x] Tests that undo puts back the earlier counts (`FileAppStoreTest`) and a re-import clears them (`AppImporterTest`).
- [x] Write the spec changes for 49 into `generator.md` and `runtime.md`.

Done and OK'd 2026-12-07. Issue 49 is archived.

### Phase 3: Hung device-test run

Goal: `device.ps1 test` finds a stuck emulator in seconds, cold-boots it and runs once more, and stops with a clear message when Gradle goes silent for too long.
Needs from the human: OK on the limit once a full run is timed.
Core rules: none.

- [x] Time a full `device.ps1 test` run, module by module, and write the slowest in the Handoff. Set the limit well above it (suggested: three times, and at least 10 minutes).
- [x] `tools/device.ps1` health check: `adb shell am get-current-user` must answer with a number within 10 s. Mid-run it answered in about 50 ms (2026-12-07).
- [x] `tools/device.ps1` `Invoke-Gradle`: if Gradle prints nothing for the limit, stop Gradle and any Gradle process it started. The device lock is still released.
- [x] `test` runs the health check before the run and after a silent stop. If it fails on the emulator, `test` cold-boots it under the lock, says so, and runs once more. On the phone, or a second time, it stops: the device is stuck. If the check passes after a silent stop, it force-stops the test apps (they run on after Gradle stops) and stops: a test may be stuck, and `restart` may help.
- [x] `docs/build-and-release.md`: the limit and the health check under Devices, and a Gotcha with the symptom and the fix.
- [x] Log a new issue: a test-only emulator (no Play Store, more RAM, a cold boot each start) might break less often. Needs a spike.
- [x] Manual check, since there is no PowerShell test harness: with the limit set to 1 minute for one run, the run stops with the message and leaves no Gradle run going; with a check that always fails, `test` cold-boots once and then stops (the cold boot stubbed out, to spare the shared emulator); with the real limit, a full run passes.

Findings, 2026-12-07:

- Gradle runs as a process now. The reader stops when Gradle exits, not at the end of its output: a Gradle daemon the run starts keeps the output open, which hung a first timing wrapper. `cmd` runs `.\gradlew.bat`, since this shell sets `NoDefaultCurrentDirectoryInExePath`.
- After a silent stop the tests ran on on the device, so `test` force-stops the test apps when the device still answers.
- Manual checks, each with a throwaway copy of the script, since deleted:
  - 1-minute limit: stopped 61 s after Gradle's last line, force-stopped `com.stungeye.any.debug` and `.debug.test`, and threw "a test may be stuck". After it: no Gradle client, the daemon `IDLE`, no test app on the emulator.
  - A check that always fails (`adb shell sleep 20`), cold boot stubbed: two 10 s checks, one "Cold-booting" line, then "even after a cold boot", in 21 s. `ready` then took the lock at once.
  - The real `restart`, after the tidy: cold boot in 28 s, then `ready` at once.
  - Not checked: the phone (not attached), and a real `system_server` crash mid-run (one cannot be caused on a Play Store image without root). The crash changes the start count, which takes the same path as a failed check.
- Full runs with the real script: the first failed 7 tests with "Failed to inject touch input" (6 in `AppDialogsTest`, 1 in `AppNetworkTest`), which passed in the run before; noted in Issue 55. The next one met a real crash: `system_server` restarted mid-run (start count 1 to 2, same boot ID), `test` said so, cold-booted the emulator, and the second try passed, 92 of 92, in 404 s in all. The emulator had been cold-booted only 17 minutes before.

## Open questions

1. Decided 2026-12-06: the counts line says "The last make or change used 12,100 tokens in and 3,450 out.", with numbers grouped for the phone's locale. With one count known, it shows just that one; with none, no line.
2. Decided 2026-12-06: an error with no place says "Place: unknown, see the stack" with a stack, "Place: unknown" without.
3. Decided 2026-12-06: counts show in App settings and are saved with the app, not as a one-time message.
4. Decided 2026-12-06: counts cover the last make or change only; a retry adds both calls.
5. Decided 2026-12-06: a silence limit, not a whole-run limit, since a whole-run limit must grow with the tests.
6. Decided 2026-12-06: three phases, for short reviews.
7. Decided 2026-12-07: the emulator has hung or crawled several times, and a cold boot fixed it each time. So Phase 3 adds a health check, and `test` cold-boots a stuck emulator itself and runs once more. A stuck emulator is no use to other sessions either. A test-only emulator is logged as an issue for later.

## Progress log

- 2026-12-06: Issues 47, 50, 52, and 54 moved to `no-fix-issues.md`; Issue 51 cut to Low. The human picked counts without cost for 49, and answered the first round.
- 2026-12-06: plan accepted, with the suggested wordings. Spec changes written into `generator.md` and `runtime.md`, marked *(planned)*.
- 2026-12-06: Phase 1 built: places for errors with no place or in the shell (Issue 53), and the prompt says the frame is styled (Issue 48).
- 2026-12-06: Phase 1 OK'd by the human, after two apps made on the phone left the frame alone.
- 2026-12-06: Phase 2 built: each app saves and shows the tokens of its last make, change, or fix (Issue 49). Kotlin 2.5.0 came out mid-phase and lint's `NewerVersionAvailable` failed the unchanged build, so it joined the informational checks in its own `[build]` commit.
- 2026-12-07: Phase 2 OK'd by the human, after reading the counts in App settings on the phone.
- 2026-12-07: Phase 3 widened with the human's OK: a health check, and `test` restarts a stuck emulator itself (Open question 7).
- 2026-12-07: Phase 3 built: the health check, the 15-minute silence limit, and a cold boot and one more run for a stuck or crashed emulator (Issue 51). Issue 55 logged for a test-only emulator.

## Handoff

Phases 1 and 2 are done and OK'd. Phase 3 is built and awaits the human's review. Issue 51 is archived. Issue 55 is open, outside this plan.

Timing, 2026-12-07: `:app` and `:llm` run their tests side by side, and Gradle prints nothing until both end, so the silence is the whole test phase. After a cold boot it was 2 min 49 s, and the run 3 min in all: `:app` (the slowest) 163 s of tests, `:llm` 1.6 s. The first try, on the emulator after 10 hours up, was silent 5 min 12 s, then `system_server` crashed (the watchdog found the window manager blocked 72 s, with memory low) and only 41 of 58 `:app` tests ran. Phase 2's full run took 4 min 55 s. The human OK'd a 15-minute limit: three times the slowest silence seen.

Next: the human reviews Phase 3. This is the last phase, so after their OK and their acceptance of the whole plan, finish it (`docs/feature-forge.md` step 7).
