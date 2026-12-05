## Issue 27: The emulator boot wait fails in Windows PowerShell (Low)

Status: FIXED 2026-12-05. Identified: 2026-12-04. Effort: Small.

- Files: `docs/build-and-release.md` (Devices)
- Windows PowerShell 5.1 drops the double quotes inside the single-quoted `adb shell` script. While the emulator is still booting, `getprop` prints nothing, the test becomes `[ != 1 ]`, the shell prints `[: 1: unexpected operator`, and the command returns before Android has booted. Seen on 2026-12-04 when starting the emulator for Issue 25.
- Possible direction: a script with no inner double quotes, such as `while [ x$(getprop sys.boot_completed) != x1 ]; do sleep 2; done`. Try it from PowerShell 5.1 on an emulator that is still booting.
- Acceptance: run from PowerShell 5.1 right after `android emulator start`, the command returns only once `getprop sys.boot_completed` is `1`.

### Repair

- Fixed in Phase 1 of the reliable device runs plan. `tools/device.ps1 ready` starts the emulator if it is not running, then loops in PowerShell, sending `adb shell getprop sys.boot_completed` each time, until it prints `1`. No quoted script goes to the device. It stops with a reason after 5 minutes.
- The Devices section of `docs/build-and-release.md` now says to run `ready`, and states the rule once: loop in PowerShell, never send a quoted script through `adb shell`.
- Checked from PowerShell 5.1: run on a stopped emulator, and right after a cold boot, `ready` returned only once `getprop sys.boot_completed` was `1`. A `restart` killed mid-boot, then `ready`, waited for the boot too. Details are in the plan's Phase 1 findings.
- Files: `tools/device.ps1`, `docs/build-and-release.md`.
