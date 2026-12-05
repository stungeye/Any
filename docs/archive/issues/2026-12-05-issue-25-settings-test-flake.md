## Issue 25: SettingsNavigationTest fails now and then (Low)

Status: FIXED 2026-12-05. Identified: 2026-12-04. Effort: Small.

- Files: `app/src/androidTest/kotlin/com/stungeye/any/SettingsNavigationTest.kt`
- In building Checkpoint 2b, the class failed 3 times in 6 runs on the emulator and passed 2 of 2 on the commit before. Each failure was a 15 s `waitUntil` timeout, in a different test: `modelTest_afterRotation_stillShowsTheResult` waiting for the provider row (twice), and `addProvider_againWhileTheLastFormIsClosing_staysOpen`. Each passes alone. The failures came while the emulator was busy, such as with unit tests running beside it. 2b did not change the settings screens; its one new work at launch is building `BridgeHttp`'s `OkHttpClient` as `MainActivity` composes.
- Measured on `main` (e88eb55), 2026-12-04, on the emulator:
  - Through `adb shell am instrument`, reusing one install: 10 of 10 passed idle, and 10 of 10 with the unit tests looping on the host.
  - Through Gradle's `connectedDebugAndroidTest`, which installs fresh each run, with the unit tests looping: 8 of 10 passed. Run 7 timed out in `waitForRow("Key needed")` after Save in `modelTest_afterRotation_stillShowsTheResult`, as in 2b. In run 8 the emulator bogged down: Compose stayed busy for 4 minutes in `provider_canBeAddedWithAKey_givenNoKey_andDeleted` (`AppNotIdleException`), and the next runs took 9 minutes each.
- In run 7's logcat, the soft keyboard finished opening about 2 s after the form was filled in and stayed open until the test ended. In passing tests it hides right after Save, as the form closes. So the Save tap did not close the form; the wait for the row was not too short. A guess, not checked: under load the tap lands while the keyboard is still opening and the layout moves, so the tap is lost. The test does not record the screen at a timeout, so this cannot yet be told apart from Save showing a form error.
- `BridgeHttp` is unlikely to matter: building one `OkHttpClient` takes milliseconds. The comparison with the commit before 2b was not run.
- Direction (decided 2026-12-05): device tests that type data only to set up the step they check get it from `app.llm.settings` instead, so the keyboard, animations, and a slow emulator cannot break their setup.
  - `modelTest_afterRotation_stillShowsTheResult`: save the provider, with no key, and the model with `saveProvider` and `saveModel`. Then open the model, tap Test, and recreate.
  - `model_canBeAdded_andDeleted`: save the provider with `saveProvider`. Add and delete the model through the UI, as now.
  - `addProvider_againWhileTheLastFormIsClosing_staysOpen`: move it to a Robolectric test of `MainNavigation` with `FakeLlm`, as in `MainNavigationTest`, and remove the device version.
  - `provider_canBeAddedWithAKey_givenNoKey_andDeleted` stays the one test that adds a provider and key through the real UI and Keystore. The tests where typing is what's checked (rotation, back arrow, saved state, accessibility) stay as they are.
  - The `waitOrLogScreen` diagnostics are dropped unless still useful.
- Acceptance: the class passes 10 runs in a row through Gradle, with the unit tests looping on the host.

### Repair

- `modelTest_afterRotation_stillShowsTheResult` saves its provider, with no key, and its model through `app.llm.settings`, then opens the model, taps Test, and recreates. `model_canBeAdded_andDeleted` saves its provider the same way, and still adds and deletes the model through the UI.
- `addProvider_againWhileTheLastFormIsClosing_staysOpen` is now a Robolectric test in `MainNavigationTest`, with `FakeLlm`. The device version is gone. It fails if `EditProvider.adding()` gives every new form the same key (checked by changing it, then restoring it). The two tests there share a `showNavigation()` helper.
- `provider_canBeAddedWithAKey_givenNoKey_andDeleted` stays the one test that adds a provider and key through the real UI and Keystore. The tests where typing is what is checked are unchanged, the core-rule tests among them.
- Checked: 10 of 10 runs through Gradle with the unit tests looping on the host, after a cold boot of the emulator. Each run took about 1 minute, against about 3 before. `MainNavigationTest`, `standardCheck`, and `connectedDebugAndroidTest` pass. The full device suite ran on the phone, because another session was using the emulator; `AppErrorsTest` was rerun alone after the phone locked during the first run.
- Not proven: why the Save tap did not close the form in run 7. The tests that still type and tap Save could meet it again, less often.
- Files: `app/src/androidTest/kotlin/com/stungeye/any/SettingsNavigationTest.kt`, `app/src/test/kotlin/com/stungeye/any/MainNavigationTest.kt`.
