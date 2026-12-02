# Plan: LLM library

Status: ACCEPTED 2026-12-01. Phase 5 is next.

## Goal

Build roadmap step 1: an Android library, `:llm`, that sends text to LLM providers and streams the reply, with providers, models, and keys stored on the phone. It proves the part that the bridge and the generator will both use, and other Android apps can reuse it.

Done on the phone: from Settings, add providers and models, then tap Test on a model and watch its reply stream in. The last check is the human running Test with real Claude and Gemini keys.

## Constraints

- One Android library module, `:llm`. Settings screens live in `:app`. The library has no UI.
- Callers see one interface, `LlmClient`. Behind it are two wire formats: Chat Completions (Gemini, OpenRouter, and others like them) and Claude Messages. The set of formats is closed: no plugin system.
- Key handling lives only in the shared HTTP code. A format names the header the key goes in, but never holds the key.
- Outside `:llm`, code can save, replace, delete, and check for a key. Nothing public returns one.
- Not in this plan: chat screen, tool calls, images, Responses API, native Gemini format, prompt caching, model list from the provider, automatic fallback or retry, local servers or plain HTTP, per-app model choice, one-off effort override, publishing the library.

## Spec changes

- `docs/spec/llm.md` is new. All its rules are marked *(planned)* until a phase builds them.
- `docs/spec/overview.md`: the two wording changes in question 1.
- `docs/technical-details.md` changes as the phases build: modules, libraries, and the backup note.

## Core rules touched

- *Keys and tokens are stored encrypted and never committed to a repo.* Built here for provider keys. Device tests on a real Keystore: the stored file does not contain the key, and it sits in the no-backup folder. Tests use made-up keys only. The rule stays *(planned)* for repo tokens (Sync).
- *Generated apps never see API keys.* Groundwork only, and it stays *(planned)* until the Bridge. Tests here: no event, error, or `toString()` contains the key, even when the provider echoes it, and no redirect carries it to another host.

## Findings

From the providers' and Android's docs, read 2026-11-30. No live call has been made.

- **Effort field:** OpenAI and Gemini take `reasoning_effort`. OpenRouter takes `reasoning.effort`. Claude takes `output_config.effort`. Levels differ by model. Read 2026-12-01: Claude takes low, medium, high, xhigh, max. OpenRouter adds none and minimal. Gemini takes none (2.5 models only), minimal, low, medium, high, and xhigh (some models), not max. The Gemini docs moved to `aistudio.google.com/docs/openai`.
- **OpenAI direct:** Chat Completions "remains supported", but Responses is recommended for new projects. From GPT-5.4, Chat Completions has no tool calls unless effort is `none`, and GPT-6 Astra and GPT-6.1 Sol need Responses for tool calls. OpenAI stores Responses by default, and Chat Completions for new accounts. `store: false` turns that off.
- **Responses elsewhere:** Gemini's and Claude's OpenAI-style docs do not list it. OpenRouter has one, with no stored state. So Chat Completions stays for Gemini and OpenRouter either way.
- **Claude, OpenAI-style:** ignores `reasoning_effort` and has no prompt caching. Anthropic calls it not "production-ready" for most uses. So Claude gets its own format.
- **Claude, native:** `max_tokens` looks required. Examples send `x-api-key` and `anthropic-version: 2026-10-21`. Streams include `ping` events, unknown events must be tolerated, and errors can arrive mid-stream. Check the version, headers, and stop reasons again before building.
- **Token limit:** OpenAI deprecates `max_tokens` in favour of `max_completion_tokens`. Not checked for Gemini and OpenRouter.
- **Claude keys:** personal and service account keys also need a workspace header. Not supported here. Use a key that does not need it.
- **Temperature:** newer Claude models reject values below 1.
- **Backup:** if a mode has no rules, everything is copied except the no-backup and cache folders. So keys in the no-backup folder need no excludes. `bmgr` can test both modes.
- **Encryption:** Jetpack's `EncryptedSharedPreferences` is deprecated. Keystore encryption protects copied or leaked files (including a future WebView file bug), not a rooted phone or hostile code inside the app's process.
- **Local network:** at targetSdk 37, reaching a LAN server needs the `ACCESS_LOCAL_NETWORK` permission.

