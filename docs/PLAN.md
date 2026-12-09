# Plan: Safer test runs

Status: ACCEPTED 2026-12-09. Phase 1 is next.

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

- [ ] Issue 57, name check. Before a start, after the boot, and before a stop, the script reads `adb -s <serial> emu avd name`. It applies to both emulators. If another AVD holds the serial, the script stops with a reason that names that AVD, and leaves it running. Check: `Any_Other` on port 5556, then `test`: it stops with the reason, `Any_Other` keeps running, and `Any_Test` was never started.
- [ ] Issue 57, stopping. If `Any_Test` has not stopped 1 minute after `emu kill`, the script ends its process (found by AVD name). The shared emulator is never ended this way: it stops with a reason. If stopping fails in the `finally` block, the script prints that as a warning and keeps the run's own error. Check: the next `test` after a forced stop cold-boots and passes. A failed run whose stop also fails shows the run's error.
- [ ] Issue 58: `test` takes a second lock, one per repo folder, before the device lock. Its file is in the temp folder, named from a hash of the repo path. The waiting message names the folder's holder, as the device lock does. Check: in one folder, `test -Class AppListTest` and, started just after, `test -Device emulator-5554 -Class AppListTest`. The second waits, then runs, and each counts only its own results.
- [ ] Issue 59: `test` waits up to 45 minutes for each lock. `ready` and `restart` keep 5 minutes. The 5-minute boot limit becomes its own setting. Check: a full `test` here and, started just after, a full `test` in a temporary worktree. The second waits past 5 minutes, then runs and passes.
- [ ] Regression checks: one full `test` alone, and `ready` on the shared emulator while `test` runs (no wait).
- [ ] `docs/build-and-release.md`, Devices: the name check, the folder lock, the two waits, and that an agent should run a `test` that may wait in the background, since a tool call ends at 10 minutes.
- [ ] Close Issues 57, 58, and 59. Delete `Any_Other` and the worktree.

## Open questions

1. Decided 2026-12-09: the AVD name check covers both emulators, since the same functions serve both. Only `Any_Test` is ever ended by force: each run cold-boots it anyway.
2. Decided 2026-12-09: `test` waits 45 minutes for a lock (about 6 for a run, about 40 with a rerun). `ready` and `restart` keep 5. The boot limit stays 5, apart from the lock wait.
3. Decided 2026-12-09: the folder lock is in the temp folder, not `build/`, which `gradlew clean` deletes. Only `test` takes it, before the device lock, so the two locks cannot deadlock. Worktrees are separate folders.
4. Decided 2026-12-09: checks by hand, as in the last two device plans.
5. Decided 2026-12-09: one phase, one behaviour commit.

## Progress log

- 2026-12-09: First round of questions answered: the suggested answers, all five.
- 2026-12-09: Plan accepted. Phase 1 runs at high effort: the edge cases are subtle and the proof is by hand.

## Handoff

Accepted, nothing built yet. First step of Phase 1: ask the human's OK to make `Any_Other` and a temporary worktree for the checks. Then read `tools/device.ps1` and the Devices section of `docs/build-and-release.md`, and follow `docs/feature-forge.md`.

Gotchas: an agent's tool call ends at 10 minutes, so run `test` in the background. `Any_Other` and `Any_Test` both use 3 to 4 GB; run them one at a time.
