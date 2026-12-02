# Plan: LLM library

Status: COMPLETE 2026-12-02. Accepted 2026-12-01.

## Goal

Build roadmap step 1: an Android library, `:llm`, that sends text to LLM providers and streams the reply, with providers, models, and keys stored on the phone. It proves the part that the bridge and the generator will both use, and other Android apps can reuse it.

Done on the phone: from Settings, add providers and models, then tap Test on a model and watch its reply stream in. The last check is the human running Test with real Claude, OpenAI, and Gemini keys, each on its own type.

## Constraints

- One Android library module, `:llm`. Settings screens live in `:app`. The library has no UI.
- Callers see one interface, `LlmClient`. Behind it are four wire formats: Chat Completions (OpenRouter, and others like it), Claude Messages, OpenAI Responses, and Gemini Interactions. Each big provider gets its own format. OpenAI-compatible is for the rest. The set of formats is closed: no plugin system.
- Key handling lives only in the shared HTTP code. A format names the header the key goes in, but never holds the key.
- Outside `:llm`, code can save, replace, delete, and check for a key. Nothing public returns one.
- Not in this plan: chat screen, tool calls, images, prompt caching, model list from the provider, automatic fallback or retry, local servers or plain HTTP, per-app model choice, one-off effort override, publishing the library.

## Spec changes

- `docs/spec/llm.md` is new. All its rules are marked *(planned)* until a phase builds them.
- `docs/spec/overview.md`: the two wording changes in question 1.
- `docs/technical-details.md` changes as the phases build: modules, libraries, and the backup note.
- Phases 8 and 9, in `docs/spec/llm.md`: the OpenAI and Gemini types, their effort choices and base URLs. The 2026-11-30 decision on OpenAI is rewritten (question 24).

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

- [x] Read the Gemini and OpenRouter docs for the token limit field, token counts, and error bodies. Put the answers in Findings.
- [x] Shared HTTP on OkHttp, and the Chat Completions format on top. It adds the key, follows no redirects, makes no retries (`retryOnConnectionFailure(false)`), and maps errors. Test first: one shared test class that runs against every format, covering text, done, each error type, cancel, cut-off reply, broken stream, and effort sent or left out. A separate test covers OpenRouter's effort field.
- [x] Key tests: with a server that echoes the key, no event, error, or `toString()` contains it. A redirect to a second server sends it nothing.
- [x] `INTERNET` permission in `:llm`, and the redirect test again on a device, on real networking.

Findings, 2026-12-01 (docs read through a fetch tool; no live call made):

- Gemini (`aistudio.google.com/docs/openai`): `Authorization: Bearer`, top-level `reasoning_effort`. The page names no token limit field, no `finish_reason` values, and no error body for this endpoint. One example sends `stream_options: {"include_usage": true}`. Its errors page covers another API: `{"error": {"code", "message"}}`, 401 for a bad key, 429 rate limit, 503 overloaded. The troubleshooting page says a leaked key gets 403.
- OpenRouter: `Authorization: Bearer`, `reasoning: {"effort": ...}`. `max_tokens` is deprecated but kept; `max_completion_tokens` shares its budget, and thinking counts against it. Thinking that uses it all gives `finish_reason: "length"` with no text. Usage (`prompt_tokens`, `completion_tokens`) always comes in the last chunk before `data: [DONE]`; `stream_options` has no effect. Comment lines like `: OPENROUTER PROCESSING` come at any time. Errors are `{"error": {"code", "message", "metadata"}}`, with 401 bad key, 402 no credits, 403 moderation or limits, 408 timeout, 429 rate limit, 502 and 503 provider down. An error mid-stream is a `data:` chunk with a top-level `error` and `finish_reason: "error"`, and the status stays 200. `finish_reason` is one of `stop`, `length`, `content_filter`, `tool_calls`, `error`.
- So the format sends `max_tokens`, the one field both accept, and always asks for usage. A status of 401 is a bad key. Other 4xx are rejected requests, with the provider's message, so 403 for a leaked key or moderation says why. Phase 6's live Test checks Gemini's token field and bad-key status.