## Starting point

- Before Phase 1: one module, `:app`, with one screen. No storage, HTTP, ViewModels, or `INTERNET` permission.
- `Navigation.kt` has one entry (`Main`). `MainScreen` has a top bar with no actions. Nothing is passed in from `MainActivity`.
- Tests: `MainScreenTest` and `LaunchThemeTest` (JVM), `MainActivityTest` and `DebugBuildTest` (device).
- `standardCheck` and Spotless already cover any new Android module. `:llm` needs its own lint settings.
- Latest stable on Maven, 2026-11-30: OkHttp 5.5.1, kotlinx-serialization-json 1.13.0, kotlinx-coroutines-test 1.11.0, AndroidX lifecycle 2.11.1.

The shape to build (names may change):

```kotlin
interface LlmClient { fun stream(request: LlmRequest): Flow<LlmEvent> }
// LlmRequest: saved model ID, system text, messages
// LlmEvent:   Text, then Done (stop reason, token counts) or Failed (error type)

interface LlmSettings // providers, models, default: observe, save, delete, choose default
interface ApiKeys     // save, delete, has. Reading a key is internal to :llm.

class Llm(context: Context) // the one way in: settings, keys, client
```

## Phases

### Phase 1: Module and saved settings

Goal: `:llm` exists and stores providers and models.
Needs from the human: OK to add, as phases need them, OkHttp (with `mockwebserver3` and `okhttp-tls` for tests), kotlinx-serialization-json, kotlinx-coroutines (with its test library), and AndroidX lifecycle (with `lifecycle-viewmodel-navigation3`).
Core rules: none.

- [x] Add `:llm`: Android library, package `com.stungeye.llm`, explicit API mode, lint as in `:app`. Check: `standardCheck` runs its tests and lint.
- [x] Provider and model types, and what may be saved: an HTTPS URL with no user name, query, or fragment, no empty fields, a token limit above 0. Test first: a JVM test for each rejected input.
- [x] Settings in one JSON file with a version number, in `filesDir/llm/`, written so a crash cannot leave half a file. Test first (JVM, temp folder): save and reload, renaming keeps the ID, deleting a provider deletes its models, both default rules, an unreadable file is set aside.

### Phase 2: Encrypted keys

Goal: a key can be saved, replaced, and deleted, and read only inside `:llm`.
Needs from the human: none.
Core rules: *Keys are stored encrypted*: device tests that the stored file does not contain the key and sits in the no-backup folder.

- [x] `ApiKeys`: AES-256-GCM with a Keystore key, one entry per provider, tied to the provider's ID and host. Test first (device): the two core rule tests, round trip, another host cannot decrypt, and a corrupt file or lost Keystore key counts as no key.
- [x] Saving a provider with a new host, or deleting it, deletes its key first. Test first: JVM tests with a fake key store.
- [x] Test (JVM): the methods of `ApiKeys` are exactly save, delete, and has.

### Phase 3: Provider screens

Goal: add, edit, and delete providers and their keys.
Needs from the human: a look at the screens on the phone.
Core rules: *Keys are stored encrypted*: a Robolectric test with `StateRestorationTester` that a typed key is not in saved state.

- [x] Build `Llm` in one place in `:app` and pass it in. Add the gear and the Settings and Provider destinations. Test first: ViewModel tests with fakes, Robolectric for each screen state, and a device test that the gear opens Settings and Back returns.
- [x] Provider form. Claude and OpenRouter fill in the base URL. Invalid input says why. Delete asks first. Test first: ViewModel tests, then Robolectric.
- [x] Manual check on the emulator, because it needs a real backup: back up and restore the debug build with `bmgr`, cloud and device transfer. Providers come back and say "Key needed". If the emulator cannot do device transfer, say so.

