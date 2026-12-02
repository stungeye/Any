## Issue 10: A device test failed once on return to Settings (Low)

Status: FIXED 2026-12-02. Identified: 2026-12-01. Effort: Small.

- Files: `app/src/androidTest/kotlin/com/stungeye/any/SettingsNavigationTest.kt`
- `addProvider_backArrow_returnsToSettings_andForgetsWhatWasTyped` failed once in a full `connectedDebugAndroidTest` run: "Providers" was found but "not displayed" right after the back arrow. It then passed 3 times alone and in the next full run. Settings starts over at Loading on each visit and reads on the IO dispatcher, which `waitForIdle` does not wait for.
- 2026-12-02: `provider_canBeAddedWithAKey_givenNoKey_andDeleted` in the same class timed out once in a full run, in `waitForRow("Key saved")` after Save (5 seconds). The class then passed alone, 11 of 11. Likely the same cause.
- Possible direction: wait for the heading (`waitFor("Providers")`) before asserting, as the other tests do. Check whether 5 seconds is too short for a Keystore save on a busy emulator.
- Acceptance: the test passes in 10 full runs in a row.

### Repair

- After the back arrow, the test now waits until "Providers" is on screen (`waitForShown`), instead of checking once.
- The test waits now give up after 15 seconds, not 5. Each Settings visit reads every provider's key through the Keystore, and a busy emulator can take longer than 5 seconds.
- While checking the fix, `addProvider_againWhileTheLastFormIsClosing_staysOpen` failed every time, on `main` too. It stopped the test clock, then scrolled to Save, and scrolling needs the clock. The test now scrolls before it stops the clock. Folded into this fix with the human's OK.
- Checked: `connectedDebugAndroidTest` passed 10 full runs in a row on the emulator.
- No app code changed.
