## Issue 2: Template placeholder code remains (Low)

Status: FIXED 2026-11-30. Identified: 2026-11-27. Effort: Small.

- Files: `ui/main/MainScreen.kt`, `ui/main/MainScreenViewModel.kt`, `data/DataRepository.kt`, `ui/theme/Color.kt`, `app/src/test/kotlin/com/stungeye/any/ui/main/MainScreenViewModelTest.kt`, `app/src/main/res/drawable/ic_launcher_*.xml`, `app/src/main/res/mipmap-anydpi/`
- The app still shows the template's "Hello Android!" screen and launcher icon. `DefaultDataRepository` emits a fixed `listOf("Android")`.
- Most of `Color.kt` is a commented-out colour list from the template.
- `MainScreen` has hard-coded text outside `strings.xml` ("OK" and "Error loading data: ..."), a button that does nothing, and a `TODO` comment.
- `MainScreenViewModelTest.uiState_onItemSaved_isDisplayed` is a copy of `uiState_initiallyLoading`. It never checks the `Success` state. There is no main-dispatcher rule, which a real `viewModelScope` test will need.
- Direction: replace all of this before the first plan (see the decision above). What stands in for the template screen and icon until then is for the brief to settle. Keep the route/screen split and the repository interface pattern.
- Acceptance: no template screen, text, icon, or placeholder test remains.

### Repair

- `MainScreen` is now a stateless screen with the "Any" top bar and "No apps yet". `DataRepository`, `MainScreenViewModel`, and `MainScreenViewModelTest` are deleted: there is no data yet. The route/screen split and the repository pattern stay as conventions in `docs/technical-details.md`, not as code. Building them now would mean inventing a data model before the Runtime plan designs it.
- The theme uses dynamic color and `Color.kt` is gone. The template's light top bar title had a contrast of 1.7:1.
- The launcher icon is a white asterisk (the wildcard for "any") on dark blue. The duplicate round icon is gone.
- Libraries this left unused were removed (`lifecycle-runtime-compose`, `lifecycle-viewmodel-compose`, `kotlinx-coroutines-test`). `junit` stays for Issue 4.
- There are no JVM tests until Issue 4. `MainScreenTest` (device) covers the screen.
- Files: `ui/main/`, `ui/theme/`, `Navigation.kt`, `app/src/main/res/`, `app/src/main/AndroidManifest.xml`, `app/build.gradle.kts`, `gradle/libs.versions.toml`, the two test files, `README.md`, `docs/`