Findings, 2026-12-01:

- Backup: done on the emulator with the local transport, in cloud mode (`is_encrypted=true`) and device transfer mode (`is_device_transfer=true`). Both times `settings.json` came back, no key file did, and Settings said "Key needed" for each provider. The steps are in `docs/build-and-release.md`.
- Compose 1.13 deprecates masked fields that take a `String`. The key field is now `OutlinedSecureTextField`. A device rotation test found that its edits reach the ViewModel a moment late, so a key typed just before rotation was lost. It now reports each edit at once, and again through `snapshotFlow` for undo. Each half has a device test that fails without it.
- The phone's autofill services see the key field, as with any password field. Logged as issue 9. Decided 2026-12-01: no fix, so keys can be filled from a password manager (see `docs/no-fix-issues.md`).
- Tidy first: no signal. Nothing was tidied.
- Code review (subagent): no path leaks a typed or saved key, and the save order matches the `:llm` contracts. Fixed test-first: reopening a form during its fade-out reused the closed form's ViewModel; Back in the same frame as Save could cancel the key save; Settings showed its old list for a moment on return; two quick taps could open two forms; after Android killed the app, a retry could add a second copy of a provider; the test fake lost a key on a path-only change. Not reproduced: the reviewer's concern that fast typing drops characters in Name or Base URL. A Robolectric test with a paused clock and fast `adb` typing on the emulator both kept every character. The test stays.

### Phase 4: Model screens

Goal: add, edit, and delete models, and choose the default.
Needs from the human: a look at the screens on the phone.
Core rules: none.

- [x] Model list and form. Effort choices follow the provider's type: Claude offers low to max, the others also none and minimal. Test first: JVM tests for the choices, ViewModel tests, then Robolectric.

Findings, 2026-12-01:

- Tidy first: the model form needed the provider form's text field, radio list, and delete dialog, which were private to it (cohesion signal). Moved to `ui/common/FormParts.kt` in its own commit.
- Changed how: `saveModel` now also rejects an effort the provider's type lacks, with `ProviderType.effortChoices` in `:llm`. The form only offers those, so this keeps the library's data true to decision 14's reason without relying on the screen.
- `FakeLlm.saveProvider` replaced the whole snapshot, so it dropped models. Fixed along with its new model methods.
- A device test from Phase 3 (`addProvider_backArrow_…`) failed once in a full run, then passed 3 times alone and in the next full run. Logged as issue 10.

### Phase 5: Chat Completions client

Goal: `LlmClient` streams in the Gemini and OpenRouter styles, tested against a fake HTTPS server.
Needs from the human: none.
Core rules: groundwork for *Generated apps never see API keys*: the key tests below.

- [ ] Read the Gemini and OpenRouter docs for the token limit field, token counts, and error bodies. Put the answers in Findings.
- [ ] Shared HTTP on OkHttp, and the Chat Completions format on top. It adds the key, follows no redirects, makes no retries (`retryOnConnectionFailure(false)`), and maps errors. Test first: one shared test class that runs against every format, covering text, done, each error type, cancel, cut-off reply, broken stream, and effort sent or left out. A separate test covers OpenRouter's effort field.
- [ ] Key tests: with a server that echoes the key, no event, error, or `toString()` contains it. A redirect to a second server sends it nothing.
- [ ] `INTERNET` permission in `:llm`, and the redirect test again on a device, on real networking.

### Phase 6: Test button

Goal: Test streams a real reply on the phone.
Needs from the human: run Test on the phone with a real Gemini or OpenRouter key. The agent never handles a real key.
Core rules: none new.

- [ ] Test and Stop on the model screen, with each error in plain words. Test first: ViewModel tests with a fake client (streaming, Stop, leaving cancels, each error), then Robolectric.

### Phase 7: Claude format

