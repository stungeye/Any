## Issue 3: Code style setting does not match the code (Low)

Status: FIXED 2026-11-27. Identified: 2026-11-27. Effort: Small.

- Files: `gradle.properties`, `app/build.gradle.kts`, all Kotlin files
- The template's Kotlin uses 2-space indents (ktfmt's Google style), but `gradle.properties` sets `kotlin.code.style=official`, which is 4 spaces. Reformatting a file in Android Studio will reindent the whole file and bury the real change in the diff.
- Direction: pick one style and make a tool enforce it, so tidying never spends effort on formatting. Options: ktfmt (Google or Kotlinlang style) through the Spotless Gradle plugin with a `spotlessCheck` in the verify step, or an `.editorconfig` that matches Android Studio's formatter.
- Acceptance: one style, set in the repo. Reformatting an unchanged file produces no diff.

### Repair

- Decided 2026-11-27: ktfmt in kotlinlang style (4-space indents), because it matches Kotlin's official conventions, the Android Kotlin style guide, and `kotlin.code.style=official`. Enforced in the build through Spotless.
- Spotless 8.12.0 and ktfmt 0.64 added to `gradle/libs.versions.toml` and configured in the root `build.gradle.kts` for all `.kt` and `.gradle.kts` files.
- `spotlessCheck` joined the standard check. The existing code was reformatted in its own `[tidy]` commit.
- Files: `gradle/libs.versions.toml`, `build.gradle.kts`, `docs/build-and-release.md`, `docs/technical-details.md`, `README.md`, and every Kotlin file (reformat).
