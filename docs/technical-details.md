# Any: Technical Reference

Hard constraints, architecture, and conventions: how the code is built. What the app does is in `docs/spec/`. Build, toolchain, and release details are in `docs/build-and-release.md`.

## Hard constraints

- Application ID and namespace: `com.stungeye.any` (reverse-domain for any.stungeye.com). It becomes permanent once the app is published on Google Play. The debug build adds `.debug` to the application ID only, not the namespace.
- minSdk 36 (Android 16), targetSdk 37, compileSdk 37.1. Compose 1.13+ (BOM 2026.11.01) needs compileSdk 37.1. That only changes which APIs the code compiles against, not runtime behaviour.
- UI: Jetpack Compose, Material 3, Navigation 3. Do not switch without explicit direction.
- Two modules: `:app`, and `:llm`, a library with no UI that other apps can use. Their Kotlin source roots are `app/src/main/kotlin/com/stungeye/any/` and `llm/src/main/kotlin/com/stungeye/llm/`.

## Architecture

The main screen lists apps from `AppStore`, and the App screen runs one in a WebView. The screens follow the route, screen, and ViewModel pattern below, on top of `:llm`. A Test call runs in the model form's `viewModelScope`, and making or changing an app in the New app screen's, so each lives through rotation and the background, and stops when its nav entry is cleared.

