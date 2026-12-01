# Plan: LLM library

Status: Phase 2 awaiting review (accepted 2026-12-01)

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

- [ ] Build `Llm` in one place in `:app` and pass it in. Add the gear and the Settings and Provider destinations. Test first: ViewModel tests with fakes, Robolectric for each screen state, and a device test that the gear opens Settings and Back returns.
- [ ] Provider form. Claude and OpenRouter fill in the base URL. Invalid input says why. Delete asks first. Test first: ViewModel tests, then Robolectric.
- [ ] Manual check on the emulator, because it needs a real backup: back up and restore the debug build with `bmgr`, cloud and device transfer. Providers come back and say "Key needed". If the emulator cannot do device transfer, say so.

### Phase 4: Model screens

Goal: add, edit, and delete models, and choose the default.
Needs from the human: a look at the screens on the phone.
Core rules: none.

- [ ] Model list and form. Effort choices follow the provider's type: Claude offers low to max, the others also none and minimal. Test first: JVM tests for the choices, ViewModel tests, then Robolectric.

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
13. Open, for the human: one AES key for all providers, or one for each? With one for each, saving a key always makes a fresh AES key for that provider only, so a Keystore failure cannot lose another provider's key or block saving it. It changes the spec's "each app has its own AES key". See the known limits in Handoff.

## Progress log

- 2026-11-30: round 1 answered. Draft written.
- 2026-11-30: checked Responses against Chat Completions. Question 10 added, then decided: no OpenAI type.
- 2026-11-30: mind meld confirmed. Questions 1 to 5 decided as suggested. Phases written.
- 2026-12-01: plan accepted, including the rules added while writing the phases. Spec written.
- 2026-12-01: Phase 1 built. Questions 11 and 12 decided at the start.
- 2026-12-01: Phase 1 approved.
- 2026-12-01: Phase 2 built. A key is saved by provider ID, and the host comes from the saved provider, so a caller cannot tie a key to another host.

## Handoff

Phases 1 and 2 are built: `:llm` stores providers and models (`Llm(context).settings`) and keys (`Llm(context).keys`). `:app` does not use it yet. No provider has been called.

For Phase 3:

- Save the provider first, then its key. `keys.save` rejects a provider that is not saved, and saving a new provider or a new host deletes any key under its ID.
- If saving a new host fails, its key is already gone. The form should check `keys.has` again after a failed save.
- `keys.has` is false for a Keystore failure that passes, too. The key is not deleted, and is back on the next check.
- `keys.has` is a one-time check, not a `Flow`. Check again after saving a key or changing a provider.
- `keys.save` and `keys.delete` throw `IOException` if they fail, as settings changes do. Keystore failures in `keys.save` are included. `keys.has` throws it only if a bad settings file cannot be set aside.
- `SettingsSnapshot.startedOver` is for Settings to say that the file could not be read. It stays true across restarts until something is saved. Keys of the providers in that file stay on disk, encrypted and unused.
- Two models may have the same name. The spec does not forbid it.
- IDs are made by the caller, with `ProviderId.random()` and `SavedModelId.random()`.

For Phase 5: no test yet checks that nothing is logged. The shared HTTP code reads a key with `KeyVault.read(id, host)`. Read it and the provider together, inside `FileLlmSettings.withProvider`. A key is saved as typed, so it may hold spaces or a line break at its ends. Check what OkHttp does with a bad header value: its error must not quote the key.

Not tested: the Keystore error flags that keep the AES key (`meansKeyIsBroken`). A Robolectric test could make Android's `KeyStoreException` by reflection, but `:llm` does not use Robolectric. The one retry before a new AES key is tested.

Known limits of one AES key for all providers, found by the second review: a failure Android does not flag, if it lasts across both tries, or a wrong "no such key", still replaces a good AES key and loses every saved key. A broken key that Android always reports as a system error blocks saving until the app's data is cleared.

- Emulator and `:llm:connectedDebugAndroidTest` work. The `:llm` device tests run in their own test app, so they do not touch Any's data or its Keystore key.
- The agent never handles a real key. Tests use made-up ones. The human types real keys on the phone.
- Doc facts in Findings were read through a fetch tool, some only in part. Phases 5 and 7 start by reading them again.

First step of Phase 3: build `Llm` in one place in `:app` and pass it in.
