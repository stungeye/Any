## Issue 5: minSdk is lower than the app needs (Low)

Status: FIXED 2026-11-29. Identified: 2026-11-29. Effort: Small.

- Files: `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `ui/theme/Theme.kt`, `app/src/main/res/mipmap-*/`, `app/src/main/res/xml/backup_rules.xml`, `docs/technical-details.md`, `docs/build-and-release.md`
- `minSdk` is 24, so every release needs testing on Android 7 and code must allow for old APIs and old WebViews. The app is for its owner only, and requiring a modern phone is fine.
- Decided 2026-11-29: raise it. The level is for the brief to settle. Suggested: 36, the API level of the main emulator. The only phone is a Pixel 8 Pro; check its Android version first. It can be lowered later if others are to use the app.
- Watch for: lint then fails with `ObsoleteSdkInt`. Tried at 36 on 2026-11-29, it found three: `tools:targetApi` in the manifest, the `SDK_INT` check in `Theme.kt`, and the `mipmap-anydpi-v26` folder. Not flagged but also dead: `backup_rules.xml` (API 30 and lower) and the launcher `.webp` files that only older versions use. Do it before Issue 2 replaces the icon, or with it.
- Acceptance: `minSdk` is the agreed level, `standardCheck` passes, and the code and resources that only served older versions are gone. The docs give the new level, with no Android 7 release check.

### Repair

- Decided 2026-11-29: `minSdk` is 36 (Android 16). The only phone, a Pixel 8 Pro, runs Android 17. The launcher icon cleanup was done here, so Issue 2 only replaces the artwork.
- Removed what only older versions used: `tools:targetApi` and `fullBackupContent` in the manifest, `backup_rules.xml`, the `SDK_INT` check in `Theme.kt`, and the ten launcher `.webp` files. `mipmap-anydpi-v26/` is now `mipmap-anydpi/`.
- The Android 7 release check and the API 24 emulator are out of the docs.
- Files: `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `ui/theme/Theme.kt`, `app/src/main/res/`, `docs/technical-details.md`, `docs/build-and-release.md`, `docs/issues-and-fixes.md`