| Piece              | File                    | Job                                              |
| ------------------ | ----------------------- | ------------------------------------------------ |
| `AnyApplication`   | `AnyApplication.kt`     | Builds the one `Llm`, the `AppStore` (also the `AppGrantsStore`), `SampleApps`, `AppImporter`, the asset reader, `AppDataWiper`, `BridgeHttp`, `NetworkLock`, the `SharedRepo`, `AppSync`, and the `Generator` in the process |
| `MainActivity`     | `MainActivity.kt`       | Edge-to-edge, `AnyTheme`, hosts `MainNavigation` with the `Llm` settings, keys, and client, and the apps' pieces |
| `MainNavigation`   | `Navigation.kt`         | Navigation 3 back stack, `NavDisplay` entries, a ViewModel store for each entry |
| Navigation keys    | `NavigationKeys.kt`     | One `@Serializable` `NavKey` per destination     |
| App types          | `apps/App.kt`           | `AppId`, `AppManifest` (the author's `app.json`), `AppInfo` (Any's copy), `TokenCounts`, `App`, and `SHELL_VERSION` |
| `AppStore`         | `apps/AppStore.kt`, `apps/FileAppStore.kt` | List, read, save, undo, and delete apps in their folders |
| `AppGrantsStore`   | `apps/AppGrants.kt`, `apps/FileAppStore.kt` | Read and change what each app may use: its model and hosts |
| `SampleApps`       | `apps/SampleApps.kt`    | Copies the samples from `assets/samples/` on first launch |
| `GitHubFolder`     | `apps/GitHubFolder.kt`  | Reads a GitHub folder URL, writes it one way, and gives its files' raw URLs |
| `AppInstaller`     | `apps/AppInstaller.kt`  | Checks the `app.json`, `app.html`, and `spec.md`, if any, of a GitHub folder, and saves a new app or updates the one from the same folder |
| `AppImporter`      | `apps/AppImporter.kt`   | Fetches the files of a public folder for `AppInstaller` |
| `SharedRepo`       | `apps/SharedRepo.kt`    | Keeps the shared repo's folder, and its token in `:llm`'s `Secrets`. `read` says only whether there is a token. Only `AppSync` calls `readToken` |
| `GitHubRepo`       | `apps/GitHubRepo.kt`    | Lists a repo's files and reads one by its hash, through GitHub's API. The only code that sends the token |
| `AppSync`          | `apps/AppSync.kt`       | Compares the shared repo with the apps here, and installs, updates, skips, or leaves each, through `AppInstaller` |
| `Generator`        | `generator/Generator.kt` | Asks a saved model to write a new app, change one, or fix the errors its page hit, streams its reply with progress, checks it, and saves it: a new app with a new ID and no grants, a change under the app's own ID. Asks once more if a change's edits do not apply |
| `GeneratorReply`   | `generator/GeneratorReply.kt` | Reads a new app's or a change's tagged blocks, or the check that failed |
| `Edits`            | `generator/Edits.kt`    | Applies a change's search/replace edits to `app.html`, all or none, naming each that fails |
| Generator prompt   | `assets/generator/system.md` | The system prompt: the app format, the page's limits, styling, the bridge, changing and fixing an app, and the reply's blocks. `docs/shared-repo-guide.md` links to it and names its sections |
| App page           | `runtime/AppPage.kt`    | Builds the whole page: Any's shell, the theme's colours as `--any-*` CSS variables, and the app's fragment |
| `AppRequests`      | `runtime/AppRequests.kt` | The app's origin, the answer to every request its page makes (the page, the base CSS, or 404), and the CSP header sent with each |
| App WebView        | `runtime/AppWebView.kt` | Builds a WebView for one app: its settings, request interceptor, navigation block, the script that removes WebRTC, and the hooks for dialogs, errors, and crashes |
| Page events        | `runtime/PageEvents.kt`, `runtime/PageError.kt` | `PageListener`: what the page tells Any (dialogs, errors, bridge calls, a crash, closing). `parsePageError` reads what the shell's error hook sends |
| Bridge messages    | `runtime/BridgeMessages.kt` | The JSON between the shell's `any` and Any: calls in, answers out, and the error codes |
| `BridgeCalls`      | `runtime/BridgeCalls.kt` | Runs one open app's calls: finds or asks for its model and each host, streams the reply or makes the fetch, and maps errors. Asks the user through `BridgeQuestions` |
| `BridgeHttp`       | `runtime/BridgeHttp.kt` | Makes one `any.fetch` with its own `OkHttpClient` and rules, behind `FetchClient`. Its sockets check each address just before they connect |
| `NetworkLock`      | `runtime/NetworkLock.kt` | Sets WebView's dead proxy once. No app opens until it has |
| `AppDataWiper`     | `runtime/AppDataWiper.kt` | Deletes an app's WebView data: a wipe page at its origin, then `deleteOrigin` |
| Base CSS           | `assets/any/`           | Pico 2.1.1's classless build (MIT, unmodified), and `any.css`: Any's colours over Pico's, and the app frame |
| Main screen        | `ui/main/`              | Lists apps. A tap opens one; a row menu deletes one after a confirm. The import dialog (`ImportDialog.kt`) imports one. The Sync dialog (`SyncDialog.kt`) runs a sync and shows what it did. The gear opens Settings, and the New app button the New app screen |
| App screen         | `ui/app/`               | Runs one app under a thin top bar, with its dialogs (`JsDialog.kt`), error bar (`ErrorBar.kt`), whose Fix opens the change screen with the errors, the bridge's questions (`BridgeDialogs.kt`), and App settings (`AppSettingsSheet.kt`), with About this app. Its menu also has Change app and Undo last change. `PageThemes.kt` maps Material's colours to the page's |
| New app screen     | `ui/generate/`          | A description, a model, and Make; for Change app, what should change; for Fix, how many errors and an optional note. Shows progress and Stop, asks before Back leaves while making, and gives way to the new or changed app |
| Settings           | `ui/settings/`          | Lists providers and whether each has a key, models with the default, and the shared repo |
| Provider form      | `ui/provider/`          | Adds, edits, and deletes a provider and its key  |
| Model form         | `ui/model/`             | Adds, edits, deletes, and tests a saved model. Effort labels |
| Shared repo form   | `ui/sharedrepo/`        | Sets, changes, and removes the shared repo and its token |
| `BackTopBar`       | `ui/common/BackTopBar.kt` | Top bar with a title and a back arrow          |
| Form parts         | `ui/common/FormParts.kt` | Text field, radio list, and delete dialog for forms |
| Key field          | `ui/common/KeyField.kt` | The field for a typed key or token, and `TypedKey`, which holds one |
| LLM error words    | `ui/common/LlmErrorText.kt` | The words for each `LlmError`, for any screen that calls a model |
| Theme              | `ui/theme/`             | `AnyTheme`: the phone's wallpaper colours (dynamic color), and typography |

In `:llm`:

