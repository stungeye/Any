# Any

Any is a Kotlin Android app. What it does is not decided yet; the first plan will set it. Today it is the `android create empty-activity` template, cleaned up and on current dependencies.

## Screens

- **Main:** the template's placeholder screen.

## Tech stack

| Area       | Library / tool                                     |
| ---------- | -------------------------------------------------- |
| Language   | Kotlin                                             |
| UI         | Jetpack Compose, Material 3                        |
| Navigation | Navigation 3                                       |
| State      | AndroidX ViewModel, `StateFlow`, lifecycle-aware collection |
| Tests      | JUnit 4, kotlinx-coroutines-test, Compose UI test  |
| Formatting | ktfmt (kotlinlang style) through Spotless          |

## Start here

1. `README.md` (this file): what the app is and where the code lives.
2. `docs/technical-details.md`: rules, architecture, and conventions.
3. `CLAUDE.md`: how we work, and a map of the other docs.
4. `docs/issues-and-fixes.md`: open issues.

Kotlin source root: `app/src/main/kotlin/com/stungeye/any/`.

- Entry point: `MainActivity.kt`
- Navigation: `Navigation.kt` (back stack and destinations) and `NavigationKeys.kt` (one key per destination)
- Screens: `ui/<feature>/`, with the theme in `ui/theme/`
- Data: `data/`
- Tests: `app/src/test/` (JVM unit tests) and `app/src/androidTest/` (UI tests on a device)

## How work happens

Work is planned before it is built. The human and the agent first agree on what to build (`docs/mind-meld.md`). That becomes either a phased plan in `docs/PLAN.md` or a short brief for a single fix. Then it is built one phase at a time with red/green TDD (`docs/feature-forge.md`), with a local commit for each green step and a review at the end of each phase. Known problems are logged in `docs/issues-and-fixes.md`; ones not worth fixing go to `docs/no-fix-issues.md`. Finished plans and fixed issues move to `docs/archive/`.

## Build and test

Commands (Windows PowerShell), toolchain, devices, and release steps are in `docs/build-and-release.md`.
