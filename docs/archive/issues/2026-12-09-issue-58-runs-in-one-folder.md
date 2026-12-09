## Issue 58: Two `test` runs in one folder can overlap (Low)

Status: FIXED 2026-12-09. Identified: 2026-12-08. Effort: Small.

- Files: `tools/device.ps1` (`Enter-DeviceLock`, `Invoke-DeviceTests`).
- Locks are per device, but runs on two devices from one checkout share `build/` and the results folders. One run deletes the other's `TEST-*.xml` at its start, or counts the other's files as its own. Since Issue 55, a default `test` and `test -Device emulator-5554` take different locks, so this is easier to hit.
- Possible direction: a second lock per repo folder for `test`.
- Acceptance: a second `test` in the same folder waits for the first, on any device.

### Repair

- `Enter-DeviceLock` became `Enter-Lock`, which takes the lock file, a name for messages, and the holder text. `test` takes a folder lock first, then the device lock. The folder lock is `any-folder-<hash>.lock` in the temp folder, from a hash of the repo path, so `gradlew clean` cannot delete it and each worktree has its own.
- The waiting message names the holder: "In use by test on emulator-5556 (process ...)".
- Checked by hand: `test -Class AppListTest`, then `test -Device emulator-5554 -Class AppListTest` in the same folder. The second waited, then ran, and each counted only its own 1 test.
- Files: `tools/device.ps1`, `docs/build-and-release.md`.