| Piece                       | File                 | Job                                                      |
| --------------------------- | -------------------- | -------------------------------------------------------- |
| `Llm`                       | `Llm.kt`             | The one way in. Create one per process                   |
| `LlmSettings`               | `LlmSettings.kt`     | Public interface: observe and change providers and models |
| `Provider`, `SavedModel`    | `Provider.kt`, `SavedModel.kt` | What is saved, and `problems()`: why it may not be |
| `FileLlmSettings`           | `FileLlmSettings.kt` | The rules for changes, and an in-memory copy             |
| `SettingsFile`              | `SettingsFile.kt`    | The JSON file: read, write, set aside                    |
| `ApiKeys`                   | `ApiKeys.kt`         | Public interface: save, delete, and check for a key      |
| `StoredApiKeys`             | `StoredApiKeys.kt`   | Ties each key to its provider's saved host               |
| `Secrets`                   | `Secrets.kt`         | Public interface: save, read, and delete secrets of the caller's own |
| `StoredSecrets`             | `StoredSecrets.kt`   | Keeps them in an `EncryptedKeyFiles` of their own, apart from keys |
| `KeyVault`                  | `KeyVault.kt`        | Internal: write, read, and delete keys. The only way to read one |
| `EncryptedKeyFiles`         | `EncryptedKeyFiles.kt` | The key files: one folder and one alias prefix for each use |
| `KeyCipher`                 | `KeyCipher.kt`       | Internal: encrypt and decrypt with a named AES key       |
| `KeystoreCipher`            | `KeystoreCipher.kt`  | AES-256-GCM with keys in Android Keystore                |
| `LlmClient`                 | `LlmClient.kt`       | Public interface: stream a reply. Requests and events    |
| `HttpLlmClient`             | `HttpLlmClient.kt`   | The only code that puts a key in a request. HTTP rules, errors, cancelling |
| `WireFormat`                | `WireFormat.kt`      | Internal: one provider API: path, key header, other headers, body, reply. Status codes to errors, and the format for each type |
| `ChatCompletions`           | `ChatCompletions.kt` | The Chat Completions format, for OpenAI-compatible and OpenRouter |
| `ClaudeMessages`            | `ClaudeMessages.kt`  | Claude's Messages format, with its API version header    |
| `OpenAiResponses`           | `OpenAiResponses.kt` | OpenAI's Responses format, always with `store: false`    |
| `GeminiInteractions`        | `GeminiInteractions.kt` | Gemini's Interactions format, always with `store: false` |
| JSON helpers                | `JsonReading.kt`     | Read fields and error messages from a provider's JSON without throwing |
| `ServerSentEventReader`     | `ServerSentEvents.kt` | Reads a streamed reply into events                      |
| `KeyScrubber`               | `KeyScrubber.kt`     | Takes the key out of what a provider sends back          |

`:llm` uses explicit API mode, so public declarations are marked `public`. Make the rest `internal` or `private`.

There is no dependency injection framework. `AnyApplication` builds `Llm`, and `MainNavigation` passes its interfaces into each ViewModel's constructor.

## Conventions

These are the target shape for all new code, and the one place they are written down. `docs/tidying-code.md` has the moves that bring old code toward them.

### Structure

- **Packages by feature:** `ui/<feature>/` holds a feature's route, screen, ViewModel, and UI state. Not packages by type.
- **Dependencies:** passed into constructors as interfaces, so tests use fakes. Pass in a `CoroutineDispatcher` where code switches dispatchers.
- **Libraries:** every dependency goes through `gradle/libs.versions.toml`. Remove ones nothing uses.

### Compose

- **Route and screen:** `XRoute` gets the ViewModel, collects state with `collectAsStateWithLifecycle()`, and passes it down. `XScreen` is stateless: it takes the `UiState`, event lambdas, and `modifier`. Previews and UI tests use the stateless screen.
- **Modifier:** every reusable composable takes `modifier: Modifier = Modifier` as its first optional parameter and applies it once, to its root.
- **State hoisting:** state lives in the lowest common owner. Leaf composables do not reach for a ViewModel.
- **No logic in composables** beyond layout decisions. Formatting and branching on data go in the ViewModel or a plain function, where a unit test can reach them.
- **Text:** all user-facing text and accessibility labels live in `app/src/main/res/values/strings.xml`.
- **Previews** for each stateless screen, covering its main states.
- **Typed secrets:** use `KeyField`. It is an `OutlinedSecureTextField` with its `TextFieldState` in plain `remember`. `rememberTextFieldState` and `rememberSaveable` would put the text in saved state. It reports each edit through an `InputTransformation`, so none is lost if the screen goes away, and through `snapshotFlow`, which also sees undo. A typed key is held in `TypedKey`, whose `toString` leaves it out.
- **Navigation:** screens take navigation lambdas such as `onItemClick: (NavKey) -> Unit`. Only `Navigation.kt` touches the back stack. Pass IDs in keys, not whole objects.

