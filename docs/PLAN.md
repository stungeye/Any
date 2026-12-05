# Plan: Reliable device runs

Status: ACCEPTED 2026-12-05. All phases approved; finishing the plan is next.

## Goal

One script gets a device ready and runs the device tests on it. It either works or stops with a clear reason. It never reports a pass when no tests ran, or when the emulator was not ready or rebooted during the run.

## Constraints

- Windows PowerShell 5.1, the shell agents use. No PowerShell 7, no new Gradle plugins.
- In scope: the boot wait (issue 27), PowerShell dropping quotes in `adb shell`, runs that pass with 0 tests, and sessions sharing the emulator.
- Out of scope, kept as notes in `docs/build-and-release.md`: a slow emulator making tests time out (issue 25 fixed the main cause), the keyboard's stylus tutorial, and the phone locking during a run.
- Sessions take turns on one emulator. No emulator per session: each costs gigabytes of memory.
- The lock covers only what the script does. Installing a demo build or the smoke test by hand is not locked.
- No change to the app or its tests.

## Spec changes

None. This is tooling.

## Starting point

- `docs/build-and-release.md` (Devices) gives the start command, a boot wait that fails from PowerShell 5.1 (issue 27), and five gotchas for agents to remember. It was rewritten three times on 2026-12-03 and 2026-12-04.
- `tools/screen.ps1` is the pattern: a `param` block, `-Device` defaulting to `emulator-5554`, `adb` calls with no quoted device scripts.
- `connectedDebugAndroidTest` runs in `:app` and `:llm`. Each writes `<module>/build/outputs/androidTest-results/connected/debug/TEST-*.xml`, whose `testsuites` element has a `tests` count. A one-class run names `:app` only.
- `android emulator start` says it returns once the emulator is ready. A test boot on 2026-12-04 showed its end is reported.
- `adb shell cat /proc/sys/kernel/random/boot_id` changes on every boot, so the script can tell if the device rebooted during a run.
- `docs/feature-forge.md` (Verify) and the release steps in `docs/build-and-release.md` say to run `connectedDebugAndroidTest`.

## Phases

### Phase 1: A ready device

Goal: `.\tools\device.ps1 ready` returns only once the device has booted, `restart` cold-boots the emulator, and sessions take turns.
Needs from the human: none.
Core rules: none.

- [x] `tools/device.ps1 ready`: if `-Device` is the emulator and it is not attached, start `Medium_Phone_API_36.1`. Then wait in PowerShell until `adb shell getprop sys.boot_completed` prints `1`, with a 5-minute limit. No quoted script goes to the device. Check: the emulator keeps running after the script ends, when run from the agent's PowerShell tool.
- [x] A lock, held while the script works. A second session waits for it, prints which folder holds it, and gives up after 5 minutes. A lock left by a killed process frees itself.
- [x] `tools/device.ps1 restart`: under the lock, stops the emulator, cold-boots it, and waits as `ready` does. Check: the boot ID changes, and `ready` then returns at once.
- [x] Docs: the Devices section says to run `ready`, and states the rule behind issue 27 once: loop in PowerShell, never send a quoted script through `adb shell`. Close issue 27.
- [x] Manual checks, recorded under the phase: a cold boot, an emulator already booted, `restart`, the phone with `-Device`, and two sessions at once.

Findings that Phase 2 needs (full notes in git history, commit c3f41d6):

- `restart` cold-boots in about 30 s and changes the boot ID. A start without `--cold` loads the snapshot and keeps the boot ID (Open question 8).
- The emulator keeps running after the agent's tool call ends. The script starts it with `Start-Process`.
- The lock files are `any-device-<serial>.lock` in the Windows temp folder, one per device.

### Phase 2: Honest test runs

Goal: `.\tools\device.ps1 test` fails unless tests really ran on a device that stayed up.
Needs from the human: none.
Core rules: none.

- [x] `tools/device.ps1 test [-Class <name>]`: takes the lock, runs `ready`, then `connectedDebugAndroidTest` with `ANDROID_SERIAL` set to `-Device`. With `-Class`, it runs `:app` only.
- [x] It fails if a module that ran wrote no `TEST-*.xml` or a total of 0 tests, or if the boot ID (and, on the emulator, its process ID) changed during the run. It deletes the old result files first, so stale ones cannot pass.
- [x] Docs: `docs/build-and-release.md` (commands, Devices, release steps) and `docs/feature-forge.md` (Verify) say to run `test`. Cut the gotchas the script now handles.
- [x] Manual checks, recorded under the phase: a full run, a one-class run, a filter that matches no class, and a reboot during a run.

Findings (full notes in git history, commit 455cef6):

- The checks passed on the emulator: a full run (88 tests, 3.4 minutes), one class, a no-match filter (fails on 0 tests), and a reboot mid-run (fails as restarted). A snapshot stop and start keeps the boot ID and changes the emulator's process ID.
- Not checked: `test -Device` on the phone.

## Open questions

1. Decided 2026-12-05: "done" means one command that gives a ready device or stops with a reason, and a test run that fails on 0 tests or a reboot.
2. Decided 2026-12-05: in scope are the boot wait, the quotes, 0-test runs, and sharing. Slowness, the stylus tutorial, and the phone locking stay as notes.
3. Decided 2026-12-05: one script, `tools/device.ps1`, following `tools/screen.ps1`, with `ready` and `test`.
4. Decided 2026-12-05: sessions take turns through a lock.
5. Decided 2026-12-05: no Pester. Proof is manual checks recorded in the plan.
6. Decided 2026-12-05: the script has `restart`, which cold-boots the emulator under the lock, in Phase 1. Issue 25 needed a cold boot, and a restart is how one session breaks another's run.
7. Decided 2026-12-05: a session that finds the lock held waits up to 5 minutes, printing who holds it, then stops.
8. Decided 2026-12-05: on the emulator, `test` also checks the emulator's Windows process ID before and after the run. A stop and start from the snapshot keeps the boot ID but gives a new process. On the phone, the boot ID alone.

## Progress log

- 2026-12-05: Draft started from the issue 27 discussion. All questions answered.
- 2026-12-05: Mind meld confirmed and plan accepted.
- 2026-12-05: Phase 1 built: `tools/device.ps1` with `ready`, `restart`, and the lock. Issue 27 closed. Found that a snapshot start keeps the boot ID (Open question 8).
- 2026-12-05: Phase 1 approved by the human.
- 2026-12-05: Open question 8 settled: the emulator's process ID joins the boot ID check.
- 2026-12-05: Phase 2 built: `tools/device.ps1 test`. Docs now say to run it.
- 2026-12-05: Phase 2 approved by the human. `CLAUDE.md` now says to run `test` for device tests.

## Handoff

Both phases are approved. Next: finish the plan (`docs/feature-forge.md`, step 7) once the human accepts the whole plan as done. Tidy the docs it changed (`docs/build-and-release.md`, `docs/feature-forge.md`, `CLAUDE.md`), show the human the cuts, then archive the plan.
