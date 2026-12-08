## Issue 51: A hung device-test run waits silently until someone notices (Low)

Status: FIXED 2026-12-07. Identified: 2026-12-06. Effort: Small.

- Files: `tools/device.ps1` (`Invoke-DeviceTests`), `docs/build-and-release.md` (Gotchas).
- On 2026-12-06 the emulator's activity manager stopped answering. The `:llm` tests never launched, and `device.ps1 test` sat silent for about 10 minutes until the human noticed. `adb` still answered `getprop`, so the emulator looked up, but `am force-stop` hung. A cold boot (`device.ps1 restart`) fixed it. Gradle prints nothing while a module's tests run, so a hang looks like a slow run. Seen once.
- Possible direction: a Gotcha in `build-and-release.md` with the symptom and the fix, and one timeout on the whole run, well above a normal run's time (measure one first). On timeout, stop the run and say the emulator may be stuck and `device.ps1 restart` may fix it. Do not restart it unasked, since other sessions share the emulator. A watchdog that checks the activity manager while tests run is more than one hang is worth.
- Acceptance: the Gotcha is in `build-and-release.md`, and a run past the timeout stops with that message instead of waiting forever.

### Repair

- Decided 2026-12-07 with the human, since the emulator had broken several times: a silence limit, plus a health check, and `test` cold-boots a stuck emulator itself and runs once more.
- Health check: `adb shell am get-current-user` must answer with a number within 10 s. It answered in about 50 ms mid-run. `test` runs it before the run and after a silent stop.
- Silence limit: Gradle now runs as a process, not a pipeline. If it prints nothing for 15 minutes, `test` stops it and every process it started (`taskkill /T`). Gradle prints nothing for the whole test phase: 2 min 49 s on a fresh emulator, 5 min 12 s on a worn one.
- `Get-DeviceRun` now includes `sys.system_server.start_count`, so a `system_server` crash counts as a restart. On 2026-12-07 one crashed mid-run without changing the boot ID.
- When the emulator does not answer, or restarts or crashes during the run, `test` cold-boots it (`Restart-Emulator`) and runs once more. A second failure, or the phone, stops with the reason. If Gradle went silent but the device answers, `test` force-stops the test apps, which go on running after Gradle is stopped, and stops: a test may be stuck.
- The reader stops when Gradle exits, not at the end of its output: a Gradle daemon the run starts keeps the output open.
- `docs/build-and-release.md`: the check and the limit under Devices, and a Stuck emulator Gotcha. Issue 55 tracks making the emulator break less.
- Checked by hand, since there is no PowerShell test harness: a 1-minute limit stopped Gradle and the test apps, leaving nothing running; a check that always failed tried one (stubbed) cold boot, then stopped; and a real full run met a real `system_server` crash, cold-booted, and passed 92 of 92 on the second try. Not checked: the phone, which was not attached. Details are in the plan's Phase 3 findings.
- Files: `tools/device.ps1`, `docs/build-and-release.md`.