### ViewModels and data

- **State:** one immutable `UiState` per screen, exposed as `StateFlow`. The `MutableStateFlow` stays private. Use a sealed interface when the screen has distinct states (loading, error, content), with an exhaustive `when` and no `else`.
- **No Android UI types:** no `Context`, `Resources`, or Compose types in a ViewModel.
- **Errors:** ViewModels report error types. The UI layer maps them to string resources.
- **Data access:** ViewModels do not call the network or disk directly. They go through interfaces, such as `:llm`'s.

### Kotlin

- `val` and read-only types (`List`, not `MutableList`) in state and public APIs.
- No `!!`. Use a guard, a default, or a type that cannot be null.
- Extension functions only where they read naturally at the call site.

### Tests

- **Where:** tests mirror the main package. The folder depends on what the test needs:
  - `app/src/test/kotlin/`, plain JUnit: logic, mapping, ViewModels. No Robolectric.
  - `app/src/test/kotlin/`, on Robolectric: stateless screens and theme resources. Use `@RunWith(AndroidJUnit4::class)`, and the v2 `createComposeRule()` for screens. They run on SDK 37.
  - `app/src/androidTest/kotlin/`, on a device: navigation, app launch, and what Robolectric cannot do for real, such as the WebView, edge-to-edge, key storage, and networking.
- **WebView in device tests:** `testing/AppPages.kt` opens an app from the list, finds its WebView, and runs JavaScript in its page. A script that opens a dialog must open it from a timer, because the page waits on the dialog. `testing/Rotation.kt` turns the screen. `testing/OutsideServer.kt` counts every TCP connection made to it, for network tests. Each `AppNetworkTest` case also proves its probe tried: it runs once more at the app's own origin while a recording `WebViewClient` sees it, or it must raise a CSP violation, or, for preconnect, its links must be in the page. Wait for a page with `awaitInApp`, which waits through the Compose rule. A plain loop stops Compose drawing frames in a test, so a tap never opens the app.
- **Names** state the behaviour: `refresh_withNetworkError_showsError`. Backtick names with spaces work in `app/src/test/` only, not in `androidTest`.
- **One behaviour per test.** No duplicate tests.
- **Shared fakes and rules** live in one place, not copied into each test file.
- **`:llm`'s test fixtures** (`llm/src/testFixtures/`): `FakeProvider`, a Chat Completions provider over HTTPS with a saved model and key, and the real client to call it. `:app`'s JVM tests use it to show what reaches a page.

### Formatting and lint

- Formatting belongs to ktfmt (kotlinlang style), applied by `spotlessApply`. Do not format by hand or tidy for layout.
- Lint stays at zero issues, unused resources included. A `@Suppress` or lint `ignore` carries a comment saying why.

## Networking

