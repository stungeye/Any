# Any

Any is a Kotlin Android app that makes small personal apps from a text description. What it does and why is in `docs/spec/overview.md`. It makes an app from a description with a saved LLM, then changes it or fixes its errors the same way, lists stored apps, with samples on first launch, imports apps from public GitHub folders, syncs the apps in one shared GitHub repo, runs each in its own WebView origin, and has the LLM provider and model settings. Apps call an LLM and the network only through Any, with the model the user picks for each and the hosts the user allows.

## Screens

- **Main:** lists apps by name, with each one's description. Tapping a row opens the app. A row's menu deletes the app and its saved data after a confirm. The import button imports an app from a public GitHub folder. The Sync button installs and updates the apps in the shared repo, then says what it did. The gear opens Settings. The New app button opens New app.
- **New app:** a box for the description, a model picker, and Make. While the model writes, it shows about how many tokens have come and the time, with Stop. The new app then opens in its place. Change app uses the same screen, asking what should change, then goes back to the app. So does Fix on the App screen's error bar, which sends the page's errors with an optional note.
- **App:** runs one app full-screen in a WebView, under a thin bar with its name, a back arrow, and a menu. The menu's App settings changes the app's model and the hosts it may reach, and shows what the app is for and the tokens its last make or change used. Change app opens the change screen, and Undo last change puts back the version before.
- **Settings:** lists LLM providers and whether each has a key, then saved models. A radio button picks the default model. The Shared repo row opens a form for the GitHub folder that holds the user's apps, and its token.
- **Provider:** adds, edits, or deletes a provider and its key.
- **Model:** adds, edits, or deletes a saved model: its provider, model ID, effort, and token limit. Test streams a short reply from a saved model.

## Tech stack

| Area       | Library / tool                                     |
| ---------- | -------------------------------------------------- |
| Language   | Kotlin                                             |
| UI         | Jetpack Compose, Material 3                        |
| Apps       | Android WebView, Pico CSS (classless)              |
| Navigation | Navigation 3                                       |
| Tests      | JUnit 4, Compose UI test, Robolectric, MockWebServer |
| Coroutines | kotlinx-coroutines                                 |
| JSON       | kotlinx-serialization                              |
| HTTP       | OkHttp                                             |
| Formatting | ktfmt (kotlinlang style) through Spotless          |

## Start here

1. `README.md` (this file): what the app is and where the code lives.
2. `docs/spec/overview.md`: what the app does and why.
3. `docs/technical-details.md`: constraints, architecture, and conventions.
4. `CLAUDE.md`: how we work, and a map of the other docs.

There are two modules. `:app` is the app. `:llm` is a library that talks to LLM providers. It stores their settings and keys, and streams replies from OpenAI-compatible, OpenRouter, Claude, OpenAI, and Gemini providers. The Settings screens and the bridge use it.

Kotlin source root: `app/src/main/kotlin/com/stungeye/any/`.

- Entry point: `MainActivity.kt`, with `AnyApplication.kt` holding the `Llm` and the app store
- Stored apps: `apps/` (the store, the samples, import, and sync), with the samples in `app/src/main/assets/samples/`
- Making apps: `generator/` (the request, the reply's checks, the save), with the prompt in `app/src/main/assets/generator/`
- Running apps: `runtime/` (the page, its requests, the WebView, the bridge, the data wipe), with the base CSS in `app/src/main/assets/any/`
- Navigation: `Navigation.kt` (back stack and destinations) and `NavigationKeys.kt` (one key per destination)
- Screens: `ui/<feature>/`, with the theme in `ui/theme/`
- Tests: `app/src/test/` (JVM: logic and screens) and `app/src/androidTest/` (on a device). `llm/src/testFixtures/` holds a fake provider for `:app`'s tests

## How work happens

Work is agreed first (`docs/mind-meld.md`), then built one phase at a time with red/green TDD (`docs/feature-forge.md`). `CLAUDE.md` maps the rest.

## Build and test

Commands (Windows PowerShell), toolchain, devices, and release steps are in `docs/build-and-release.md`.