Goal: the same Test works with Claude, and in the release build.
Needs from the human: OK to send one made-up key to a provider from the emulator. Run Test on the phone with a real Claude key, at two efforts, and with Gemini if Phase 6 used OpenRouter.
Core rules: the Phase 5 key tests, run against this format too.

- [ ] Read the Claude docs again for the version header, required fields, and stop reasons. Put the answers in Findings.
- [ ] Claude Messages format. Test first: the shared class, plus tests that `ping` and unknown events are ignored and that an error mid-stream ends the call.
- [ ] Manual check on the emulator, because R8 only runs on release builds: in the release APK, add a provider, a made-up key, and a model. Test says the key is bad. Add this to the smoke test, and update `README.md`.

## Open questions

1. Decided 2026-11-30: in `overview.md`, roadmap step 1 becomes "talk to LLM providers, with keys and settings stored on the phone". The core rule "Each app has its own model settings. An app may suggest settings, but the user's choice wins." becomes "Each app uses one saved model. An app may suggest one, but the user's choice wins." It is built with the Bridge.
2. Decided 2026-11-30: besides its effort, a saved model stores a token limit. Claude needs one. No temperature, because newer Claude models reject it.
3. Decided 2026-11-30: screens as in `docs/spec/llm.md`.
4. Decided 2026-11-30: Test and timeouts as in `docs/spec/llm.md`. Two minutes leaves room for long thinking.
5. Decided 2026-11-30: the library's package is `com.stungeye.llm`, not under `any`, because other apps will use it.
6. Decided 2026-11-30: one Android module, because every app that will use it is an Android app.
7. Decided 2026-11-30: the user picks one saved model by name, which carries provider, model, and effort. Effort levels differ by model, so a separate effort picker would have to change with each one.
8. Decided 2026-11-30: native Claude format in this plan, for effort. Two formats also prove the interface is not just OpenAI's API under another name.
9. Decided 2026-11-30: keep Keystore encryption, knowing its limits (see Findings).
10. Decided 2026-11-30: no OpenAI type in this plan, because the human does not use OpenAI directly. If that changes, it gets its own type on the Responses format and always sends `store: false`. Until then, OpenAI models are reached through OpenRouter. The generic type is named "OpenAI-compatible".
11. Decided 2026-12-01: the libraries listed in Phase 1 are OK, each added in the phase that needs it.
12. Decided 2026-12-01: a base URL with a user name, query, or fragment is rejected. It could hold a secret, and the settings file is plain text and backed up.
13. Decided 2026-12-01: each provider has its own AES key, made fresh on every save, so a Keystore failure cannot lose another provider's key or block saving it. The cost: if replacing a key fails partway, that provider's old key may be lost.

14. Decided 2026-12-01: a provider's type is fixed once saved. To change it, delete the provider and add it again.
15. Decided 2026-12-01: Back leaves the provider form without asking. Unsaved changes are lost.
16. Decided 2026-12-01: nothing typed on the form survives Android killing the app, not only the key.
17. Decided 2026-12-01: one Save saves the provider and its key, then closes the form. An empty key field keeps the saved key. Ends of the name, URL, and key are trimmed. The key shows as dots with no show button. Delete key asks first. Picking Claude or OpenRouter fills in the base URL, but never over a typed one. The screen says "Key saved. Changing the host deletes it."
18. Decided 2026-12-01: Settings has a Models section below Providers, shown once there is a provider. Each row shows the model's name, its provider, and its effort. One "Add model" button. The form picks the provider from the saved ones.
19. Decided 2026-12-01: each model row in Settings has a radio button. Tapping it makes that model the default at once. Tapping the rest of the row opens the form.
20. Decided 2026-12-01: a saved model's provider is fixed, like a provider's type. To move it, add it again.

## Progress log

