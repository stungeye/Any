# Plan: Test-only emulator

Status: Phase 1 awaiting review.

## Goal

`.\tools\device.ps1 test` runs the device tests on an emulator of its own, cold-booted before each run, so the tests stop breaking the way the shared emulator does (Issue 55). The shared emulator stays for demos and the smoke test.

## Constraints

- Tooling only: no app code, no spec rules, no core rules.
- The phone path (`-Device <serial>`) works as today.
- The shared emulator `Medium_Phone_API_36.1` keeps its name, its serial (`emulator-5554`), `ready`, and `restart`. Agents never change it unasked.
- No script downloads a system image unasked: a one-time setup command does that.
- Out of scope: the shared emulator's own crashes during demos, and the 1 test that failed once in the spike's first round (not seen again in 40 runs).

## Spike: a test-only AVD (2026-12-07 to 2026-12-08)

Branch `spike/test-avd` (worktree `..\Any-spike-test-avd`). The AVD `Any_Test`: `system-images;android-37.0;google_atd;x86_64` (an image made for automated tests, no Play Store; 897 MB download, 2.5 GB installed), 4 GB RAM, 4 cores, host GPU, no window, no camera, no SD card, on `emulator-5556`.

- **Works:** yes. 41 of 42 runs passed all 92 tests (`:app` 58, `:llm` 34), WebView and Keystore tests included. A cold boot to ready takes about 21 s.
- **Left running between runs:** 1 `system_server` watchdog crash in 21 runs, 2 h 17 min after boot, with a low-memory event in the same second: the same signature as the shared emulator. Runs slowed from 5.6 to 8.6 minutes as uptime grew, and were back to 5.6 after a cold boot. One run failed 1 test.
- **Cold-booted before each run:** 20 of 20 passed, no crash or ANR records, every run 5.7 to 5.9 minutes, boot included. This meets Issue 55's acceptance.
- **Beside the shared emulator:** fits. With both up, the PC never had less than 5 GB free; commit peaked at 39 of 68 GB. The test AVD used about 3 to 4 GB, the idle shared one about 2 GB. (The human had freed memory first.)

## Starting point

- `tools/device.ps1`: `ready`, `restart`, `test`. One AVD (`$Avd`) and one emulator serial (`$Emulator`), a lock per serial, a health check, a 15-minute silence limit, and one cold boot plus rerun when the emulator breaks (Issue 51).
- `docs/build-and-release.md`: Devices and the Stuck emulator Gotcha describe one shared emulator.
- No PowerShell test harness: `device.ps1` changes are checked by hand, as Issue 51's were.

## Phases

### Phase 1: Tests on their own emulator

Goal: `test` uses `Any_Test`, cold-booted for each run and stopped after; Issue 55 is fixed.
Needs from the human: OK to delete the spike branch and worktree at the end. Issue 55 is `PLANNED (Phase 1)`.
Core rules: none.

- [x] `tools/device.ps1`: `test` with no `-Device` uses `Any_Test` on `emulator-5556`: stops it if running, cold-boots it headless (`emulator -avd Any_Test -port 5556 -no-window -no-snapshot -no-boot-anim -no-audio`), runs, and stops it after. The health check, silence limit, and one cold-boot rerun stay. `ready` and `restart` stay on the shared emulator.
- [x] `tools/device.ps1 setup`: if `Any_Test` is missing, writes its `.ini` and `config.ini` (the spike's settings). If the system image is missing, `test` and `setup` stop and print the one install command instead.
- [x] `docs/build-and-release.md`: Devices names both emulators and what each is for; the setup command; the Stuck emulator Gotcha says `test` no longer uses the shared one.
- [x] Checks by hand: `setup` on a machine with the AVD removed; one full `test`; a `test -Class`; the phone with `-Device` if attached; a second session running `ready` on the shared emulator while `test` runs (no wait, separate locks); then 3 `test` runs in a row with no crash, hang, or crawl (cut from 20, see the Progress log).
- [x] Close Issue 55 (archive it).
- [ ] Delete the spike branch and worktree: waits for the human's OK.

Findings (2026-12-08):

- Change-cost check: one signal, a name. With two emulators, `$Emulator` no longer said which, so a `[tidy]` commit renamed it `$SharedEmulator`. No PowerShell test harness: it would be bigger than the change, so checks stay by hand.
- The test emulator starts with `emulator.exe`, not `android emulator start`: that one has `--headless`, but takes the first free port, which is `5554` when the shared emulator is stopped.
- `setup` with the image moved aside: `setup` and `test` both stop with `android sdk install system-images/android-37.0/google_atd/x86_64` (the CLI's name for the package). With `Any_Test.ini` and `Any_Test.avd` moved aside: `test` says to run `setup`; `setup` writes both files, the spike's config but for the display name; a second `setup` changes nothing.
- One full `test` on the brand-new AVD (no user data yet): 92 of 92, 6.1 min, emulator stopped after.
- `test -Class AppListTest`: 1 of 1, 0.6 min. With `Any_Test` started by hand first, `test` stopped it, cold-booted it (new boot ID), and stopped it after.
- `ready` on the shared emulator while `test` ran: no wait, ready in 11 s. `test -Device emulator-5554 -Class AppListTest`: passed, same boot ID before and after, left running.
- The phone was not attached: `test -Device 38231FDJG00136` stops with "is not attached". The shared emulator's no-rerun path is the phone's, not forced.
- 3 runs in a row beside the shared emulator: all 92 of 92, 5.8 to 5.9 min each, no rerun, emulator stopped after each, PC at least 5 GB free, test emulator about 3 GB.

## Open questions

1. Decided 2026-12-08: `test` stops `Any_Test` after each run. The next run cold-boots it anyway, and it frees 3 to 4 GB.
2. Decided 2026-12-08: no script downloads the image. `setup` and `test` stop with the one `android sdk install` command; the human, or an agent with the human's OK, runs it once.
3. Decided 2026-12-08: `test -Device emulator-5554` still runs on the shared emulator, treated like the phone: no cold-boot rerun, it stops with the reason.
4. Decided 2026-12-08: the AVD is named `Any_Test`, as in the spike.

## Progress log

- 2026-12-07: Spike on a test-only AVD: works, fits beside the shared one, still crashed once when left running.
- 2026-12-08: Spike round 2: a cold boot before each run gave 20 of 20 clean runs.
- 2026-12-08: Plan accepted with the suggested answers.
- 2026-12-08: Phase 1 built. The human cut the 20-run check to 3 runs: the spike's round 2 already ran 20 with the same start command and AVD, so this round checks the wiring.

## Handoff

Phase 1, the only phase, is built and awaits the human's review. Next: their OK, then step 7 of `docs/feature-forge.md` (finish the plan). With their OK, also delete the spike branch `spike/test-avd` and its worktree `C:\Users\kgeske\AndroidStudioProjects\Any-spike-test-avd`, and the spike's old AVD, moved aside for the `setup` check to `C:\Users\kgeske\.android\avd-aside-any-test` (5.2 GB). `Any_Test` is now the one `setup` wrote, and it is stopped. The shared emulator was started for the `ready` check and left running. Gotcha: this shell sets NoDefaultCurrentDirectoryInExePath, so run `.\gradlew.bat`, not `gradlew.bat`.
