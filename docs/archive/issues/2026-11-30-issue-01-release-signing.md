## Issue 1: Release signing and Play setup are not done (High: blocks the first release)

Status: FIXED 2026-11-30. Identified: 2026-11-27. Effort: Medium.

- Files: `app/build.gradle.kts`, `app/proguard-rules.pro`, `docs/build-and-release.md`
- There is no upload keystore or release signing config, R8 is off (`isMinifyEnabled = false`), and the app is not enrolled in Play App Signing.
- Direction: create an upload keystore and keep it out of git (`.gitignore` already covers `*.jks`, `*.keystore`, and `keystore.properties`). Read signing values from `keystore.properties` and fail `assembleRelease` and `bundleRelease` when they are missing. Turn on `isMinifyEnabled` and `isShrinkResources`. Build an AAB with `bundleRelease`. Enrolling in Play App Signing is the human's step.
- Acceptance: `bundleRelease` produces a signed, minified AAB. The smoke test passes on a minified release build. `docs/build-and-release.md` has the signing and release steps.

### Repair

- Decided 2026-11-30: sideload first, with a separate key from the human's other apps. Enrolling in Play is dropped from this issue. How to move later is in `docs/build-and-release.md`, Signing.
- `assembleRelease` and `bundleRelease` sign with the key named in `keystore.properties`. `checkReleaseSigning` hangs off `preReleaseBuild`, so a missing value or keystore file fails the build before R8 runs. It works with the configuration cache.
- R8 and resource shrinking are on. The APK went from 25 MB to 1.6 MB. No keep rules were needed.
- No JVM test: Gradle signing is checked by running it. Before the change both tasks passed with no key and left an unsigned build. After it, they fail with no file. A missing value, a blank value, and a missing keystore file were checked with `assembleRelease`. With the key, the APK and AAB carry its certificate.
- Files: `app/build.gradle.kts`, `docs/build-and-release.md`, `docs/issues-and-fixes.md`
