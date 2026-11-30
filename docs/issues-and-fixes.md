# Issue Log

Open issues only. Each entry gives just enough context to fix it without repeating the investigation. Fix one with a mend brief from `docs/mind-meld.md`, or schedule it in a plan.

Next issue number: 6. Numbers are never reused.

Decided 2026-11-29: the issues open today (1, 2, 4, and 5) are cleared before the first plan.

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

## Issue 1: Release signing and Play setup are not done (High: blocks the first release)

Status: OPEN. Identified: 2026-11-27. Effort: Medium.

- Files: `app/build.gradle.kts`, `app/proguard-rules.pro`, `docs/build-and-release.md`
- There is no upload keystore or release signing config, R8 is off (`isMinifyEnabled = false`), and the app is not enrolled in Play App Signing.
- Direction: create an upload keystore and keep it out of git (`.gitignore` already covers `*.jks`, `*.keystore`, and `keystore.properties`). Read signing values from `keystore.properties` and fail `assembleRelease` and `bundleRelease` when they are missing. Turn on `isMinifyEnabled` and `isShrinkResources`. Build an AAB with `bundleRelease`. Enrolling in Play App Signing is the human's step.
- Acceptance: `bundleRelease` produces a signed, minified AAB. The smoke test passes on a minified release build. `docs/build-and-release.md` has the signing and release steps.

## Issue 2: Template placeholder code remains (Low)

Status: OPEN. Identified: 2026-11-27. Effort: Small.

- Files: `ui/main/MainScreen.kt`, `ui/main/MainScreenViewModel.kt`, `data/DataRepository.kt`, `app/src/test/kotlin/com/stungeye/any/ui/main/MainScreenViewModelTest.kt`, `app/src/main/res/drawable/ic_launcher_*.xml`, `app/src/main/res/mipmap-*/`
- The app still shows the template's "Hello Android!" screen and launcher icon. `DefaultDataRepository` emits a fixed `listOf("Android")`.
- `MainScreen` has hard-coded text outside `strings.xml` ("OK" and "Error loading data: ..."), a button that does nothing, and a `TODO` comment.
- `MainScreenViewModelTest.uiState_onItemSaved_isDisplayed` is a copy of `uiState_initiallyLoading`. It never checks the `Success` state. There is no main-dispatcher rule, which a real `viewModelScope` test will need.
- Direction: replace all of this before the first plan (see the decision above). What stands in for the template screen and icon until then is for the brief to settle. Keep the route/screen split and the repository interface pattern.
- Acceptance: no template screen, text, icon, or placeholder test remains.

## Issue 4: Screen tests need a device (Medium)

Status: OPEN. Identified: 2026-11-27. Effort: Small.

- Files: `gradle/libs.versions.toml`, `app/build.gradle.kts`, `app/src/test/`, `CLAUDE.md`, `docs/technical-details.md`
- Compose UI tests run only in `app/src/androidTest/`, so red/green for screen behaviour stalls whenever no device is attached.
- Decided 2026-11-27: add Robolectric so tests of stateless screens run on the JVM under `testDebugUnitTest`. Do it after Issue 2 and before the first plan: a test written now would cover the template screen that Issue 2 removes. `androidTest` keeps navigation smoke tests and real-device checks.
- Watch for: Robolectric may not support SDK 37 yet. If not, pin the tests to 36 in `app/src/test/resources/robolectric.properties`. Robolectric's SDK 36 may need Java 21 to run, and the project's toolchain is 17 (not tested). If so, run only the tests on a Java 21 launcher, or pin to 35. The first run downloads a large Android runtime jar.
- Acceptance: a stateless-screen test using `createComposeRule()` runs in `testDebugUnitTest` with no device attached. `CLAUDE.md` and `docs/technical-details.md` say which screen tests go where.

## Issue 5: minSdk is lower than the app needs (Low)

Status: OPEN. Identified: 2026-11-29. Effort: Small.

- Files: `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `ui/theme/Theme.kt`, `app/src/main/res/mipmap-*/`, `app/src/main/res/xml/backup_rules.xml`, `docs/technical-details.md`, `docs/build-and-release.md`
- `minSdk` is 24, so every release needs testing on Android 7 and code must allow for old APIs and old WebViews. The app is for its owner only, and requiring a modern phone is fine.
- Decided 2026-11-29: raise it. The level is for the brief to settle. Suggested: 36, the API level of the main emulator. The only phone is a Pixel 8 Pro; check its Android version first. It can be lowered later if others are to use the app.
- Watch for: lint then fails with `ObsoleteSdkInt`. Tried at 36 on 2026-11-29, it found three: `tools:targetApi` in the manifest, the `SDK_INT` check in `Theme.kt`, and the `mipmap-anydpi-v26` folder. Not flagged but also dead: `backup_rules.xml` (API 30 and lower) and the launcher `.webp` files that only older versions use. Do it before Issue 2 replaces the icon, or with it.
- Acceptance: `minSdk` is the agreed level, `standardCheck` passes, and the code and resources that only served older versions are gone. The docs give the new level, with no Android 7 release check.
