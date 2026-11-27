# Any — project notes

## Decisions
- **App name:** Any (`app_name` in `app/src/main/res/values/strings.xml`).
- **Application ID / namespace:** `com.stungeye.any`. This is reverse-domain notation for any.stungeye.com.
  It becomes permanent once the app is published on Google Play.
- **Template:** `android create empty-activity` (Jetpack Compose, Navigation 3, Material 3).
- **SDKs:** minSdk 24, compileSdk 37.1, targetSdk 37. Compose 1.13+ (BOM 2026.11.01) requires
  compileSdk 37.1. That only affects which APIs the code compiles against, not runtime behaviour.
- **Toolchain:** AGP 9.5.3 (bumped from the template's 9.0.1, which didn't support compileSdk 37),
  Gradle 9.9.3, Kotlin 2.4.21. App code compiles with a JDK 17 toolchain (Gradle auto-provisions it into
  `~/.gradle/jdks`).
  - The Gradle wrapper pins `distributionSha256Sum`. Android Studio's Gradle upgrade dropped it once, so
    upgrade with `.\gradlew.bat wrapper --gradle-version X --gradle-distribution-sha256-sum <sum>`
    (sum from `https://services.gradle.org/distributions/gradle-X-bin.zip.sha256`), run twice.
  - `gradle/gradle-daemon-jvm.properties` (added by Android Studio) runs the Gradle daemon itself on
    Java 25, auto-downloaded, so builds don't depend on `JAVA_HOME`.
  - AGP must also be supported by the installed Android Studio. Android Studio Rabbit 2 (2026.2.2 Patch 3)
    syncs and runs this project with AGP 9.5.3. Older Studios don't: Panda 4 only supports up to AGP 9.2,
    and Rabbit 1 up to 9.4.
- **Dependencies:** all on latest stable as of 2026-11-27. Lint's version check reported nothing outdated.
- **Backup:** `allowBackup=true`, with `backup_rules.xml` (API ≤30) and `data_extraction_rules.xml`
  (API 31+) wired in the manifest. Both are still empty templates, so everything gets backed up. Add
  excludes before storing anything sensitive (tokens, device-specific IDs).
- **Git:** `.idea/` is ignored entirely (Android Studio regenerates it). `.gitattributes` keeps `gradlew`
  LF so it runs on Mac/Linux/CI.

## Done
- Project created; `assembleDebug` and `testDebugUnitTest` pass.
- Installed `platforms/android-37.0` and `platforms/android-37.1` SDK packages.
- Debug APK runs on the `Medium_Phone_API_36.1` emulator.
- Debug APK runs on the Pixel 8 Pro (serial `38231FDJG00136`; pass `--device=` when the emulator is also up).
- Git repo initialised on `main`.
- Upgraded Android Studio to Rabbit 2. The project builds and runs from Studio on the API 36.1 emulator.
- Template cleanup:
  - `windowSoftInputMode="adjustResize"` moved from `<application>`, where it was ignored (the window
    got `adjust=pan`), to `<activity>`, verified as `adjust=resize` on the emulator.
  - Backup rule files wired into the manifest.
  - Fixed the "Hello $name !" typo that made the template's UI test fail.
  - Updated all dependencies.
- Verified: unit tests pass, the UI test (`connectedDebugAndroidTest`) passes on the emulator, and lint
  reports 0 issues.

## Next
- Before Play release: create an upload keystore and release signing config (keep the keystore
  out of git), enable R8 (`isMinifyEnabled = true`), build an AAB with `bundleRelease`,
  and enroll in Play App Signing.
- Replace the template launcher icon and "Hello Android" screen.