- `:llm` calls providers with OkHttp. `llmHttpClient` in `HttpLlmClient.kt` holds the HTTP rules from the Calls section of `docs/spec/llm.md`. `retryOnConnectionFailure(false)` also stops OkHttp sending a call again after a 408. OkHttp still sends one again after a 503 that asks to wait 0 seconds, so a network interceptor removes `Retry-After`.
- A format names the header the key goes in, but never holds the key. A key is trimmed when read. One with any character that is not visible ASCII is a bad key, and is never put in a header, because OkHttp's error for a bad header value would quote it.
- `:llm` declares `INTERNET`. OkHttp's Android build declares it too, and adds an `androidx.startup` initializer to the merged manifest.
- JVM tests call a fake provider over HTTPS with `mockwebserver3` and `okhttp-tls` (`ClientHarness`). `LlmClientFormatTest` and `KeyLeakTest` run once for each format in `FormatFixture.kt`.
- `:app` has its own `OkHttpClient`, with OkHttp's defaults, for imports only. `AppImporter` fetches from `raw.githubusercontent.com`; tests pass a `MockWebServer` URL in its place. It reads at most 1 MB and one byte of each file, so a large file is never held whole. A blocking call is not stopped by Cancel: the import runs on until the call ends, and its result is dropped.
- `GitHubRepo` has another, which never follows a redirect, so the token goes only to `api.github.com`. It asks for the branch's whole tree in one call (GitHub cuts one over 100,000 files or 7 MB short, which counts as an error), then for each file it needs by hash. A token with a character that is not visible ASCII counts as refused, for the same reason as a bad key. Its calls run on OkHttp's threads, so Cancel never waits, not even for a name lookup. With no token, GitHub allows 60 calls an hour, and each new app takes two or three.
- `BridgeHttp` has another, with the rules in `docs/spec/bridge.md`. Its address check is in its `SocketFactory`, not its `Dns`, because OkHttp does not ask the `Dns` about an address in the URL. OkHttp tries each address of a host and throws the first failure with the rest suppressed, so `BridgeHttp` looks through them for a blocked address or a failed handshake. Its time limit is a coroutine timeout, because OkHttp's call timeout starts only when a call leaves OkHttp's queue, and a lookup cannot be stopped. A host marked as on the home network gets a second client with its own address rule and its own connection pool, so a pooled connection to a private address never serves an unmarked call. Tests pass a `Dns`, the two address rules, and a trust manager for a `mockwebserver3` server.

## App runtime

- Each app runs at `https://<id>.apps.any.stungeye.com`. A request interceptor answers every request itself, from `AppRequests`. The host is never resolved.
- Apps are kept offline in three layers, because each misses something:
  - The interceptor never sees a WebSocket, `preconnect`, or a service worker's script fetch.
  - The CSP header, on every answer, blocks all but `preconnect`. `connect-src` names the app's origin over HTTPS, because `'self'` also allows a WebSocket to the app's own host, which would go to the real internet.
  - `NetworkLock` sets a WebView proxy at `127.0.0.1:1`, where nothing can listen, with `removeImplicitRules()` so loopback goes to it too. Once set, it covers every WebView in the process, but not OkHttp. The App screen's ViewModel waits for it, and shows `CannotKeepOffline` if the phone's WebView lacks the proxy or document-start scripts. While WebView is disabled or mid-update, loading it throws a `RuntimeException`; the lock and the screen's WebView factory catch it and show `WebViewUnavailable`. The lock's `lazy` runs again on the next open.
- WebRTC gets past all three (UDP). A document-start script removes its APIs from every frame it can reach; issue 17 in `docs/no-fix-issues.md` is the rest. If WebView cannot run the script, `newAppWebView` leaves JavaScript off (also the case in Robolectric).
- `shouldOverrideUrlLoading` blocks every navigation the page starts. Cookies are off for the whole process (`CookieManager`), because a cookie for `apps.any.stungeye.com` would be shared by every app. Mixed content is never allowed.
- One WebView per open app, built by `newAppWebView`: JavaScript and DOM storage on, file and content access off, and `textZoom` set from the phone's font scale. Its layout params are match-parent: with wrap-content, the page's viewport is only as tall as its content.
- The App screen builds the page once, with the colours and font scale of the moment, and destroys the WebView when it leaves composition. It pauses the WebView (`pauseApp`) when Any stops, and resumes it when Any starts. Stop, not pause, because in split screen Any is paused but still in sight. Neither `onPause` nor `pauseTimers` stops audio, so `pauseApp` also mutes the WebView (`setAudioMuted`, on a WebView with `MUTE_AUDIO`). `pauseApp` calls `pauseTimers`, which stops JavaScript timers in every WebView in Any. So the screen resumes the WebView before it destroys it: Back stops the screen first, and timers left paused would stall the WebView that wipes a deleted app's data.
- Rotation must not reload the page, so `MainActivity` handles size and orientation changes itself (`configChanges`). A change of light or dark, font scale, or locale still recreates the activity, which reloads the page with the new values.
- What the page tells Any goes to a `PageListener`, which is the App screen's ViewModel. It lives as long as the WebView: the screen calls `onClosed` when it destroys the WebView, which cancels an open dialog and clears the errors.
  - `alert`, `confirm`, and `prompt` come through `WebChromeClient`. The page's script waits until the answer callback runs, so the ViewModel calls it once, and cancels an open dialog when the page closes.
  - The shell's error hook, an inline script in `<head>` before the app's code, posts each `error` and `unhandledrejection` as JSON to `anyErrors`, a `WebMessageListener` limited to the app's origin. The hook sends page lines and the line the fragment starts on, which `buildAppPage` writes into it once the head is built. `parsePageError` turns the error's line into a line in `app.html`. It keeps the names of the stack's frames for Details, and the whole stack, each place turned into a line in `app.html` or marked as Any's shell, for Fix.
  - The shell's bridge script, after the error hook, defines a frozen `any`. Each call posts JSON to `anyBridge`, a second `WebMessageListener` limited to the app's origin, and the answers come back through its `JavaScriptReplyProxy`. The App screen's ViewModel runs them in `BridgeCalls`, in its `viewModelScope`, so they go on in the background and stop when the app is left. `onClosed` and `onCrash` cancel every call and question; the next page's calls still run. The ViewModel keeps the questions in a queue and shows the first. A call that throws anything but cancellation answers `failed`, and one that cannot even answer just ends, so no app can take Any down.
  - `onRenderProcessGone` returns `true`, so a crashed renderer does not take Any down. The WebView cannot be used after that, so the screen drops it and shows `Stopped`.
