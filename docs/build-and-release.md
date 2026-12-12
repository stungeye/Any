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

The device tests. `test` cold-boots the test emulator (see Devices), runs `connectedDebugAndroidTest` on that device only, and stops the emulator. It fails unless each module that ran reported at least one test and the device stayed up. Do not run `connectedDebugAndroidTest` directly: it can report `BUILD SUCCESSFUL` having run no tests.

```powershell
.\tools\device.ps1 test
```

One device test class, in `:app`. A name without a package is taken to be in `com.stungeye.any`:

```powershell
.\tools\device.ps1 test -Class SomeTest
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
| `connectedDebugAndroidTest`     | Device tests. Run them with `tools\device.ps1 test` |
| `assembleRelease`               | Signed, minified APK. Needs `keystore.properties` |
| `bundleRelease`                 | Signed Play bundle. Not used yet. Needs `keystore.properties` |

## Devices

- Test emulator: `Any_Test`, on `emulator-5556`. Only `test` uses it. It runs an ATD image (made for automated tests, no Play Store) with 4 GB of RAM and no window. Each `test` run cold-boots it (about 20 s) and stops it after: left running, it slows down and crashes. Set it up once per PC. `setup` writes the AVD if it is missing. If the system image is missing, `setup` and `test` stop and print the one command that installs it (about 900 MB). Ask the human before running it.

  ```powershell
  .\tools\device.ps1 setup
  ```

- Shared emulator: `Medium_Phone_API_36.1`, on `emulator-5554`. It is for demos and the smoke test. Before using it, run `ready`. It starts the emulator if it is not running, and returns once Android has booted, or at once if it already has. It stops with a reason if the emulator is not ready within 5 minutes. `ready` takes `-Device <serial>` for the phone.

  ```powershell
  .\tools\device.ps1 ready
  ```

  `restart` stops the shared emulator and cold-boots it, such as when it has slowed down. Ask the human first: another session may be using it.

  ```powershell
  .\tools\device.ps1 restart
  ```

- `test -Device <serial>` runs the tests on another device: the phone, or `emulator-5554` for the shared emulator, which it starts if needed.
- `test` checks that the device answers before the run: its activity manager must reply within 10 s (a well one takes about 50 ms). Gradle prints nothing while the tests run, so if it prints nothing for 15 minutes, `test` stops it and checks again. If the test emulator does not answer, or restarts or its `system_server` crashes during the run, `test` cold-boots it and runs the tests once more. If it fails again, or the device is not the test emulator, `test` stops with the reason.
- Sessions take turns. The script holds a lock on each device while it works. `test` first takes a lock on its repo folder too, since runs on two devices from one folder share `build/` and its test results. A waiting session shows who holds the lock. `test` waits up to 45 minutes for each lock, long enough for a run with its rerun. `ready` and `restart` wait up to 5. Then they stop with a reason. The locks live in the temp folder: worktrees share the device locks, and each has its own folder lock. A lock left by a killed process frees itself. The emulators have a lock each, so `ready` on the shared emulator does not wait for a `test` run. The locks do not cover commands run by hand, such as installing a demo build.
- An agent's tool call ends at 10 minutes, so an agent runs `test` in the background: it may wait for a lock, then run.
- Before it starts an emulator, once it has booted, and before it stops it, the script checks which AVD holds the serial (`adb -s <serial> emu avd name`). If another AVD does, such as one started from Android Studio on port 5556, the script stops with a reason and leaves that AVD running.
- If the test emulator has not stopped 1 minute after `emu kill`, `test` ends its process. The shared emulator is never ended this way: the script stops with a reason.

- To check a device from PowerShell, loop in PowerShell and send `adb shell` one plain command each time. Never send a quoted script through `adb shell`: Windows PowerShell 5.1 drops the quotes inside it.

- To install and open the debug build (after `assembleDebug`), then take a screenshot:

  ```powershell
  android run --apks=app\build\outputs\apk\debug\app-debug.apk --device=emulator-5554
  ```

  ```powershell
  android screen capture --device=emulator-5554 -o build\demo.png
  ```

- The debug build is `com.stungeye.any.debug`, labelled "Any Debug" in the launcher, so it installs next to the release build. Its top bar still says "Any".
- The device tests uninstall the debug build when they finish, which deletes that build's data. The release build is left alone.
- To put a file in the debug build's data for a demo, such as a made-up `files/llm/settings.json`, force-stop the app, then pipe the file in from Git Bash: `adb exec-in run-as com.stungeye.any.debug sh -c 'mkdir -p files/llm && cat > files/llm/settings.json' < settings.json`. Writing JSON with `adb shell` from PowerShell loses its quotes.
- Phone: Pixel 8 Pro, serial `38231FDJG00136`. Before device tests, unlock it and set a long screen timeout: a test that runs after the screen locks fails with "No compose hierarchies found".
- Both emulators can run at once: the test emulator takes 3 to 4 GB of memory, the idle shared one about 2 GB. If runs slow down for no reason, the PC may be short of memory. Ask the human.

## Driving the screens

To drive the screens from the command line, as the smoke test does, `tools/screen.ps1` lists what is on screen and taps by text. It works on the shared emulator unless given `-Device`.

```powershell
.\tools\screen.ps1 texts
```

```powershell
.\tools\screen.ps1 tap "Add provider"
```

Add `-Index 2` to tap the second match, such as the Gemini type button when a field also says "Gemini". To type into the tapped field, use `adb shell input text "made-up-key"`. `adb shell input keyevent 4` hides the keyboard, and `adb shell input swipe 540 1800 540 600` scrolls down to a button below the screen.

An app's page is not in the `texts` list. Tap inside it by position with `adb shell input tap <x> <y>`, from a screenshot.

When typing with `adb shell input`, the emulator's keyboard may show a stylus tutorial the first time a field is tapped. It swallows the typed text. Tap Cancel.

## Backup check

To back up and restore the debug build on the emulator, without a Google account. It changes emulator settings, so put them back after.

1. Use the app, then go Home. Do not force-stop it: `bmgr` does not back up a stopped app ("Backup is not allowed").
2. `adb shell bmgr enable true`, then `adb shell bmgr transport com.android.localtransport/.LocalTransport`.
3. Cloud mode: `adb shell settings put secure backup_local_transport_parameters "is_encrypted=true"`. Device transfer: use `"is_device_transfer=true"` instead.
4. `adb shell bmgr backupnow com.stungeye.any.debug`, then `adb shell pm clear com.stungeye.any.debug`, then `adb shell bmgr restore 1 com.stungeye.any.debug`. The `1` is the set from `adb shell bmgr list sets`.
5. Put it back: `adb shell settings delete secure backup_local_transport_parameters`, `adb shell bmgr transport com.google.android.gms/.backup.BackupTransportService`, and `adb shell bmgr enable false`.

## Toolchain

- AGP 9.5.3, Gradle 9.9.3, Kotlin 2.4.21.
- App code compiles, and JVM tests run, on a JDK 21 toolchain (`jvmToolchain(21)`), which Gradle downloads into `~/.gradle/jdks`. The compiled code stays in Java 17 format (`compileOptions`). Do not lower the toolchain: Robolectric needs Java 21 for SDK 37.
- The first Robolectric run for an SDK downloads its Android runtime jar (249 MB for SDK 37) from Maven Central into `~/.m2`. Gradle does not manage that download, so the run needs the network. Later runs use the cached jar.
- `gradle/gradle-daemon-jvm.properties` runs the Gradle daemon on Java 25, also downloaded on demand, so builds do not depend on `JAVA_HOME`.
- Android Studio must support the AGP version: Rabbit 2 (2026.2.2 Patch 3) or later.
- SDK packages: `platforms/android-37.0` and `platforms/android-37.1`.
- Formatting: ktfmt in kotlinlang style (4-space indents), run by the Spotless plugin from the root `build.gradle.kts`. ktfmt has no options, so style is never a decision. Android Studio's own Reformat Code does not match it exactly. Install the ktfmt plugin in Android Studio and set its style to Kotlinlang, or run `spotlessApply` before committing. `kotlin.code.style=official` in `gradle.properties` matches it closely.

## Gotchas

### Lint gate

Each module's `build.gradle.kts` sets `warningsAsErrors = true`, so `lintDebug` fails on any warning. Four checks are kept as informational: `AndroidGradlePluginVersion`, `GradleDependency`, `NewerVersionAvailable`, and `OldTargetApi`. They warn when a newer version comes out, which would fail a build that nothing changed. They still appear in the report (`<module>/build/reports/lint-results-debug.txt`). Read it when upgrading.

### Stuck emulator

An emulator left running for hours stops answering now and then: its activity manager hangs, or Android's watchdog kills `system_server` and the tests stop with "System has crashed". `adb` still answers `getprop`, so it looks up, but `am` commands and installs hang. `test` cold-boots its own emulator for each run, so this is rare there. If `test` finds it anyway, it cold-boots the test emulator and runs again (see Devices). If the shared emulator breaks, ask the human, then run `.\tools\device.ps1 restart`.

### Gradle daemon crash

An `EXCEPTION_ACCESS_VIOLATION` crash in a JIT compiler thread is a JVM bug, not a build error. Rerun, then delete the `hs_err_pid*.log` and `replay_pid*.log` files it leaves in the repo root.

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
2. Run `standardCheck`, then `.\tools\device.ps1 test` on a current emulator.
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

Grows with the app. Run on a device before each release. `tools/screen.ps1` can drive it (see Driving the screens).

1. Launch the app on a fresh install: the main screen shows "Any" in the top bar, and lists Chat, Grid Flip, Home, Tally, To-do, and Weather, each with a description.
2. Tap Tally: it opens under a top bar that says "Tally", in Any's colours. Tap the count twice, go back, and open it again: it shows 2. Rotate the phone: it still shows 2.
3. Open Weather, type a place such as London, and tap Find: it asks "Let Weather reach `geocoding-api.open-meteo.com`?". Tap Allow, then a place in the list: it asks the same for `api.open-meteo.com`. Tap Allow: the weather now and for the next few days shows. This checks that R8 kept what `any.fetch` needs.
4. Open Grid Flip's row menu and tap Delete: the confirm names it. Delete removes it from the list.
5. Tap the import button and paste `https://github.com/stungeye/Any/tree/main/app/src/main/assets/samples/tally`: "Imported Tally." shows, and a new Tally row is listed. Open it: it counts. Import the same URL again: "Updated Tally." shows, and no row is added. Delete the imported Tally.
6. Tap the Sync button: it says "Set a shared repo in Settings first." Tap the gear: Settings opens. Tap Shared repo, save the URL from step 5 with no token, and go back. Tap Sync: Tally is named under Installed, and a new row is listed. Tap Sync again: "Everything is up to date." Delete the new Tally. This checks that R8 kept what reads GitHub's answer.
   - In Settings, add a made-up token to the shared repo: the row shows the URL and "Token saved". Sync says "GitHub did not accept the token." Then remove the shared repo: the row says "Not set".
7. Add each provider below with a made-up key (never a real one), then a model on it at Low. Open the model and tap Test: it says "The provider did not accept the key." This checks that R8 kept what each call needs. Delete each provider afterwards, except Claude, which step 8 uses.
   - Claude, with `claude-haiku-5-5`.
   - OpenAI, with `gpt-5-mini`. The form fills in `https://api.openai.com/v1`.
   - Gemini, with `gemini-3.8-flash`. The form fills in `https://generativelanguage.googleapis.com/v1`. Gemini answers a bad key with status 400, so this checks that it is read as one.
8. Open Chat and send "Hi": it asks "Which model should Chat use?". Tap Use with the Claude model: the chat says "The provider did not accept the key." This checks that R8 kept what `any.llm` needs. Then delete the Claude provider.
