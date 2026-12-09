# Plan: Safer test runs

Status: Phase 1 awaiting review.

## Goal

`.\tools\device.ps1 test` runs only on its own emulator, never stops another one, and takes turns properly with other `test` runs: in the same folder, and across sessions that need the full run time. Fixes Issues 57, 58, and 59.

## Constraints

- Tooling only: `tools/device.ps1` and `docs/build-and-release.md`. No app code, no spec rules, no core rules.
- The phone path (`-Device <serial>`), `setup`, and the shared emulator's name and serial work as today.
- No Pester (decided 2026-12-05). Proof is checks by hand, recorded under the phase.
- Out of scope: a fair turn order when three or more sessions wait, and locks for commands run by hand.

## Starting point

- `tools/device.ps1`:
  - `Enter-DeviceLock` holds one lock per device (`any-device-<serial>.lock` in the temp folder) and waits `$WaitMinutes` (5).
  - `Wait-Booted` also uses `$WaitMinutes` as its boot limit. It accepts any booted device on the serial.
  - `Get-EmulatorProcess` finds the emulator by AVD name. `Stop-Emulator` kills it by serial (`adb emu kill`), then waits up to 1 minute for that process to end, and throws if it does not.
  - The main `finally` block stops the test emulator. A throw there replaces the run's own error.
  - `Invoke-DeviceTests` deletes every module's `TEST-*.xml`, then counts the ones Gradle writes.
- `docs/build-and-release.md`, Devices: the lock, its 5-minute wait, and both emulators.

## Phases

### Phase 1: Safer test runs

Goal: Issues 57, 58, and 59 are fixed and checked by hand.
Needs from the human: OK to make a throwaway AVD (`Any_Other`, on the `Any_Test` image, so no download) and a temporary worktree for the checks, and to delete both after. Issues 57, 58, and 59 are `PLANNED (Phase 1)`.
Core rules: none.

- [x] Issue 57, name check. Before a start, after the boot, and before a stop, the script reads `adb -s <serial> emu avd name`. It applies to both emulators. If another AVD holds the serial, the script stops with a reason that names that AVD, and leaves it running. Check: `Any_Other` on port 5556, then `test`: it stops with the reason, `Any_Other` keeps running, and `Any_Test` was never started.
- [x] Issue 57, stopping. If `Any_Test` has not stopped 1 minute after `emu kill`, the script ends its process (found by AVD name). The shared emulator is never ended this way: it stops with a reason. If stopping fails in the `finally` block, the script prints that as a warning and keeps the run's own error. Check: the next `test` after a forced stop cold-boots and passes. A failed run whose stop also fails shows the run's error.
- [x] Issue 58: `test` takes a second lock, one per repo folder, before the device lock. Its file is in the temp folder, named from a hash of the repo path. The waiting message names the folder's holder, as the device lock does. Check: in one folder, `test -Class AppListTest` and, started just after, `test -Device emulator-5554 -Class AppListTest`. The second waits, then runs, and each counts only its own results.
- [x] Issue 59: `test` waits up to 45 minutes for each lock. `ready` and `restart` keep 5 minutes. The 5-minute boot limit becomes its own setting. Check: a full `test` here and, started just after, a full `test` in a temporary worktree. The second waits past 5 minutes, then runs and passes.
- [x] Regression checks: one full `test` alone, and `ready` on the shared emulator while `test` runs (no wait).
- [x] `docs/build-and-release.md`, Devices: the name check, the folder lock, the two waits, and that an agent should run a `test` that may wait in the background, since a tool call ends at 10 minutes.
- [x] Close Issues 57, 58, and 59. Delete `Any_Other` and the worktree.

Tidy first: no signal. The lock code was in one place. It now takes the lock file as a parameter, as part of the change.

Checks by hand, 2026-12-09. The forced-stop and failed-stop checks ran in the worktree, on a copy of the script changed for the check (not committed):

| Check | Result |
| --- | --- |
| `Any_Other` on 5556, then `test -Class AppListTest` | Stopped in 1 s: "emulator-5556 is Any_Other, not Any_Test. Leaving Any_Other running." `Any_Other` kept running. No `Any_Test` process. |
| `Any_Other` on 5554, then `ready` (extra) | Stopped with the same reason, naming `Medium_Phone_API_36.1`. |
| Forced stop: `$StopMinutes = 0`, `test -Class AppListTest` | Passed, then "did not stop within 0 minute. Ending its process." No emulator left. |
| The next `test -Class AppListTest` here | Cold-booted and passed. |
| Failed stop: `Stop-Emulator` throws, `test -Class NoSuchTest` | Printed "Could not stop emulator-5556: Simulated stop failure." Threw the run's own error: "Gradle failed with exit code 1." |
| Issue 58: `test -Class AppListTest`, then 4 s later `test -Device emulator-5554 -Class AppListTest` | The second printed "Waiting for this folder (...). In use by test on emulator-5556 (process ...)", waited 43 s, then ran. Each counted 1 test. The first also stopped the `Any_Test` the failed-stop check had left running. |
| Issue 59: full `test` here, then 4 s later a full `test` in the worktree | The second waited 6 min 3 s for `emulator-5556`, then ran. Both passed 92 tests (app 58, llm 34). |
| `ready` while the first Issue 59 run held the test emulator | Returned in 0.6 s. |
| One full `test` alone | Passed 92 tests in about 6 minutes. |

Not checked: a wait longer than 45 minutes that gives up, and a forced stop after a real stuck `emu kill` (the check used a 0-minute wait instead). `restart` on a shared emulator that will not stop was not tried.

## Open questions

1. Decided 2026-12-09: the AVD name check covers both emulators, since the same functions serve both. Only `Any_Test` is ever ended by force: each run cold-boots it anyway.
2. Decided 2026-12-09: `test` waits 45 minutes for a lock (about 6 for a run, about 40 with a rerun). `ready` and `restart` keep 5. The boot limit stays 5, apart from the lock wait.
3. Decided 2026-12-09: the folder lock is in the temp folder, not `build/`, which `gradlew clean` deletes. Only `test` takes it, before the device lock, so the two locks cannot deadlock. Worktrees are separate folders.
4. Decided 2026-12-09: checks by hand, as in the last two device plans.
5. Decided 2026-12-09: one phase, one behaviour commit.

## Progress log

- 2026-12-09: First round of questions answered: the suggested answers, all five.
- 2026-12-09: Plan accepted. Phase 1 runs at high effort: the edge cases are subtle and the proof is by hand.
- 2026-12-09: The human OK'd `Any_Other` and the worktree. Phase 1 built and checked by hand. Both deleted after.

## Handoff

Phase 1 is built and committed, awaiting the human's review. Nothing is pushed. It is the only phase: after the OK, finish the plan (`docs/feature-forge.md`, step 7).

The shared emulator was started by the Issue 58 check and left running.

Gotchas: an agent's tool call ends at 10 minutes, so run `test` in the background. `git worktree remove` fails on long paths under `build/`. Delete the folder with `cmd /c rd /s /q "\\?\<path>"`.