Findings while building, 2026-12-01:

- Tidy first: no signal. The client is new code in new files. `FileLlmSettings` gained `withSnapshot` next to `withProvider`.
- Changed how: the key is trimmed when read, and a key with any character that is not visible ASCII is a bad key, never put in a header. OkHttp's error for a bad value in `x-api-key` (Phase 7) would quote it.
- `INTERNET`: OkHttp's Android build already declares it, so the device redirect test passed before `:llm` declared it, and could not go red. `:llm` declares it anyway. OkHttp also adds an `androidx.startup` initializer to the app's manifest.
- The client code came before some of its tests in this phase, so each guard was checked by breaking it: retries on, redirects on, no cancel, and no hold-back in the scrubber each fail a test. A first test for "no retries" (a dropped connection) still passed with retries on, so it was replaced: with retries on, OkHttp sends a call again after a 408, and that test now counts requests.
- Code review (subagent). Fixed test-first: OkHttp sends a call again after a 503 that asks to wait 0 seconds, even with retries off, so a network interceptor removes `Retry-After`. A settings file edited to plain HTTP would have sent the key in the clear; a provider with any problem now gets no call. `stream()` could throw if the settings file could not be set aside. Most of a key, held back at the end of a stream, was sent unmasked. Also: an event type carried over to the next event, Gemini-style list errors mid-stream lost their message, a later usage chunk could wipe a count, a cancel assertion proved nothing, and the device test left a Keystore key. Not fixed: a key holding `"` or `\` echoed inside JSON-in-a-string, an echoed key with its last characters cut off mid-reply, and bare CR line endings. Real keys and providers do not do these.

### Phase 6: Test button

Goal: Test streams a real reply on the phone.
Needs from the human: run Test on the phone with a real Gemini or OpenRouter key. The agent never handles a real key.
Core rules: none new.

- [x] Test and Stop on the model screen, with each error in plain words. Test first: ViewModel tests with a fake client (streaming, Stop, leaving cancels, each error), then Robolectric.

Findings, 2026-12-01:

- Tidy first: Test needs to know whether the form differs from the saved model, using the same mapping as Save (two places, one rule). `Form.toModel` now builds it, in its own commit.
- Changed how: rotation is covered by a device test with no network call. A provider with no key makes Test fail at once with "no key", and that result is still on screen after the activity is recreated. Streaming, Stop, and leaving are ViewModel tests with `FakeLlm.client`, which streams what a test sends it and counts open calls.
- The prompt is "Say hello in one short sentence.", with no system text. Editing the form during a Test is allowed: the call goes on, and Test stays off until the form matches the saved model again.
- The done line was "Done. 12 tokens in, 30 out." in question 23. Lint wants a number followed by a word to be a plural, so each number now ends its phrase instead.
- Error words live in `ui/model/TestSection.kt` as `llm_error_*` strings, ready to move when a second screen shows LLM errors.
- Not checked yet: a real reply. That is the human's run with a real key (below).

### Phase 7: Claude format

Goal: the same Test works with Claude, and in the release build.
Needs from the human: OK to send one made-up key to a provider from the emulator. Run Test on the phone with a real Claude key, at two efforts, and with Gemini if Phase 6 used OpenRouter.
Core rules: the Phase 5 key tests, run against this format too.

- [x] Read the Claude docs again for the version header, required fields, and stop reasons. Put the answers in Findings.
- [x] Claude Messages format. Test first: the shared class, plus tests that `ping` and unknown events are ignored and that an error mid-stream ends the call.
- [x] Manual check on the emulator, because R8 only runs on release builds: in the release APK, add a provider, a made-up key, and a model. Test says the key is bad. Add this to the smoke test, and update `README.md`.

Findings from the docs, 2026-12-02 (`platform.claude.com/docs`, read through a fetch tool, long pages only in part):

- The human OK'd sending one made-up key to `api.anthropic.com` from the emulator.
- Version: the latest is `anthropic-version: 2026-10-21`. It removes `temperature`, `top_p`, and `top_k` (a 400 on every model). Any sends none of them. The versioning page says the header is required. The format sends it.
- Headers: `x-api-key` holds the key, with no prefix. Personal and service account keys need `anthropic-workspace-id`; not supported (see Findings above).
- Body: `model`, `max_tokens`, `messages` (`role`, `content` as a string), top-level `system`, `stream: true`. The part of the page that marks required fields was not read; examples always send these three.
- Effort: `output_config.effort`, one of low, medium, high, xhigh, max. No beta header. It works with or without `thinking`, so Any sends no `thinking` field. Thinking counts against `max_tokens`.
- Stream: `message_start` (`message.usage.input_tokens`), `content_block_start`, `content_block_delta` (`delta.type` is `text_delta` with `delta.text`, or `thinking_delta`, `signature_delta`, `input_json_delta`), `content_block_stop`, `message_delta` (`delta.stop_reason`, `usage.output_tokens`, counts cumulative), `message_stop`. `ping` can come at any time. Unknown event types must be tolerated. An error mid-stream is `event: error` with `{"type":"error","error":{"type","message"}}`.
- Stop reasons: `end_turn`, `stop_sequence`, `max_tokens`, `model_context_window_exceeded` (the reply filled the context window), `refusal` (a safety stop, sent with status 200), `tool_use`, `pause_turn`.
- Errors: `{"type":"error","error":{"type","message"},"request_id"}`. 400 `invalid_request_error` (also a spend limit), 401 `authentication_error`, 402 `billing_error`, 403 `permission_error`, 404 `not_found_error`, 409 `conflict_error`, 413 `request_too_large`, 429 `rate_limit_error`, 500 `api_error`, 504 `timeout_error`, 529 `overloaded_error`.
- So: text comes only from `text_delta`, so thinking is never shown. `max_tokens` and `model_context_window_exceeded` are "ran out of tokens". `refusal` ends like a content filter. A stream error's type maps as its status would. The reply ends at `message_stop`; a stream that ends without it fails.

Findings while building, 2026-12-02:

- Tidy first: the Claude format needs the JSON helpers that were private to `ChatCompletions.kt`. Moved to `JsonReading.kt` in their own commit.
- Changed how: `WireFormat` gained `headers`, for `anthropic-version`. They are set before the key header, so none can replace it. `formatOf` now covers every type, so its null case is gone.
- The device redirect test now runs for both formats. It would have failed for Claude before this phase, because no request was made.
- Release build: R8 kept what the call needs. On the emulator, the release APK with a Claude provider, a made-up key, and `claude-haiku-5-5` at Low said "The provider did not accept the key." That was the one live call. A 401 does not prove `2026-10-21` is accepted, since the key may be checked first. The human's real-key run settles it.
- The smoke test has a step for this, and `README.md` names Claude.
- While driving the screens, `uiautomator dump` showed the typed key as the key field's text. Logged as issue 11, not fixed here.
- Code review (subagent): no key leak or wrong mapping found. Fixed test-first: an unknown event whose data was not JSON failed the reply; the reader now looks at the event type first. Not changed: Claude may reject an empty message or an empty list (a 400, so "rejected" with Claude's words). Test always sends one message with text, and no other caller exists yet. The JVM redirect test now points at a neutral path, as the device one does.

### Phase 8: OpenAI type

Goal: an OpenAI provider type on the Responses API, so `gpt-5-mini` replies. Fixes issue 12.
Needs from the human: run Test on the phone with a real OpenAI key on the new type, with `gpt-5-mini` and `gpt-4.1-mini`.
Core rules: the Phase 5 key tests, run against this format too.

- [x] Read OpenAI's Responses docs: streaming events, the token limit field, effort, `store`, stop and incomplete reasons, usage, and error bodies. Put the answers in Findings.
- [x] `ProviderType.OPENAI`, with its effort choices, and `https://api.openai.com/v1` filled in on the form. Test first.
- [x] OpenAI Responses format, always sending `store: false`. Test first: the shared class (add a fixture to `FormatFixture.kt`), plus tests that the request body has `store: false` and the token limit, and tests for this format's own events.
- [x] The device redirect test runs for this format too. The release build check and the smoke test cover the new type.