- 2026-11-30: round 1 answered. Draft written.
- 2026-11-30: checked Responses against Chat Completions. Question 10 added, then decided: no OpenAI type.
- 2026-11-30: mind meld confirmed. Questions 1 to 5 decided as suggested. Phases written.
- 2026-12-01: plan accepted, including the rules added while writing the phases. Spec written.
- 2026-12-01: Phase 1 built. Questions 11 and 12 decided at the start.
- 2026-12-01: Phase 1 approved.
- 2026-12-01: Phase 2 built. A key is saved by provider ID, and the host comes from the saved provider, so a caller cannot tie a key to another host.
- 2026-12-01: second code review, of the fixes to the first. Question 13 decided and built: one AES key per provider. The retry and the Keystore error flags are gone.
- 2026-12-01: Phase 2 approved.
- 2026-12-01: Phase 3 built. Questions 14 to 17 decided at the start. Issue 9 logged. Code review findings fixed.
- 2026-12-01: Phase 3 approved.
- 2026-12-01: issue 9 decided: no fix. Autofill stays on for the key field.
- 2026-12-01: Phase 4 started. Questions 18 to 20 decided at the start.
- 2026-12-01: Phase 4 built. Issue 10 logged.
- 2026-12-01: Phase 4 approved.

## Handoff

Phases 1 to 4 are built and approved.

What is there now:

- `AnyApplication` builds the one `Llm`. `MainActivity` passes `llm.settings` and `llm.keys` to `MainNavigation`, which gives them to each ViewModel's constructor. Each nav entry has its own ViewModel store, cleared when the entry is popped.
- Destinations: `Main`, `Settings`, `EditProvider(id, isNew, visit)`, `EditModel(id, isNew, visit)`. A new provider or model gets its ID when the form opens, so the form keeps it if Android kills the app. `visit` makes each opening its own entry: an entry that is still fading out keeps its ViewModel, and reusing it closed the new form at once (TalkBack can tap during the fade). Screens leave with `backStack.remove(key)`, and open with `open(from, to)`, which only adds while `from` is on top, so double taps are safe.
- `SettingsViewModel` stops when Settings is hidden, forgets what it showed, and starts again at Loading when it shows. That is what checks the keys again after the form saves one. It lists models with their provider's name, and `chooseDefault` stores the default at once. A failed choice shows an error until the next try or visit.
- `ProviderViewModel` and `ModelViewModel` share a shape: a `Form` state with `isBusy`, Save that ends in `Done`, edits ignored and Back caught while busy, and a change that runs to the end if the user leaves. A new model's form offers every saved provider and picks the first. Picking a provider whose type lacks the effort resets it to model default. The token limit is kept as typed text, and anything that is not a whole number above 0 is a problem.
- Effort labels live in `ui/model/EffortLabel.kt`, used by Settings and the model form. `ProviderType.effortChoices` in `:llm` says which efforts each type offers.
- Test fakes: `app/src/test/.../testing/FakeLlm.kt` (settings and keys that fail or wait on demand, with `testProvider()` and `testModel()`) and `MainDispatcherRule.kt`.
- Device tests in `SettingsNavigationTest` add and delete a provider named "Made-up provider for device tests", and a model under it, in the debug build's real settings. They delete only that provider afterwards, which deletes its models.

For Phase 5: no test yet checks that nothing is logged. The shared HTTP code reads a key with `KeyVault.read(id, host)`. Read it and the provider together, inside `FileLlmSettings.withProvider`. The form trims a key's ends, but a key saved another way may hold spaces or a line break there. Check what OkHttp does with a bad header value: its error must not quote the key. Effort `MODEL_DEFAULT` sends no effort field.

For Phase 6: Test goes on the model form, off while there are unsaved changes. Save now closes the form, so it may need to stay open then.

- The agent never handles a real key. Tests use made-up ones. The human types real keys on the phone.
- Doc facts in Findings were read through a fetch tool, some only in part. Phases 5 and 7 start by reading them again.

First step of Phase 5: read the Gemini and OpenRouter docs for the token limit field, token counts, and error bodies.
