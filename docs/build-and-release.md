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

One focused test class, for the red/green loop (use your test class name):

```powershell
.\gradlew.bat --console=plain :app:testDebugUnitTest --tests "*SomeTest"
```

| Task                            | What it does                                     |
| ------------------------------- | ------------------------------------------------ |
| `standardCheck`                 | `spotlessCheck`, plus JVM tests, lint, and device test compile for each module |
| `spotlessApply`                 | Formats all Kotlin and `.gradle.kts` files       |
| `spotlessCheck`                 | Fails if any file is not formatted               |
| `testDebugUnitTest`             | JVM tests: logic, and stateless screens and theme resources on Robolectric |
| `lintDebug`                     | Android lint. Fails on any warning               |
| `assembleDebug`                 | Debug APK                                        |
| `compileDebugAndroidTestKotlin` | Compiles device tests without a device           |
| `connectedDebugAndroidTest`     | Device tests. Needs a device or emulator         |
| `assembleRelease`               | Signed, minified APK. Needs `keystore.properties` |
| `bundleRelease`                 | Signed Play bundle. Not used yet. Needs `keystore.properties` |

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

- The debug build is `com.stungeye.any.debug`, labelled "Any Debug" in the launcher, so it installs next to the release build. Its top bar still says "Any".
- `connectedDebugAndroidTest` uninstalls the debug build when it finishes, which deletes that build's data. The release build is left alone.
- To put a file in the debug build's data for a demo, such as a made-up `files/llm/settings.json`, force-stop the app, then pipe the file in from Git Bash: `adb exec-in run-as com.stungeye.any.debug sh -c 'mkdir -p files/llm && cat > files/llm/settings.json' < settings.json`. Writing JSON with `adb shell` from PowerShell loses its quotes.
- Phone: Pixel 8 Pro, serial `38231FDJG00136`.
- `connectedDebugAndroidTest` runs on every attached device. With both attached, set `$env:ANDROID_SERIAL` to the target serial (from `adb devices`) in the same command as Gradle. With the `android` CLI, pass `--device=<serial>`.

## Backup check

To back up and restore the debug build on the emulator, without a Google account. It changes emulator settings, so put them back after.

1. Use the app, then go Home. Do not force-stop it: `bmgr` does not back up a stopped app ("Backup is not allowed").
2. `adb shell bmgr enable true`, then `adb shell bmgr transport com.android.localtransport/.LocalTransport`.
3. Cloud mode: `adb shell settings put secure backup_local_transport_parameters "is_encrypted=true"`. Device transfer: use `"is_device_transfer=true"` instead.
4. `adb shell bmgr backupnow com.stungeye.any.debug`, then `adb shell pm clear com.stungeye.any.debug`, then `adb shell bmgr restore 1 com.stungeye.any.debug`. The `1` is the set from `adb shell bmgr list sets`.
5. Put it back: `adb shell settings delete secure backup_local_transport_parameters`, `adb shell bmgr transport com.google.android.gms/.backup.BackupTransportService`, and `adb shell bmgr enable false`.

When typing with `adb shell input`, the emulator's keyboard may show a stylus tutorial the first time a field is tapped. It swallows the typed text. Tap Cancel.

To drive the screens from the command line, as the smoke test does, `tools/screen.ps1` lists what is on screen and taps by text. It works on the emulator unless given `-Device`.

```powershell
.\tools\screen.ps1 texts
```

```powershell
.\tools\screen.ps1 tap "Add provider"
```

Add `-Index 2` to tap the second match, such as the Gemini type button when a field also says "Gemini". To type into the tapped field, use `adb shell input text "made-up-key"`. `adb shell input keyevent 4` hides the keyboard, and `adb shell input swipe 540 1800 540 600` scrolls down to a button below the screen.

## Toolchain

