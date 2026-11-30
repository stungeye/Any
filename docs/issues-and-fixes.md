# Issue Log

Open issues only. Each entry gives just enough context to fix it without repeating the investigation. Fix one with a mend brief from `docs/mind-meld.md`, or schedule it in a plan.

Next issue number: 7. Numbers are never reused.

Decided 2026-11-29: the open issues (1 and 4) are cleared before the first plan.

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

## Issue 4: Screen tests need a device (Medium)

Status: OPEN. Identified: 2026-11-27. Effort: Small.

- Files: `gradle/libs.versions.toml`, `app/build.gradle.kts`, `app/src/test/`, `CLAUDE.md`, `docs/technical-details.md`
- Compose UI tests run only in `app/src/androidTest/`, so red/green for screen behaviour stalls whenever no device is attached.
- Decided 2026-11-27: add Robolectric so tests of stateless screens run on the JVM under `testDebugUnitTest`. Do it before the first plan (Issue 2, which had to come first, is fixed). `androidTest` keeps navigation smoke tests and real-device checks.
- Watch for: Robolectric may not support SDK 37 yet. If not, pin the tests to 36 in `app/src/test/resources/robolectric.properties`. Robolectric's SDK 36 may need Java 21 to run, and the project's toolchain is 17 (not tested). If so, run only the tests on a Java 21 launcher. Pinning to 35 probably will not work now that `minSdk` is 36 (not tested). The first run downloads a large Android runtime jar.
- `MainScreenTest` is already on the v2 rule (`androidx.compose.ui.test.junit4.v2`). It is a stateless-screen test, so move it to the JVM here.
- Acceptance: a stateless-screen test using `createComposeRule()` runs in `testDebugUnitTest` with no device attached. `CLAUDE.md` and `docs/technical-details.md` say which screen tests go where.

## Issue 6: The launch window is always light (Low)

Status: OPEN. Identified: 2026-11-30. Effort: Small.

- Files: `app/src/main/res/values/themes.xml`
- `Theme.Any` extends `android:Theme.Material.Light.NoActionBar`, so the launch window may flash white in dark mode before Compose draws. Not checked on a device. Compose itself follows dark mode.
- Direction: use a day/night parent, or a dark theme in `values-night/`.
- Acceptance: in dark mode, a cold launch shows no light window.