- `AppDataWiper` runs its wipe page in a WebView that is never shown, with a JavaScript interface it calls when done. It waits at most 10 seconds, then calls `deleteOrigin` either way. An app's ID is never reused, so data a failed wipe leaves cannot be reached by any app.
- `MainViewModel` takes an app off the list as soon as the delete is confirmed, so it cannot be opened or deleted again while its data is wiped. It wipes the data before deleting the folder, so if Any stops halfway the app is listed again on the next launch, and deleting it again finishes the job. A wipe that throws, such as with no WebView, still lets the folder be deleted.
- `MainViewModel` updates only the list when it reads the apps again, so a delete that ends while a dialog is open leaves the dialog alone. When an import is cancelled, it waits for the import to stop, then reads the list, because the app may have been saved by then. `MainRoute` has it read the list again each time the screen shows, because its ViewModel lives on under the screens above it, and an app made or stopped there may have been saved.
- A sync runs in `MainViewModel`. A sync or a delete first waits for every delete, import, and sync that has not ended: a cancelled import or sync may still be saving an app, and the store still lists an app that is being deleted. `AppSync` also holds a lock, so two never run at once in the process. `AppSync` cannot see a phone change saved while that same app downloads, so no other screen may be open then. The dialog blocks the rest, but it and the next screen both take a moment to show. So `Navigation.kt` checks at each tap: Sync starts only with the main screen on top, and no screen opens over it until the dialog is closed and a cancelled sync has stopped. `MainUiState.Content.hasDialogOpen` allows one dialog at a time.
- `OpenApp` and `NewApp` carry a `visit`, like the form keys, so a screen that is still closing is never reused. A made app's `OpenApp` takes the place of `NewApp` on the back stack, so Back goes to the list. `ChangeApp` holds the `OpenApp` under it, and for a fix the page's errors themselves, since they have no ID or store to look them up by. So `PageError` is `@Serializable`, and `parsePageError` cuts each error's message and stack to 2,000 characters, because the back stack is saved state with a size limit. When a change is saved, a new `OpenApp` takes that one's place, so a new ViewModel reads the new version and the old page never runs again. Undo stays on the App screen: its ViewModel sets a new `Running` with the old version, and the screen keys the page on the app, so it builds a new one.
- The New app screen's time comes from a `TimeSource` mark, read each second, not from counting ticks. Its token count is the characters so far over 4, because `LlmClient` gives real counts only at the end.
- An imported app's ID comes from `AppId.random()`, like every other. `AppInstaller` and `AppSync` match an app to its folder by `AppInfo.sourceUrl`, which is `GitHubFolder.url`. Compare them only with `GitHubFolder.isAt` or `holds`, because the case of the owner and repo can differ.

## Manifest

- `windowSoftInputMode="adjustResize"` sits on `<activity>`. On `<application>`, Android ignores it.
- `configChanges` on `MainActivity` lists the size and orientation changes it handles itself (see App runtime).

## Persistence and backup