Findings from the docs, 2026-12-02 (`developers.openai.com/api/reference/resources/responses/methods/create` and `streaming-events`, and the guides `reasoning`, `streaming-responses`, and `error-codes`, read through a fetch tool, long pages in chunks; `platform.openai.com` now redirects there):

- The human OK'd one call with a made-up key to `api.openai.com` from the emulator's release build ("Yes, one call").
- Request: `POST {base}/responses`, `Authorization: Bearer`. Body: `model`, `instructions` (the system text), `input` as a list of `{role, content}` with `content` a string, for `user` and `assistant`, and `stream: true`.
- Token limit: `max_output_tokens`, at least 16. Thinking counts against it. Running out gives status `incomplete` with `incomplete_details.reason` `max_output_tokens`, maybe with no text. A saved limit below 16 is the provider's 400, shown as rejected with its words.
- Effort: `reasoning: {"effort": ...}`, one of none, minimal, low, medium, high, xhigh, max. Levels differ by model (for example, GPT-6 Astra rejects none). So the OpenAI type offers every effort, and a level a model lacks is the provider's 400.
- `store` defaults to true (kept at least 30 days). The format always sends `store: false`.
- Stream: each event's JSON has `type` and `sequence_number`. Text is `response.output_text.delta` with `delta`. Thinking comes as `response.reasoning_summary_text.*` and `response.reasoning_text.*`, never shown. A refusal comes as `response.refusal.delta` with `delta`. Many other event types exist (tools, audio, `response.compaction.compacting`), and more are added over time.
- End: one of `response.completed`, `response.incomplete`, or `response.failed`, each with the whole `response`: `status`, `incomplete_details.reason` (`max_output_tokens`, `max_messages`, `content_filter`, `steered`), `usage` (`input_tokens`, `output_tokens`, which includes `output_tokens_details.reasoning_tokens`), and `error` (`code`, `message`). Known codes include `server_error`, `rate_limit_exceeded`, and `invalid_prompt`. There is also a top-level `error` event with `code`, `message`, and `param` (read from a summary, not verbatim).
- Not found in the docs: whether events have an `event:` line, and whether the stream ends with `data: [DONE]`. The format reads the `type` inside the JSON, and treats `[DONE]` like the end of the stream.
- HTTP errors: the guide names `error.code`, `error.type`, and `error.param`, but shows no whole body. The format reads `{"error": {"message"}}`, as Chat Completions does. 401 is a bad key. 429 is a rate limit, and also no credits or a spend limit (`credit_balance_exhausted`, `insufficient_quota`); the provider's words say which. 403 is an unsupported country. 503 is overloaded.
- So: text comes from `response.output_text.delta` and `response.refusal.delta`, since a refusal is the model's reply. A reply with a refusal ends like a content filter. `max_output_tokens` is "ran out of tokens". `content_filter` ends like a content filter. A failed response or an `error` event fails, with `rate_limit_exceeded` as a rate limit and `invalid_prompt` as rejected. Other event types are ignored.

