## Issue 4: Screen tests need a device (Medium)

Status: FIXED 2026-11-30. Identified: 2026-11-27. Effort: Small.

- Files: `gradle/libs.versions.toml`, `app/build.gradle.kts`, `app/src/test/`, `CLAUDE.md`, `docs/technical-details.md`
- Compose UI tests run only in `app/src/androidTest/`, so red/green for screen behaviour stalls whenever no device is attached.
- Decided 2026-11-27: add Robolectric so tests of stateless screens run on the JVM under `testDebugUnitTest`. Do it before the first plan (Issue 2, which had to come first, is fixed). `androidTest` keeps navigation smoke tests and real-device checks.
- Watch for: Robolectric may not support SDK 37 yet. If not, pin the tests to 36 in `app/src/test/resources/robolectric.properties`. Robolectric's SDK 36 may need Java 21 to run, and the project's toolchain is 17 (not tested). If so, run only the tests on a Java 21 launcher. Pinning to 35 probably will not work now that `minSdk` is 36 (not tested). The first run downloads a large Android runtime jar.
- `MainScreenTest` is already on the v2 rule (`androidx.compose.ui.test.junit4.v2`). It is a stateless-screen test, so move it to the JVM here.
- Acceptance: a stateless-screen test using `createComposeRule()` runs in `testDebugUnitTest` with no device attached. `CLAUDE.md` and `docs/technical-details.md` say which screen tests go where.

### Repair

- Robolectric 4.18.1 runs `MainScreenTest` (moved to `app/src/test/`) under `testDebugUnitTest`. It supports SDK 37, so the tests are not pinned to 36.
- SDK 37 needs Java 21. On 17 the test failed with "Android SDK 37 requires Java 21 (have Java 17)". The whole toolchain moved to 21, rather than a separate launcher for tests, in its own `[build]` commit. The app's classes are still Java 17 format (checked: class version 61, debug and release).
- The `--add-opens` flags are the full list from Robolectric's setup guide.
- `MainActivityTest` is a new device test that the app launches to the main screen. It was added first, because the move left no device test that starts the app.
- Checked that the JVM test fails when the empty message changes, and that `testDebugUnitTest` passes with no phone or emulator attached.
- Files: `gradle/libs.versions.toml`, `app/build.gradle.kts`, `app/src/test/kotlin/com/stungeye/any/ui/main/MainScreenTest.kt`, `app/src/androidTest/kotlin/com/stungeye/any/MainActivityTest.kt`, `CLAUDE.md`, `README.md`, `docs/technical-details.md`, `docs/build-and-release.md`, `docs/tidying-code.md`, `docs/issues-and-fixes.md`