- Each app is a folder, `filesDir/apps/<id>/`, holding `app.html`, `spec.md` if the app has one, and `app.json` (`AppInfo`). Each file is written to a temporary file, then moved into place (`apps/ReplaceFile.kt`), in that order, so a half-saved new app has no `app.json`. The exception is a version that may hold a phone change (`AppInfo.mayHoldAPhoneChange`) and replaces an unmarked one: a `changedOnPhone` mark is written to `app.json` first, so Sync never takes a half-saved change for the repo's version. Saving an app with no spec deletes an old `spec.md`. A save that replaces an app first copies its files into `previous.tmp/`, then renames that to `previous/`, in place of an older one. A crash leaves the app as it was, and a whole previous version or none. Undo writes the files back in the order a save does, then deletes `previous/`, so an undo stopped halfway leaves a readable app and can be done again. `replaceFile` tries a refused move again a few times: on Windows, where the JVM tests run, a file just read can be held for a moment, such as by a virus scanner. A folder with a missing or unreadable `app.json`, or one whose ID is not the folder's name, is left out of the list.
- `AppInfo.sourceHashes` holds the git hash of each file an import or a sync fetched, worked out from its bytes as GitHub sent them, before a byte order mark is dropped. Sync compares them with the hashes GitHub lists. `changedOnPhone` is set by `Generator` on a change or fix, and cleared by the next import or sync. Both are in `app.json`, so Undo puts back the old ones. An app with no hashes was imported before Any kept them, and counts as changed.
- `filesDir/samples-copied` records that the samples were copied in, so a deleted sample does not come back. The main screen's ViewModel copies them before its first list. If a copy fails, the next launch tries again.
- Providers and saved models are one JSON file, `filesDir/llm/settings.json`, with a version number. A save writes a temporary file, then moves it into place, so a crash cannot leave half a file. Changing a saved property or enum name changes the format.
- A file with bad content, or another version, is renamed to `settings-unreadable-N.json` in the same folder. If the disk cannot read the file, it stays in place, the read throws `IOException`, and the next read tries again.
- Each provider's key is one file in `noBackupFilesDir/llm/`, named by a hash of the provider's ID. It holds the IV, then the encrypted key. The provider's host and ID are authenticated with it, so it decrypts only for that pair. The host is as OkHttp, which makes the calls, reads it: lower case, and an IPv6 address without brackets. Its AES key is in Keystore, under `com.stungeye.llm.api-key.` and the same hash. Changing any of these loses every saved key.
- Every save makes a fresh AES key for that provider, so a broken one needs no special case. Deleting a key deletes the file, then the AES key. If the AES key cannot be deleted, it stays, unused.
- The caller's own secrets are kept the same way, each named by a hash of its name, in `noBackupFilesDir/llm-secrets/`, with AES keys under `com.stungeye.llm.secret.`. They are tied to no host. Changing the folder, the prefix, or a secret's name loses it.
- The shared repo's folder URL is plain text in `filesDir/shared-repo.txt`, written by `GitHubFolder.url`, which drops a user name or query pasted into it. A missing or damaged file reads as no repo. Its token is the secret named `github-token`. Removing the repo also deletes a temporary file a crash left. It deletes the token first, so a failure never leaves a token with no repo to show for it.
- Keys are saved, deleted, and checked under the same lock as settings changes, so a key is never tied to a host that is no longer saved.
- An app's grants (its model and hosts) are `grants.json` in its folder. Each change reads, changes, and writes the file under one lock, so a call's answer and a change in App settings cannot undo each other. Saving the app leaves the file alone, so a re-import keeps them. Deleting the folder deletes them, under the same lock. A missing or damaged file reads as no grants, and the next save replaces it. Unknown fields are ignored on read and dropped on the next write, so an older version loses what a newer one added (issue 24). A field added later must default to the safe answer when it is missing, so a lost field asks again and never grants more. A save for an app with no folder does nothing, so a call that ends after its app was deleted cannot bring the folder back.
- An app's saved data (`localStorage`, IndexedDB, Cache Storage) is in WebView's own folder, `app_webview/`, keyed by the app's origin.
- `allowBackup="true"`, with `data_extraction_rules.xml` wired in the manifest. It is still empty, so everything is backed up except the no-backup and cache folders. That includes the app folders and `app_webview/`, so apps keep their saved data through a restore (checked once on the emulator). Put anything sensitive or device-specific, such as tokens or device IDs, in the no-backup folder, or add excludes first.