Findings while building, 2026-12-02:

- Tidy first: the new format would have been the third copy of an effort's wire name and of reading `{"error": {"message"}}`. Each moved to one place in its own commit (`Effort.wireName`, `errorObjectMessage`). The doc line for the second came in a `[docs]` commit after the code review.
- `ProviderType.OPENAI` is added after `CLAUDE`, so the form lists it last. It is stored by name, so nothing saved changes.
- The reader takes an event's kind from the `type` in its JSON, or from the `event:` line if the JSON has none. An `event:` line naming a type it does not read is skipped before parsing, so a new event whose data is not JSON does no harm (the Claude review's finding).
- The device redirect test ran for all three formats on the emulator and passed. In the full device run, `provider_canBeAddedWithAKey_givenNoKey_andDeleted` timed out once after Save; the class then passed alone, 11 of 11. Noted under issue 10.
- Release build: on the emulator, the release APK with an OpenAI provider, a made-up key, and `gpt-5-mini` at Low said "The provider did not accept the key." That was the one live call. The model form offered every effort. The smoke test has a step for this, and `README.md` names OpenAI.
- Code review (subagent): no key leak found; refusal text and every provider message go through the scrubber. Fixed test-first: an `error` event with its fields inside an `error` object, a shape the docs read do not show, lost its code and words; an end event with no `type` in its JSON was dropped. Not changed: `insufficient_quota` in a stream maps to "other", while a 429 status is a rate limit. The docs name it only as an HTTP error.
- The human's real-key run, 2026-12-02, release build on the phone, OpenAI type: `gpt-4.1-mini` replied "Hello!", tokens in 14, out 3. `gpt-5-mini` replied "Hello!", tokens in 13, out 96. Its output count includes thinking, which OpenAI counts there. Issue 12's last check is met.

