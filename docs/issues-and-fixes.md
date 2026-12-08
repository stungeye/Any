# Issue Log

Open issues only. Each entry gives just enough context to fix it without repeating the investigation. Fix one with a mend brief from `docs/mind-meld.md`, or schedule it in a plan.

Next issue number: 60. Numbers are never reused.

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

## Issue 56: An error at line 0 is said to be in Any's shell (Low)

Status: OPEN. Identified: 2026-12-08. Effort: Small.

- Files: `runtime/PageError.kt` (`parsePageError`, `appLine`), `runtime/AppPage.kt` (the error hook).
- The hook sends `event.lineno`. A browser sends 0 for an error with no source place, such as "ResizeObserver loop completed with undelivered notifications." or "Script error.". Line 0 maps to no app line, so `inShell` is true, and Fix tells the LLM "Place: in Any's shell". The LLM is told it cannot change the shell, so it looks away from the app. Found in a review of the generator follow-ups plan; not yet seen on a device.
- Possible direction: treat a line of 0 or less as no place.
- Acceptance: a test shows a report with line 0 gives "Place: unknown", not the shell.

## Issue 57: `test` can run on, or stop, an emulator that is not the test emulator (Low)

Status: OPEN. Identified: 2026-12-08. Effort: Small.

- Files: `tools/device.ps1` (`Wait-Booted`, `Stop-Emulator`, the `finally` block).
- `Wait-Booted` accepts any booted device on `emulator-5556`. Nothing checks that it is `Any_Test`. If another AVD holds port 5556 (say, started from Android Studio while the shared emulator runs), the tests run on it and report a pass. Or `Stop-Emulator` kills it by serial, then throws "did not stop within 1 minute" because `Any_Test` (found by AVD name) is still running.
- That throw is in the `finally` block, so it replaces the run's real error, and `Stop-Emulator` has no hard kill to fall back on.
- Possible direction: check `adb -s emulator-5556 emu avd name` is `Any_Test` before the run and before the stop. Keep the run's error when the stop fails.
- Acceptance: with another AVD on 5556, `test` stops with a reason and leaves that AVD running.

## Issue 58: Two `test` runs in one folder can overlap (Low)

Status: OPEN. Identified: 2026-12-08. Effort: Small.

- Files: `tools/device.ps1` (`Enter-DeviceLock`, `Invoke-DeviceTests`).
- Locks are per device, but runs on two devices from one checkout share `build/` and the results folders. One run deletes the other's `TEST-*.xml` at its start, or counts the other's files as its own. Since Issue 55, a default `test` and `test -Device emulator-5554` take different locks, so this is easier to hit.
- Possible direction: a second lock per repo folder for `test`.
- Acceptance: a second `test` in the same folder waits for the first, on any device.

## Issue 59: A second `test` gives up before the first one ends (Medium)

Status: OPEN. Identified: 2026-12-08. Effort: Small.

- Files: `tools/device.ps1` (`$WaitMinutes`, `Enter-DeviceLock`), `docs/build-and-release.md` (Devices).
- A session waits 5 minutes for the lock. A `test` run holds it for about 6 minutes, and up to about 40 with a rerun. So when two sessions test at once, the second nearly always stops with "still in use".
- Possible direction: a longer wait for `test` than for `ready`, sized to a run with its rerun.
- Acceptance: a second `test` started just after a first one waits and then runs.