- AGP 9.5.3, Gradle 9.9.3, Kotlin 2.4.21. The template shipped AGP 9.0.1, which does not support compileSdk 37.
- App code compiles, and JVM tests run, on a JDK 21 toolchain (`jvmToolchain(21)`), which Gradle downloads into `~/.gradle/jdks`. The compiled code stays in Java 17 format (`compileOptions`). Do not lower the toolchain: Robolectric needs Java 21 for SDK 37.
- The first Robolectric run for an SDK downloads its Android runtime jar (249 MB for SDK 37) from Maven Central into `~/.m2`. Gradle does not manage that download, so the run needs the network. Later runs use the cached jar.
- `gradle/gradle-daemon-jvm.properties` runs the Gradle daemon on Java 25, also downloaded on demand, so builds do not depend on `JAVA_HOME`.
- Android Studio must support the AGP version. Rabbit 2 (2026.2.2 Patch 3) syncs and runs this project. Older versions do not: Panda 4 supports up to AGP 9.2, Rabbit 1 up to 9.4.
- SDK packages: `platforms/android-37.0` and `platforms/android-37.1`.
- Formatting: ktfmt in kotlinlang style (4-space indents), run by the Spotless plugin from the root `build.gradle.kts`. ktfmt has no options, so style is never a decision. Android Studio's own Reformat Code does not match it exactly. Install the ktfmt plugin in Android Studio and set its style to Kotlinlang, or run `spotlessApply` before committing. `kotlin.code.style=official` in `gradle.properties` matches it closely.
- Dependencies were all on the latest stable versions on 2026-11-27. All versions live in `gradle/libs.versions.toml`.

## Gotchas

### Lint gate

Each module's `build.gradle.kts` sets `warningsAsErrors = true`, so `lintDebug` fails on any warning. Three checks are kept as informational: `AndroidGradlePluginVersion`, `GradleDependency`, and `OldTargetApi`. They warn when a newer version comes out, which would fail a build that nothing changed. They still appear in the report (`<module>/build/reports/lint-results-debug.txt`). Read it when upgrading.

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

Decided 2026-11-30: sideload first, with a key of its own (not shared with other apps). This key is Any's identity. If it is lost, the installed app cannot be updated without uninstalling it, which deletes its data.

- Keystore: `%USERPROFILE%\keys\any-release.keystore`, alias `any-release`. Keep a backup of the file and its password in two places off this machine. Nobody can reset it.
- Certificate SHA-256 (public): `96f9ae29513e9176038822ea22a6c14294b99de9de58ac11247c66c0dca504fd`.
- `keystore.properties` in the repo root (ignored by git) holds `release.storeFile`, `release.storePassword`, `release.keyAlias`, and `release.keyPassword`. Use forward slashes in the path. In a password, write each backslash twice.
- If a value or the keystore file is missing, `checkReleaseSigning` stops the release build at the start. Debug builds and `standardCheck` do not need the key.

Moving to Play later: give Play this key as the app signing key when enrolling, then use a separate upload key. If Play generates its own key instead, its copy cannot update a sideloaded one. Check Play's current rules first.

## Release steps

1. Set `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Run `standardCheck`, then `connectedDebugAndroidTest` on a current emulator.
3. Build the APK. It lands in `app/build/outputs/apk/release/app-release.apk`:

   ```powershell
   .\gradlew.bat --console=plain assembleRelease
   ```

4. Check that it is signed with the certificate above:

   ```powershell
   & (Get-ChildItem "$env:LOCALAPPDATA\Android\Sdk\build-tools\*\apksigner.bat" | Sort-Object { [version]$_.Directory.Name } | Select-Object -Last 1).FullName verify --print-certs app\build\outputs\apk\release\app-release.apk
   ```

5. Run the smoke test below on it, on the emulator.
6. Installing it on the phone is the human's step:

   ```powershell
   adb -s 38231FDJG00136 install -r app\build\outputs\apk\release\app-release.apk
   ```

An agent never uploads or publishes.

## Smoke test

Grows with the app. Run on a device before each release. `tools/screen.ps1` can drive it (see Devices).

1. Launch the app: the main screen shows with "Any" in the top bar and "No apps yet".
2. Tap the gear: Settings opens. Back returns to the main screen.
3. Add a Claude provider with a made-up key (never a real one), then a model on it, for example `claude-haiku-5-5` at Low. Open the model and tap Test: it says "The provider did not accept the key." This checks that R8 kept what the call needs. Delete the provider afterwards.
4. Do the same with an OpenAI provider (the form fills in `https://api.openai.com/v1`) and `gpt-5-mini` at Low: Test says "The provider did not accept the key." Delete the provider afterwards.
5. Do the same with a Gemini provider (the form fills in `https://generativelanguage.googleapis.com/v1`) and `gemini-3.8-flash` at Low: Test says "The provider did not accept the key." Gemini answers a bad key with status 400, so this checks that it is read as one. Delete the provider afterwards.