### Phase 9: Gemini type

Goal: a Gemini provider type on Gemini's Interactions API.
Needs from the human: run Test on the phone with a real Gemini key on the new type, at two efforts, and with a small token limit.
Core rules: the Phase 5 key tests, run against this format too.

- [x] Read the Interactions docs again: which end status a reply cut off by the token limit or by safety gets, whether `v1` serves `interactions`, and anything that changed since the notes below. Put the answers in Findings.
- [x] `ProviderType.GEMINI`, with its effort choices (model default, then minimal to xhigh), and its base URL filled in on the form: `v1` if it serves Interactions, else `v1beta`. Test first.
- [x] Gemini Interactions format, always sending `store: false`. Test first: the shared class, plus tests that the request body has `store: false`, `generation_config.max_output_tokens`, and `thinking_level`, and tests for this format's own events and string error codes.
- [x] The device redirect test runs for this format too. The release build check and the smoke test cover the new type.

Notes from the docs, 2026-12-02 (`aistudio.google.com/docs/interactions-overview`, `streaming`, `api-errors`, and the create-interaction reference, read through a fetch tool, long pages partly as a summary):

- Status: Interactions is "the recommended interface for all new projects" since June 2026. `generateContent` is "considered legacy" but "remains fully supported". No shutdown date.
- Request: `POST {base}/interactions`, key in `x-goog-api-key`. The model is in the body. Top-level `system_instruction`, `input` as a list of `user_input` and `model_output` steps with text content, `stream: true`, `store`. `generation_config` holds `max_output_tokens` and `thinking_level` (minimal, low, medium, high, xhigh).
- Stored state: stored by default (55 days paid, 1 day free). `store: false` turns it off and rules out `previous_interaction_id`, which Any does not need.
- Stream: SSE. `interaction.created`, then `step.start`, `step.delta`, `step.stop` per step, then `interaction.completed` with `interaction.status` and `interaction.usage` (`total_input_tokens`, `total_output_tokens`), then `event: done` and `data: [DONE]`. Text is a `step.delta` with `delta.type` `text`. Thought steps and `thought_summary` deltas must not show as text.
- Status values (summary, not verbatim): `in_progress`, `requires_action`, `completed`, `failed`, `cancelled`, `incomplete`, `requires_continuation`.
- Errors: `{"error": {"code", "message"}}`, with string codes: `authentication` 401, `permission_denied` 403, `rate_limit_exceeded`, `quota_exceeded`, and `too_many_requests` 429, `invalid_request` 400, `model_not_found` 404, `payment_required` 402, `api_error` 500, `service_unavailable` 503, `deadline_exceeded` 504. Mid-stream: `event: error` with the same object, for example code `gateway_timeout`.

