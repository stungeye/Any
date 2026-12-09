## Issue 57: `test` can run on, or stop, an emulator that is not the test emulator (Low)

Status: FIXED 2026-12-09. Identified: 2026-12-08. Effort: Small.

- Files: `tools/device.ps1` (`Wait-Booted`, `Stop-Emulator`, the `finally` block).
- `Wait-Booted` accepts any booted device on `emulator-5556`. Nothing checks that it is `Any_Test`. If another AVD holds port 5556 (say, started from Android Studio while the shared emulator runs), the tests run on it and report a pass. Or `Stop-Emulator` kills it by serial, then throws "did not stop within 1 minute" because `Any_Test` (found by AVD name) is still running.
- That throw is in the `finally` block, so it replaces the run's real error, and `Stop-Emulator` has no hard kill to fall back on.
- Possible direction: check `adb -s emulator-5556 emu avd name` is `Any_Test` before the run and before the stop. Keep the run's error when the stop fails.
- Acceptance: with another AVD on 5556, `test` stops with a reason and leaves that AVD running.

### Repair

- `Assert-OwnAvd` reads `adb -s <serial> emu avd name`. `Start-Emulator` calls it before a start, `Wait-Booted` after the boot, and `Stop-Emulator` before a stop, for both emulators. If another AVD holds the serial, the script stops with a reason that names it and leaves it running.
- If the test emulator has not stopped `$StopMinutes` (1) after `emu kill`, `Stop-Emulator` ends its process, found by AVD name. The shared emulator stops with a reason instead.
- If the stop in the `finally` block fails after a failed run, the script prints it as a warning and keeps the run's error.
- Checked by hand (Phase 1 of the safer test runs plan): `Any_Other` on 5556 or 5554, a forced stop, and a failed run whose stop also fails.
- Files: `tools/device.ps1`, `docs/build-and-release.md`.
