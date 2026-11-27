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

These are the target shape for all new code, and the one place they are written down. `docs/tidying-code.md` has the moves that bring old code toward them.

### Structure

- **Packages by feature:** `ui/<feature>/` holds a feature's route, screen, ViewModel, and UI state. `data/<area>/` holds repositories and models. Not packages by type.
- **Dependencies:** passed into constructors as interfaces, so tests use fakes. Pass in a `CoroutineDispatcher` where code switches dispatchers. If several screens come to share dependencies, wire them in one place rather than in each screen.
- **Libraries:** every dependency goes through `gradle/libs.versions.toml`. Remove ones nothing uses.

### Compose

- **Route and screen:** `XRoute` gets the ViewModel, collects state with `collectAsStateWithLifecycle()`, and passes it down. `XScreen` is stateless: it takes the `UiState`, event lambdas, and `modifier`. Previews and UI tests use the stateless screen. (The template uses two `MainScreen` overloads instead.)
- **Modifier:** every reusable composable takes `modifier: Modifier = Modifier` as its first optional parameter and applies it once, to its root.
- **State hoisting:** state lives in the lowest common owner. Leaf composables do not reach for a ViewModel.
- **No logic in composables** beyond layout decisions. Formatting and branching on data go in the ViewModel or a plain function, where a unit test can reach them.
- **Previews** for each stateless screen, covering its main states.
- **Navigation:** screens take navigation lambdas such as `onItemClick: (NavKey) -> Unit`. Only `Navigation.kt` touches the back stack. Pass IDs in keys, not whole objects.

### ViewModels and data

- **State:** one immutable `UiState` per screen, exposed as `StateFlow`. The `MutableStateFlow` stays private. Use a sealed interface when the screen has distinct states (loading, error, content), with an exhaustive `when` and no `else`.
- **No Android UI types:** no `Context`, `Resources`, or Compose types in a ViewModel.
- **Errors:** ViewModels report error types. The UI layer maps them to string resources.
- **Data access:** repositories own it. ViewModels do not call the network or disk directly.

### Kotlin

- `val` and read-only types (`List`, not `MutableList`) in state and public APIs.
- No `!!`. Use a guard, a default, or a type that cannot be null.
- Extension functions only where they read naturally at the call site.

### Tests

- **Where:** JVM tests mirror the main package under `app/src/test/kotlin/`. Compose UI tests go under `app/src/androidTest/kotlin/` and drive the stateless screen.
- **Names** state the behaviour: `refresh_withNetworkError_showsError`. Backtick names with spaces work in `app/src/test/` only, not in `androidTest`.
- **One behaviour per test.** No duplicate tests.
- **Shared fakes and rules** live in one place, not copied into each test file.

### Formatting and lint

- Formatting belongs to ktfmt (kotlinlang style), applied by `spotlessApply`. Do not format by hand or tidy for layout.
- Lint stays at zero issues, unused resources included. A `@Suppress` or lint `ignore` carries a comment saying why.

## Manifest

- `windowSoftInputMode="adjustResize"` sits on `<activity>`. The template put it on `<application>`, where Android ignores it (the window got `adjust=pan`).

## Persistence and backup

- No app data is stored yet.
- `allowBackup="true"`, with `backup_rules.xml` (API 30 and lower) and `data_extraction_rules.xml` (API 31 and up) wired in the manifest. Both are still empty, so everything is backed up. Add excludes before storing anything sensitive or device-specific, such as tokens or device IDs.

## Ideas not yet planned

- None yet. Record ideas here in a line or two; turn one into work with `docs/mind-meld.md`.