Findings from the docs, 2026-12-02 (`aistudio.google.com/docs/interactions-overview`, `streaming`, `api-errors`, `thinking`, `safety-settings`, `troubleshooting`, and the create-interaction reference for `v1beta` and `v1`, read through a fetch tool, long pages in part):

- The human OK'd one call with a made-up key to `generativelanguage.googleapis.com` from the emulator's release build ("Yes, one call").
- `v1` serves it: the stable reference shows `POST https://generativelanguage.googleapis.com/v1/interactions`, with the same request fields Any sends. So the form fills in `https://generativelanguage.googleapis.com/v1`. `v1` lists fewer models: no preview or `-latest` IDs. A user who wants those can type the `v1beta` URL.
- Input: steps `{"type": "user_input" | "model_output", "content": [{"type": "text", "text"}]}`. A step's content is a list, never a string. No `role` field.
- Effort: `generation_config.thinking_level`, one of minimal, low, medium, high, xhigh. No none or max. Levels differ by model (Gemini 4 models lack minimal), so a level a model lacks is the provider's 400.
- Stream: each event has an `event:` line and `event_type` in its JSON. Text is `step.delta` with `delta.type` `text` and `delta.text`. Thinking comes in `thought` steps, as `thought_signature` and `thought_summary` deltas, never shown. `interaction.status_update` may come between steps. The stream ends `event: done`, `data: [DONE]`.
- End: `interaction.completed` holds `interaction.status` and `interaction.usage`. `incomplete` means "contains incomplete results (e.g. hitting max_tokens)". No reason field was found, so `incomplete` is "ran out of tokens". Usage: `total_input_tokens`, `total_output_tokens`, and `total_thought_tokens`, which output leaves out. The human chose: "Tokens out" is output plus thinking, as Claude and OpenAI count it.
- Safety: a block is an HTTP 400 with code `safety` (and `jailbreak`, `prohibited_content`, `blocklist` for input) and no content. "When streaming, the error arrives as an `error` event." The errors page also lists `recitation`, `spii`, `content_blocked`, and others as "generation blocked" codes.
- Errors: `{"error": {"code", "message"}}` in a body, and the same in an `error` event, which may carry `event_type` and no `event:` line. Codes and statuses as in the notes above, plus `failed_precondition` and `parameter_unknown` 400, `not_found` 404, `already_exists` and `aborted` 409, `out_of_range` 416, `cancelled` 499, `unimplemented` 501. Unknown codes are "the snake_case version of the HTTP status".
- So: a blocked code in the stream ends like a content filter, as Claude's refusal does. Any other stream error maps as its status would. A `failed` status fails with the first of `interaction.errors`. A stream that ends before `interaction.completed` fails.
- Not sent: the `Api-Revision: 2026-05-20` header seen in some examples, since no page explains it, and temperature, which Gemini 4 ignores.

Findings while building, 2026-12-02:

