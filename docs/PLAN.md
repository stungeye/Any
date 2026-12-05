# Plan: Reliable device runs

Status: Phase 1 awaiting review.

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

Findings, 2026-12-05, from the agent's PowerShell tool (Windows PowerShell 5.1):

- Emulator stopped: `ready` started it and returned in 7 s with `sys.boot_completed` at `1`.
- Emulator already booted: `ready` returned in 0.6 s.
- `restart`: stopped the emulator and cold-booted it in 25 to 29 s. The boot ID changed each time (`90639048…` to `844766cd…`, then to `79be9b37…`). `ready` then returned in 0.6 s with the same ID.
- The emulator kept running after the tool call that started it ended, in later calls too. The script starts it with `Start-Process`; the plain call was not tried.
- Phone with `-Device 38231FDJG00136`: returned in 0.5 s when attached. Not attached, `ready` stops with "38231FDJG00136 is not attached. Connect it, unlock it, and allow USB debugging." `restart` on the phone stops with a reason too. The phone has a lock of its own, so it does not wait for the emulator.
- Two sessions: while `restart` ran from this repo, a copy of the script in another folder ran `ready`. It printed "Waiting for emulator-5554. In use by C:\Users\kgeske\AndroidStudioProjects\Any (process 41428, …)", then returned the moment `restart` finished, with the same boot ID.
- Lock left by a killed process: a stand-in holder was killed after 6 s, and `ready` took the lock 1 s later. A `restart` killed mid-boot left a booting emulator. `ready` then took the lock at once, started no second emulator, and returned once Android had booted.
- Lock never freed: `ready` gave up after 301 s with "Gave up after 5 minutes. emulator-5554 is still in use by <folder> (process …)."
- Surprise: starting a stopped emulator without `--cold` loads the snapshot saved at shutdown, and the boot ID stays the same (`79be9b37…` before and after). See Open question 8.
- The lock files are `any-device-<serial>.lock` in the Windows temp folder.

### Phase 2: Honest test runs

Goal: `.\tools\device.ps1 test` fails unless tests really ran on a device that stayed up.
Needs from the human: none.
Core rules: none.

- [ ] `tools/device.ps1 test [-Class <name>]`: takes the lock, runs `ready`, then `connectedDebugAndroidTest` with `ANDROID_SERIAL` set to `-Device`. With `-Class`, it runs `:app` only.
- [ ] It fails if a module that ran wrote no `TEST-*.xml` or a total of 0 tests, or if the boot ID changed during the run. It deletes the old result files first, so stale ones cannot pass.
- [ ] Docs: `docs/build-and-release.md` (commands, Devices, release steps) and `docs/feature-forge.md` (Verify) say to run `test`. Cut the gotchas the script now handles.
- [ ] Manual checks, recorded under the phase: a full run, a one-class run, a filter that matches no class, and a reboot during a run.

## Open questions

1. Decided 2026-12-05: "done" means one command that gives a ready device or stops with a reason, and a test run that fails on 0 tests or a reboot.
2. Decided 2026-12-05: in scope are the boot wait, the quotes, 0-test runs, and sharing. Slowness, the stylus tutorial, and the phone locking stay as notes.
3. Decided 2026-12-05: one script, `tools/device.ps1`, following `tools/screen.ps1`, with `ready` and `test`.
4. Decided 2026-12-05: sessions take turns through a lock.
5. Decided 2026-12-05: no Pester. Proof is manual checks recorded in the plan.
6. Decided 2026-12-05: the script has `restart`, which cold-boots the emulator under the lock, in Phase 1. Issue 25 needed a cold boot, and a restart is how one session breaks another's run.
7. Decided 2026-12-05: a session that finds the lock held waits up to 5 minutes, printing who holds it, then stops.
8. Open, for Phase 2: the boot ID does not change when a stopped emulator is started from its snapshot. So a run whose emulator is stopped and started by hand without `--cold` would not be caught by the boot ID check. A `restart` by another session waits for the lock and cold-boots, so it changes the ID. Is the boot ID check enough, or should Phase 2 also check something else?

## Progress log

- 2026-12-05: Draft started from the issue 27 discussion. All questions answered.
- 2026-12-05: Mind meld confirmed and plan accepted.
- 2026-12-05: Phase 1 built: `tools/device.ps1` with `ready`, `restart`, and the lock. Issue 27 closed. Found that a snapshot start keeps the boot ID (Open question 8).

## Handoff

Phase 1 is built and awaiting the human's review. Nothing is pushed. Once they OK it, record the OK (`docs/feature-forge.md`, step 6). Then Phase 2 is next: add `test` to `tools/device.ps1`. Settle Open question 8 with the human before building it. `ready` and `restart` share `Enter-DeviceLock` and `Wait-Booted`; `test` should take the lock once and use the same wait. Another session may be using the emulator, so check `adb devices` and ask the human before stopping or restarting it.
