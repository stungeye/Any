# Any: Technical Reference

Hard constraints, product rules, architecture, and conventions. Build, toolchain, and release details are in `docs/build-and-release.md`.

## Hard constraints

- Application ID and namespace: `com.stungeye.any` (reverse-domain for any.stungeye.com). It becomes permanent once the app is published on Google Play.
- minSdk 24, targetSdk 37, compileSdk 37.1. Compose 1.13+ (BOM 2026.11.01) needs compileSdk 37.1. That only changes which APIs the code compiles against, not runtime behaviour.
- UI: Jetpack Compose, Material 3, Navigation 3. Do not switch without explicit direction.
- Kotlin source root: `app/src/main/kotlin/com/stungeye/any/`.

## Product rules

- App name: `Any` (`app_name` in `app/src/main/res/values/strings.xml`).
- All user-facing text and accessibility labels live in `app/src/main/res/values/strings.xml`.

## Architecture

The app is still the `android create empty-activity` template (see Issue 2).

| Piece                  | File                                          | Job                                                    |
| ---------------------- | --------------------------------------------- | ------------------------------------------------------ |
| `MainActivity`         | `MainActivity.kt`                             | Edge-to-edge, `AnyTheme`, hosts `MainNavigation`       |
| `MainNavigation`       | `Navigation.kt`                               | Navigation 3 back stack and `NavDisplay` entries       |
| Navigation keys        | `NavigationKeys.kt`                           | One `@Serializable` `NavKey` per destination           |
| `MainScreen`           | `ui/main/MainScreen.kt`                       | Stateful overload gets the ViewModel; stateless one draws |
| `MainScreenViewModel`  | `ui/main/MainScreenViewModel.kt`              | Maps repository data to `MainScreenUiState`            |
| `DataRepository`       | `data/DataRepository.kt`                      | Interface plus default implementation                  |
| Theme                  | `ui/theme/`                                   | Colours, typography, `AnyTheme`                        |

There is no dependency injection framework. The ViewModel factory lambda in `MainScreen` builds its repository.

## Conventions

These are the target shape for new code. `docs/tidying-code.md` moves old code toward them.

- **Packages by feature:** `ui/<feature>/` holds a feature's route, screen, ViewModel, and UI state. `data/<area>/` holds repositories and models.
- **Route and screen:** `XRoute` gets the ViewModel, collects state with `collectAsStateWithLifecycle()`, and passes it down. `XScreen` is stateless: it takes the `UiState`, event lambdas, and `modifier`. (The template uses two `MainScreen` overloads instead.)
- **State:** one immutable `UiState` per screen, exposed as `StateFlow`. Use a sealed interface when the screen has distinct states (loading, error, content).
- **Navigation:** screens take navigation lambdas such as `onItemClick: (NavKey) -> Unit`. Only `Navigation.kt` touches the back stack. Pass IDs in keys, not whole objects.
- **Dependencies:** passed into constructors as interfaces, so tests use fakes. If several screens come to share dependencies, wire them in one place rather than in each screen.
- **Errors:** ViewModels report error types. The UI layer maps them to string resources.
- **Tests:** JVM tests mirror the main package under `app/src/test/kotlin/`. Compose UI tests go under `app/src/androidTest/kotlin/` and drive the stateless screen.

## Manifest

- `windowSoftInputMode="adjustResize"` sits on `<activity>`. The template put it on `<application>`, where Android ignores it (the window got `adjust=pan`).

## Persistence and backup

- No app data is stored yet.
- `allowBackup="true"`, with `backup_rules.xml` (API 30 and lower) and `data_extraction_rules.xml` (API 31 and up) wired in the manifest. Both are still empty, so everything is backed up. Add excludes before storing anything sensitive or device-specific, such as tokens or device IDs.

## Ideas not yet planned

- None yet. Record ideas here in a line or two; turn one into work with `docs/mind-meld.md`.