- No tidy first: the change-cost check found no signal. The format reuses `errorOfStatus`, `wireName`, and the JSON helpers.
- `ProviderType.GEMINI` is added last, so the form lists it last. On the model form it offers model default, then Minimal to Extra high.
- The reader takes an event's kind from `event_type` in its JSON, or from the `event:` line. As for OpenAI, an `event:` line naming a type it does not read is skipped before parsing. The `done` event is not read: it comes after the end.
- The device redirect test ran for all four formats on the emulator and passed. The full device run passed, 48 of 48.
- Release build: on the emulator, the release APK with a Gemini provider, a made-up key, and `gemini-3.8-flash` at Low said "The provider rejected the request. The provider says: API key not valid. Please pass a valid API key." That was the one live call. So Gemini answers a bad key with status 400, not the 401 `authentication` its docs list.
- Changed how: `WireFormat` gained `errorOf(status, body)`, which maps a status alone unless a format overrides it. Gemini's reads a 400 whose message starts "API key not valid", or whose details give `API_KEY_INVALID`, as a bad key. Fixed test-first. Not run again in the release build, since the human OK'd one call; the JVM test sends the words Gemini sent. The human's real-key run, or the next smoke test, shows it on a device.
- Code review (subagent): no key leak found. Fixed test-first besides the bad key: the snake_case codes Gemini uses for statuses not in its table (`unauthorized`, `request_timeout`, `cancelled`, and others) now map as their status would; thinking is counted when output is left out of usage; an `error` event with its fields at the top is read, as for OpenAI. Not changed: a prompt blocked as an HTTP 400 with code `safety` shows as rejected with Google's words, not as the provider's filter, since the client maps HTTP errors to errors, and the words say why. A comment in `ChatCompletions.kt` that names Gemini and OpenAI is logged as issue 13.
- The human's real-key run, 2026-12-02, release build on the phone, Gemini type, free tier. `gemini-3.8-flash` and `gemini-3.6-flash` said Google's "experiencing high demand ... try again later" words. `gemini-2.5-flash` said the model is no longer available. `gemini-3.5-flash-lite` replied: at model default "Hello, how can I help you today?", tokens in 8, out 9; at Low "Hello there!", in 8, out 3; at High "Hello there!", in 8, out 168 (thinking included); at High with a token limit of 20, "The reply used up the token limit." The provider used the filled-in `v1` URL. With a wrong key, Test said "The provider did not accept the key.", so the bad-key fix works on a device. On the `v1beta` URL, `gemini-3.5-flash-lite` at model default also replied, tokens in 8, out 9.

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
21. Decided 2026-12-01: Save still closes the model form. Test shows only on a saved model, and is off while there are unsaved changes. To test a new model, save it and open it again.
22. Decided 2026-12-01: a failed Test shows plain words for its error type, then the provider's message when there is one (scrubbed of the key, and never sent for a bad key).
23. Decided 2026-12-01: a finished Test shows a line after the reply, with the token counts the provider sent, for example "Done. Tokens in: 12. Tokens out: 30."
24. Decided 2026-12-02, replacing 10: OpenAI and Gemini each get their own type and format. OpenAI uses Responses and always sends `store: false`. Gemini uses its native API. Why: one "compatible" type for the big providers already differs by effort field, token field, and stored state, and Gemini's OpenAI-style docs name no token field, finish reasons, or error body. OpenAI-compatible stays for other providers and, in a later plan, local models. OpenAI comes first, because `gpt-5-mini` fails today.
25. Decided 2026-12-02: no migration. Providers saved as OpenAI-compatible keep working. The human deletes them and adds them again on the new types.
26. Decided 2026-12-02: OpenAI-compatible keeps sending `max_tokens`, which local servers take. Issue 12 is fixed by the OpenAI type.
27. Decided 2026-12-02: picking OpenAI or Gemini fills in its base URL, as Claude and OpenRouter do.
28. Decided 2026-12-02: Gemini uses the Interactions API, always with `store: false`, as with OpenAI. Google recommends it for new projects and calls `generateContent` legacy. It also keeps the model out of the path, so `WireFormat.path` stays fixed.
29. Decided 2026-12-02: for Gemini, "Tokens out" is output plus thinking, as Claude and OpenAI count it. Gemini sends the two apart.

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
- 2026-12-01: Phase 5 built.
- 2026-12-01: Phase 5 approved.
- 2026-12-01: Phase 6 started. Questions 21 to 23 decided at the start.
- 2026-12-01: Phase 6 built.
- 2026-12-01: Phase 6 approved.
- 2026-12-02: Phase 7 built. The human OK'd one made-up key sent to Claude from the emulator. Issue 11 logged.
- 2026-12-02: the human ran Test with a real OpenAI key, as OpenAI-compatible at `https://api.openai.com/v1`. `gpt-4.1-mini` replied ("Hello!", tokens in 14, out 2). `gpt-5-mini` was rejected for `max_tokens`: logged as issue 12.
- 2026-12-02: Phase 7 approved. The human chose to fix issue 12 next, with a mend brief in a fresh session, before the plan is finished.
- 2026-12-02: instead of the issue 12 brief, the human chose own types for OpenAI and Gemini. Phases 8 and 9 drafted. Questions 24 to 27 decided. Gemini's OpenAI-style docs, read today, name neither `max_tokens` nor `max_completion_tokens`.
- 2026-12-02: the human pointed to Gemini's Interactions API. Docs read, Phase 9 rewritten on it, question 28 added.
- 2026-12-02: Phases 8 and 9 accepted, with question 28. Spec written.
- 2026-12-02: Phase 8 built. The human OK'd one made-up key sent to OpenAI from the emulator. Issue 12 fixed and archived.
- 2026-12-02: the human ran Test on the phone with a real OpenAI key on the new type. `gpt-4.1-mini` and `gpt-5-mini` both replied.
- 2026-12-02: Phase 8 approved.
- 2026-12-02: Phase 9 built. The human OK'd one made-up key sent to Gemini from the emulator, and decided question 29. The call showed Gemini answers a bad key with status 400; fixed. Issue 13 logged.
- 2026-12-02: the human ran Test on the phone with a real Gemini key. `gemini-3.5-flash-lite` replied at model default, Low, and High, and ran out of tokens at a limit of 20. Busier models were overloaded on the free tier. A wrong key said the provider did not accept it.
- 2026-12-02: Phase 9 approved. The human accepted the whole plan as done. Plan archived.

