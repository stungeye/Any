# Issue Log

Open issues only. Each entry gives just enough context to fix it without repeating the investigation. Fix one with a mend brief from `docs/mind-meld.md`, or schedule it in a plan.

Next issue number: 5. Numbers are never reused.

Statuses:

- `OPEN`: logged, not scheduled.
- `PLANNED (Phase N)`: scheduled in `docs/PLAN.md`.
- `NEEDS DECISION`: waiting on a decision from the human.

Fixed issues move to `docs/archive/issues/` with status `FIXED YYYY-MM-DD`. Issues decided as not worth fixing move to `docs/no-fix-issues.md` with status `NO FIX PLANNED`.

Entry format:

```markdown
## Issue NN: Short problem statement (High | Medium | Low)

Status: OPEN. Identified: YYYY-MM-DD. Effort: Small | Medium | Large.

- Files: paths
- What is wrong, and how to see it.
- Possible direction.
- Acceptance: how we will know it is fixed.
```

Kotlin paths below are relative to `app/src/main/kotlin/com/stungeye/any/` unless they start with `app/`.

---

## Issue 1: Release signing and Play setup are not done (High: blocks the first release)

Status: OPEN. Identified: 2026-11-27. Effort: Medium.

- Files: `app/build.gradle.kts`, `app/proguard-rules.pro`, `docs/build-and-release.md`
- There is no upload keystore or release signing config, R8 is off (`isMinifyEnabled = false`), and the app is not enrolled in Play App Signing.
- Direction: create an upload keystore and keep it out of git (`.gitignore` already covers `*.jks`, `*.keystore`, and `keystore.properties`). Read signing values from `keystore.properties` and fail `assembleRelease` and `bundleRelease` when they are missing. Turn on `isMinifyEnabled` and `isShrinkResources`. Build an AAB with `bundleRelease`. Enrolling in Play App Signing is the human's step.
- Acceptance: `bundleRelease` produces a signed, minified AAB. The smoke test passes on a minified release build. `docs/build-and-release.md` has the signing and release steps.

## Issue 2: Template placeholder code remains (Low)

Status: OPEN. Identified: 2026-11-27. Effort: Small.

- Files: `ui/main/MainScreen.kt`, `ui/main/MainScreenViewModel.kt`, `data/DataRepository.kt`, `app/src/test/kotlin/com/stungeye/any/ui/main/MainScreenViewModelTest.kt`, `app/src/main/res/drawable/ic_launcher_*.xml`, `app/src/main/res/mipmap-*/`
- The app still shows the template's "Hello Android!" screen and launcher icon. `DefaultDataRepository` emits a fixed `listOf("Android")`.
- `MainScreen` has hard-coded text outside `strings.xml` ("OK" and "Error loading data: ..."), a button that does nothing, and a `TODO` comment.
- `MainScreenViewModelTest.uiState_onItemSaved_isDisplayed` is a copy of `uiState_initiallyLoading`. It never checks the `Success` state. There is no main-dispatcher rule, which a real `viewModelScope` test will need.
- Direction: replace all of this as part of the first feature plan, rather than polishing it on its own. Keep the route/screen split and the repository interface pattern.
- Acceptance: no template screen, text, icon, or placeholder test remains.

## Issue 3: Code style setting does not match the code (Low)

Status: NEEDS DECISION. Identified: 2026-11-27. Effort: Small.

- Files: `gradle.properties`, `app/build.gradle.kts`, all Kotlin files
- The template's Kotlin uses 2-space indents (ktfmt's Google style), but `gradle.properties` sets `kotlin.code.style=official`, which is 4 spaces. Reformatting a file in Android Studio will reindent the whole file and bury the real change in the diff.
- Direction: pick one style and make a tool enforce it, so tidying never spends effort on formatting. Options: ktfmt (Google or Kotlinlang style) through the Spotless Gradle plugin with a `spotlessCheck` in the verify step, or an `.editorconfig` that matches Android Studio's formatter.
- Decision needed: which style, and whether formatting is checked in the build.
- Acceptance: one style, set in the repo. Reformatting an unchanged file produces no diff.

## Issue 4: Screen tests need a device (Medium)

Status: OPEN. Identified: 2026-11-27. Effort: Small.

- Files: `gradle/libs.versions.toml`, `app/build.gradle.kts`, `app/src/test/`, `CLAUDE.md`, `docs/technical-details.md`
- Compose UI tests run only in `app/src/androidTest/`, so red/green for screen behaviour stalls whenever no device is attached.
- Decided 2026-11-27: add Robolectric so tests of stateless screens run on the JVM under `testDebugUnitTest`. Do it as the first step of the first feature plan, not before: a test written now would cover the template screen that Issue 2 removes. `androidTest` keeps navigation smoke tests and real-device checks.
- Watch for: Robolectric may not support SDK 37 yet. If not, pin the tests to 36 in `app/src/test/resources/robolectric.properties`. The first run downloads a large Android runtime jar.
- Acceptance: a stateless-screen test using `createComposeRule()` runs in `testDebugUnitTest` with no device attached. `CLAUDE.md` and `docs/technical-details.md` say which screen tests go where.
