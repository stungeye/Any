## Issue 7: Debug and release builds cannot be installed together (Medium)

Status: FIXED 2026-11-30. Identified: 2026-11-30. Effort: Small.

- Files: `app/build.gradle.kts`, `app/src/debug/`, `docs/build-and-release.md`
- Both builds are `com.stungeye.any` but are signed with different keys. Installing the release APK over a debug build on the emulator fails with `INSTALL_FAILED_UPDATE_INCOMPATIBLE`. Switching means an uninstall, which deletes Any's data. Device tests install the debug build, so they should hit the same conflict on a phone that has the release build (not tested).
- Direction: give the debug build `applicationIdSuffix = ".debug"` and its own launcher label. The top bar should still say "Any".
- Acceptance: both builds are installed on one device at once with different labels. `connectedDebugAndroidTest` passes and leaves the release build in place.

### Repair

- The debug build has `applicationIdSuffix = ".debug"` and a `launcher_label` override ("Any Debug"). The manifest label uses `launcher_label`. The top bar still uses `app_name`.
- `DebugBuildTest` checks the debug build's ID and label. `MainScreenTest` checks the top bar says "Any" (pinned before the change). All 4 device tests pass on the emulator.
- Side-by-side install checked by hand on the emulator: both builds installed, with different labels and the release certificate intact. `connectedDebugAndroidTest` then passed and left the release build in place.
- Not tested on the phone. It was not touched.
- Files: `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `app/src/main/res/values/strings.xml`, `app/src/debug/res/values/strings.xml`, `app/src/androidTest/kotlin/com/stungeye/any/DebugBuildTest.kt`, `docs/build-and-release.md`, `docs/technical-details.md`, `docs/issues-and-fixes.md`