## Handoff

The plan is complete. All nine phases are built and approved. Real-key runs are recorded for OpenAI and Gemini. None is recorded for Claude, which the goal names; the human accepted the plan as done. Open issues from this plan: 8, 10, 11, 13 (`docs/issues-and-fixes.md`).

The notes below are kept as they were at the end of Phase 9.

Phases 1 to 9 are built. Phase 9 (Gemini type on Interactions) awaits the human's review. It is the last phase: once approved and the real-key runs are in, finish the plan as `docs/feature-forge.md` step 7 says.

The human's real-key runs, to record under each phase's Findings:

- Claude (Phase 7), at two efforts (for example Low and High): a reply streams, then "Done. Tokens in: N. Tokens out: N." This also confirms `anthropic-version: 2026-10-21`; if Claude rejects the version, Test says the request was rejected, with Claude's words.
- Gemini (Phase 9): done 2026-12-02, recorded under Phase 9.

Gotchas:

- `ProviderType` is stored by name in the settings file. Adding entries is safe. Renaming one is not.
- Gemini answers a bad key with status 400, not 401. `GeminiInteractions.errorOf` reads it from the body.
- `v1` lists no preview or `-latest` models. For those, type the `v1beta` URL.

What is there now:

- `AnyApplication` builds the one `Llm`. `MainActivity` passes `llm.settings`, `llm.keys`, and `llm.client` to `MainNavigation`, which gives them to each ViewModel's constructor.
- `HttpLlmClient` reads the model, provider, and key in one snapshot, builds the request from the provider type's `WireFormat` (`formatOf`), and streams on the IO dispatcher. An HTTP error maps through `WireFormat.errorOf`. `ChatCompletions` serves OpenAI-compatible and OpenRouter. `ClaudeMessages` serves Claude. `OpenAiResponses` serves OpenAI. `GeminiInteractions` serves Gemini.
- Tests in `:llm`: `LlmClientFormatTest` and `KeyLeakTest` run once per fixture in `FormatFixture.kt` (all four formats). `ChatCompletionsTest`, `ClaudeMessagesTest`, `OpenAiResponsesTest`, and `GeminiInteractionsTest` cover each format's own rules. `HttpLlmClientTest` (device) runs the redirect test for all four.
- Open issues from this plan: 8, 10, 11, 13 (`docs/issues-and-fixes.md`).
- The agent never handles a real key. Tests use made-up ones.
