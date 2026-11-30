# Any

Any is a Kotlin Android app that makes small personal apps from a text description. What it does and why is in `docs/spec/overview.md`. Today it is still the `android create empty-activity` template, cleaned up and on current dependencies.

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
2. `docs/spec/overview.md`: what the app does and why.
3. `docs/technical-details.md`: constraints, architecture, and conventions.
4. `CLAUDE.md`: how we work, and a map of the other docs.

Kotlin source root: `app/src/main/kotlin/com/stungeye/any/`.

- Entry point: `MainActivity.kt`
- Navigation: `Navigation.kt` (back stack and destinations) and `NavigationKeys.kt` (one key per destination)
- Screens: `ui/<feature>/`, with the theme in `ui/theme/`
- Data: `data/`
- Tests: `app/src/test/` (JVM unit tests) and `app/src/androidTest/` (UI tests on a device)

## How work happens

Work is agreed first (`docs/mind-meld.md`), then built one phase at a time with red/green TDD (`docs/feature-forge.md`). `CLAUDE.md` maps the rest.

## Build and test

Commands (Windows PowerShell), toolchain, devices, and release steps are in `docs/build-and-release.md`.
