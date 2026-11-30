# Build and Release

Commands, toolchain, devices, gotchas, signing, and release steps. Builds run on Windows.

## Commands (Windows PowerShell)

From the repo root, name one or more tasks. No `JAVA_HOME` setup is needed (see Toolchain).

The standard check, run before calling any work done. It needs no device. Format first with `spotlessApply`, so the check fails only on real problems:

```powershell
.\gradlew.bat --console=plain spotlessApply
```

```powershell
.\gradlew.bat --console=plain standardCheck
```

`standardCheck` is defined in the root `build.gradle.kts`. It covers every module, and the build fails if a module's type is one it does not know how to check.

One focused test class, for the red/green loop (use your test class name; there are no JVM tests yet):

```powershell
.\gradlew.bat --console=plain :app:testDebugUnitTest --tests "*SomeTest"
```

| Task                            | What it does                                     |
| ------------------------------- | ------------------------------------------------ |
| `standardCheck`                 | `spotlessCheck`, plus unit tests, lint, and UI test compile for each module |
| `spotlessApply`                 | Formats all Kotlin and `.gradle.kts` files       |
| `spotlessCheck`                 | Fails if any file is not formatted               |
| `testDebugUnitTest`             | JVM unit tests                                   |
| `lintDebug`                     | Android lint. Fails on any warning               |
| `assembleDebug`                 | Debug APK                                        |
| `compileDebugAndroidTestKotlin` | Compiles UI tests without a device               |
| `connectedDebugAndroidTest`     | UI tests. Needs a device or emulator             |
| `bundleRelease`                 | Play bundle. Not set up yet (Issue 1)            |

## Devices

- Emulator: `Medium_Phone_API_36.1`. To start it in the background (wait until `adb devices` lists it as `device`):

  ```powershell
  android emulator start Medium_Phone_API_36.1
  ```

- To install and open the debug build (after `assembleDebug`), then take a screenshot:

  ```powershell
  android run --apks=app\build\outputs\apk\debug\app-debug.apk --device=emulator-5554
  ```

  ```powershell
  android screen capture --device=emulator-5554 -o build\demo.png
  ```

- Phone: Pixel 8 Pro, serial `38231FDJG00136`.
- `connectedDebugAndroidTest` runs on every attached device. With both attached, set `$env:ANDROID_SERIAL` to the target serial (from `adb devices`) in the same command as Gradle. With the `android` CLI, pass `--device=<serial>`.

## Toolchain

- AGP 9.5.3, Gradle 9.9.3, Kotlin 2.4.21. The template shipped AGP 9.0.1, which does not support compileSdk 37.
- App code compiles with a JDK 17 toolchain (`jvmToolchain(17)`), which Gradle downloads into `~/.gradle/jdks`.
- `gradle/gradle-daemon-jvm.properties` runs the Gradle daemon on Java 25, also downloaded on demand, so builds do not depend on `JAVA_HOME`.
- Android Studio must support the AGP version. Rabbit 2 (2026.2.2 Patch 3) syncs and runs this project. Older versions do not: Panda 4 supports up to AGP 9.2, Rabbit 1 up to 9.4.
- SDK packages: `platforms/android-37.0` and `platforms/android-37.1`.
- Formatting: ktfmt in kotlinlang style (4-space indents), run by the Spotless plugin from the root `build.gradle.kts`. ktfmt has no options, so style is never a decision. Android Studio's own Reformat Code does not match it exactly. Install the ktfmt plugin in Android Studio and set its style to Kotlinlang, or run `spotlessApply` before committing. `kotlin.code.style=official` in `gradle.properties` matches it closely.
- Dependencies were all on the latest stable versions on 2026-11-27. All versions live in `gradle/libs.versions.toml`.

## Gotchas

### Lint gate

`app/build.gradle.kts` sets `warningsAsErrors = true`, so `lintDebug` fails on any warning. Three checks are kept as informational: `AndroidGradlePluginVersion`, `GradleDependency`, and `OldTargetApi`. They warn when a newer version comes out, which would fail a build that nothing changed. They still appear in the report (`app/build/reports/lint-results-debug.txt`). Read it when upgrading.

### Gradle daemon crash

The daemon once crashed during `lintAnalyzeDebug` with `EXCEPTION_ACCESS_VIOLATION` in a JIT compiler thread. It was a JVM bug, not a build error. Rerunning worked. Delete the `hs_err_pid*.log` and `replay_pid*.log` files it leaves in the repo root. `.gitignore` covers them, so they cannot be committed by accident.

### Missing resource after a folder rename

After `mipmap-anydpi-v26/` was renamed, the build failed with `resource mipmap/ic_launcher not found`, though the files were there. The incremental resource merge had dropped them. `clean` fixed it.

### Gradle wrapper checksum

The wrapper pins `distributionSha256Sum`. Android Studio's Gradle upgrade dropped it once. Upgrade from the command line instead, and run it twice (the second run updates the wrapper jar and scripts):

```powershell
.\gradlew.bat wrapper --gradle-version X --gradle-distribution-sha256-sum <sum>
```

Get the sum from `https://services.gradle.org/distributions/gradle-X-bin.zip.sha256`.

### Git settings

- `.idea/` is ignored. Android Studio regenerates it.
- `.gitattributes` keeps `gradlew` at LF line endings so it runs on Mac, Linux, and CI.
- Keystores and `keystore.properties` are ignored. Never commit keys or passwords.

## Signing

Not set up yet. See Issue 1 in `docs/issues-and-fixes.md`.

## Release steps

Written when Issue 1 is fixed. The outline:

1. Set `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Run `standardCheck`, then `connectedDebugAndroidTest` on a current emulator.
3. Run the smoke test below on a minified release build.
4. Build `bundleRelease`. Uploading to Play is the human's step. An agent never uploads or publishes.

## Smoke test

Grows with the app. Run on a device before each release.

1. Launch the app: the main screen shows with "Any" in the top bar and "No apps yet".
