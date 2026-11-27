# Any — project notes

## Decisions
- **App name:** Any (`app_name` in `app/src/main/res/values/strings.xml`).
- **Application ID / namespace:** `com.stungeye.any`. This is reverse-domain notation for any.stungeye.com.
  It becomes permanent once the app is published on Google Play.
- **Template:** `android create empty-activity` (Jetpack Compose, Navigation 3, Material 3).
- **SDKs:** minSdk 24, compileSdk 37, targetSdk 37.
- **Toolchain:** AGP 9.5.3 (bumped from the template's 9.0.1, which didn't support compileSdk 37),
  Gradle 9.6.0, Kotlin 2.3.20, JDK 17 toolchain (Gradle auto-provisions it into `~/.gradle/jdks`).

## Done
- Project created; `assembleDebug` and `testDebugUnitTest` pass.
- Installed `platforms/android-37.0` SDK package.
- Debug APK runs on the `Medium_Phone_API_36.1` emulator.

## Next
- Test on Pixel 8 Pro (enable Developer options + USB debugging, then `android run`).
- Before Play release: create an upload keystore and release signing config (keep the keystore
  out of git), enable R8 (`isMinifyEnabled = true`), build an AAB with `bundleRelease`,
  and enroll in Play App Signing.
- Replace the template launcher icon and "Hello Android" screen.
