## Issue 59: A second `test` gives up before the first one ends (Medium)

Status: FIXED 2026-12-09. Identified: 2026-12-08. Effort: Small.

- Files: `tools/device.ps1` (`$WaitMinutes`, `Enter-DeviceLock`), `docs/build-and-release.md` (Devices).
- A session waits 5 minutes for the lock. A `test` run holds it for about 6 minutes, and up to about 40 with a rerun. So when two sessions test at once, the second nearly always stops with "still in use".
- Possible direction: a longer wait for `test` than for `ready`, sized to a run with its rerun.
- Acceptance: a second `test` started just after a first one waits and then runs.

### Repair

- `$WaitMinutes` is split in two. `$LockMinutes` is 45 for `test` and 5 for `ready` and `restart`, for each lock. `$BootMinutes` (5) is the boot limit.
- `docs/build-and-release.md` says an agent runs `test` in the background, since a tool call ends at 10 minutes.
- Checked by hand: a full `test` here and, 4 s later, a full `test` in a temporary worktree. The second waited 6 minutes, then ran and passed (92 tests).
- Files: `tools/device.ps1`, `docs/build-and-release.md`.
