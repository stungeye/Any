# Issue Log

Open issues only. Each entry gives just enough context to fix it without repeating the investigation. Fix one with a mend brief from `docs/mind-meld.md`, or schedule it in a plan.

Next issue number: 28. Numbers are never reused.

Statuses:

- `OPEN`: logged, not scheduled.
- `PLANNED (Phase N)`: scheduled in `docs/PLAN.md`.
- `NEEDS DECISION`: waiting on a decision from the human.

Fixed issues move to `docs/archive/issues/` with status `FIXED YYYY-MM-DD`. Issues decided as not worth fixing move to `docs/no-fix-issues.md` with status `NO FIX PLANNED`.

Entry format:

```markdown
## Issue NN: Short problem statement (High | Medium | Low)

Status: OPEN. Identified: YYYY-MM-DD. Effort: Small | Medium | Large.

- Files: paths
- What is wrong, and how to see it.
- Possible direction.
- Acceptance: how we will know it is fixed.
```

Kotlin paths below are relative to `app/src/main/kotlin/com/stungeye/any/` unless they start with `app/`.

---

## Issue 25: SettingsNavigationTest fails now and then (Low)

Status: OPEN. Identified: 2026-12-04. Effort: Small.

- Files: `app/src/androidTest/kotlin/com/stungeye/any/SettingsNavigationTest.kt`
- In building Checkpoint 2b, the class failed 3 times in 6 runs on the emulator and passed 2 of 2 on the commit before. Each failure was a 15 s `waitUntil` timeout, in a different test: `modelTest_afterRotation_stillShowsTheResult` waiting for the provider row (twice), and `addProvider_againWhileTheLastFormIsClosing_staysOpen`. Each passes alone. The failures came while the emulator was busy, such as with unit tests running beside it. 2b did not change the settings screens; its one new work at launch is building `BridgeHttp`'s `OkHttpClient` as `MainActivity` composes.
- Measured on `main` (e88eb55), 2026-12-04, on the emulator:
  - Through `adb shell am instrument`, reusing one install: 10 of 10 passed idle, and 10 of 10 with the unit tests looping on the host.
  - Through Gradle's `connectedDebugAndroidTest`, which installs fresh each run, with the unit tests looping: 8 of 10 passed. Run 7 timed out in `waitForRow("Key needed")` after Save in `modelTest_afterRotation_stillShowsTheResult`, as in 2b. In run 8 the emulator bogged down: Compose stayed busy for 4 minutes in `provider_canBeAddedWithAKey_givenNoKey_andDeleted` (`AppNotIdleException`), and the next runs took 9 minutes each.
- In run 7's logcat, the soft keyboard finished opening about 2 s after the form was filled in and stayed open until the test ended. In passing tests it hides right after Save, as the form closes. So the Save tap did not close the form; the wait for the row was not too short. A guess, not checked: under load the tap lands while the keyboard is still opening and the layout moves, so the tap is lost. The test does not record the screen at a timeout, so this cannot yet be told apart from Save showing a form error.
- `BridgeHttp` is unlikely to matter: building one `OkHttpClient` takes milliseconds. The comparison with the commit before 2b was not run.
- Possible direction: print the screen's semantics tree when a wait times out, rerun through Gradle under load until it fails, and fix what the screen shows (for example, wait for the keyboard to settle before tapping Save).
- Acceptance: the class passes 10 runs in a row through Gradle, with the unit tests looping on the host.

## Issue 26: Some addresses that reach the phone itself are not blocked (Low)

Status: OPEN. Identified: 2026-12-05. Effort: Small.

- Files: `runtime/BridgeHttp.kt` (`isNotThisDevice`, `ipv4Inside`)
- Found in Phase 3's code review, not tested. `isNotThisDevice` blocks the phone's own addresses through `NetworkInterface`, which lists unicast addresses only. While the phone is a hotspot, Linux also gives it the subnet-router anycast address of each IPv6 prefix it serves (the prefix with the last 64 bits zero). That address looks public, so even an unmarked host resolving to it passes, if a TCP connection to it is answered. Also, `ipv4Inside` does not read the local NAT64 prefix `64:ff9b:1::/48` or a network's own NAT64 prefix, so the phone's own IPv4 address in those forms is not seen as its own. That needs a translator on the LAN to send traffic back in.
- Possible direction: also block an IPv6 address with the last 64 bits zero whose prefix matches one of the phone's own (`InterfaceAddress.networkPrefixLength`). First check on a phone with its hotspot on whether such a connection is answered at all.
- Acceptance: a test that a marked and an unmarked host at the phone's subnet-router anycast address get `private-address`.

## Issue 27: The emulator boot wait fails in Windows PowerShell (Low)

Status: OPEN. Identified: 2026-12-04. Effort: Small.

- Files: `docs/build-and-release.md` (Devices)
- Windows PowerShell 5.1 drops the double quotes inside the single-quoted `adb shell` script. While the emulator is still booting, `getprop` prints nothing, the test becomes `[ != 1 ]`, the shell prints `[: 1: unexpected operator`, and the command returns before Android has booted. Seen on 2026-12-04 when starting the emulator for Issue 25.
- Possible direction: a script with no inner double quotes, such as `while [ x$(getprop sys.boot_completed) != x1 ]; do sleep 2; done`. Try it from PowerShell 5.1 on an emulator that is still booting.
- Acceptance: run from PowerShell 5.1 right after `android emulator start`, the command returns only once `getprop sys.boot_completed` is `1`.
