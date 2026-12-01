# Plan: LLM library

Status: DRAFT 2026-11-30.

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

`docs/spec/llm.md` is new. On acceptance these rules go there, marked *(planned)*.

Providers and models:

- A provider has a name, a type (OpenAI-compatible, OpenRouter, or Claude), a base URL, and a key. There can be any number, and more than one of a type.
- A base URL is HTTPS and includes its version path, because Gemini's does not end in `/v1`.
- A saved model has a provider, the provider's model ID (typed by hand), a name, and an effort. The same model can be saved more than once, for example with different efforts.
- One saved model is the default.
- Code refers to a saved model by an internal ID that never changes, so renaming it breaks nothing.
- Deleting a provider asks first, then deletes its key and its models.
- Effort "model default" sends no effort setting. Any never swaps one level for another. If the provider rejects a level, the error says so. (OpenRouter itself swaps a level the model lacks for the nearest one.)

Calls:

- A call names a saved model and streams text. Cancelling stops the request.
- A call ends in done (stop reason, and token counts if the provider sent them) or one error type: no key, bad key, rate limit, offline, timeout, rejected request, ran out of tokens, other.
- A reply cut off by the token limit, even an empty one, is "ran out of tokens". Thinking can use up the limit.
- Redirects are never followed.

Keys:

- Keys are encrypted with an AES key held in Android Keystore. Each app that uses the library has its own.
- A saved key is never shown again. The screen says "Key saved". No fingerprint prompt.
- Changing a provider's host deletes its key.
- A key never appears in errors, logs, or `toString()`. Text from a provider is scrubbed of it.
- A key that cannot be decrypted counts as no key. The app asks for it again and does not crash.

Backup:

- Providers and saved models are backed up and move to a new phone. Keys are not, in cloud backup or device transfer.
- The key file goes in the no-backup folder, so this holds in any app that uses the library, whatever its backup rules say.

`docs/spec/overview.md`: list `llm.md`, and see open question 1.

`docs/technical-details.md` changes as the phases build: modules, libraries, and the backup note.

## Core rules touched

- *Keys and tokens are stored encrypted and never committed to a repo.* Built here for provider keys. Device tests on a real Keystore: the stored file does not contain the key, and it sits in the no-backup folder. Tests use made-up keys only. The rule stays *(planned)* for repo tokens (Sync).
- *Generated apps never see API keys.* Groundwork only, and it stays *(planned)* until the Bridge. Tests here: no event, error, or `toString()` contains the key, even when the provider echoes it, and no redirect carries it to another host.

## Findings

From the providers' and Android's docs, read 2026-11-30. No live call has been made.

- **Effort field:** OpenAI and Gemini take `reasoning_effort`. OpenRouter takes `reasoning.effort`. Claude takes `output_config.effort`. Levels differ by model.
- **OpenAI direct:** Chat Completions "remains supported", but Responses is recommended for new projects. From GPT-5.4, Chat Completions has no tool calls unless effort is `none`, and GPT-6 Astra and GPT-6.1 Sol need Responses for tool calls. OpenAI stores Responses by default, and Chat Completions for new accounts. `store: false` turns that off.
- **Responses elsewhere:** Gemini's and Claude's OpenAI-style docs do not list it. OpenRouter has one, with no stored state. So Chat Completions stays for Gemini and OpenRouter either way.
- **Claude, OpenAI-style:** ignores `reasoning_effort` and has no prompt caching. Anthropic calls it not "production-ready" for most uses. So Claude gets its own format.
- **Claude, native:** `max_tokens` looks required. Examples send `x-api-key` and `anthropic-version: 2026-10-21`. Streams include `ping` events, unknown events must be tolerated, and errors can arrive mid-stream. Check the version, headers, and stop reasons again before building.
- **Token limit:** OpenAI deprecates `max_tokens` in favour of `max_completion_tokens`. Not checked for Gemini and OpenRouter.
- **Claude keys:** personal and service account keys also need a workspace header. Not supported here. Use a key that does not need it.
- **Temperature:** newer Claude models reject values below 1.
- **Backup:** if a mode has no rules, everything is copied except the no-backup and cache folders. So keys in the no-backup folder need no excludes. `bmgr` can test both modes on the emulator.
- **Encryption:** Jetpack's `EncryptedSharedPreferences` is deprecated. Keystore encryption protects copied or leaked files (including a future WebView file bug), not a rooted phone or hostile code inside the app's process.
- **Local network:** at targetSdk 37, reaching a LAN server needs the `ACCESS_LOCAL_NETWORK` permission.

## Open questions

1. Open: wording in `overview.md`. Suggested: roadmap step 1 becomes "talk to LLM providers, with keys and settings stored on the phone". The core rule "Each app has its own model settings. An app may suggest settings, but the user's choice wins." becomes "Each app uses one saved model. An app may suggest one, but the user's choice wins." It is built with the Bridge.
2. Open: what a saved model stores besides effort. Suggested: a token limit only, 16,000 unless changed, always sent. No temperature.
3. Open: screens. Suggested: a gear in the main top bar opens Settings, which lists providers and models. Each has an add/edit screen. Empty state: "Add a provider to start". A provider with no key shows "Key needed".
4. Open: how Test and timeouts behave. Suggested: a fixed short prompt, streamed into the model's screen, with a Stop button. It survives rotation and stops when you leave the screen. A call fails as timeout after 15 seconds without a connection, or 2 minutes with no data.
5. Open: the library's package. It is hard to change once other apps use it. Suggested: `com.stungeye.llm`, not under `any`.
6. Decided 2026-11-30: one Android module, because every app that will use it is an Android app.
7. Decided 2026-11-30: the user picks one saved model by name, which carries provider, model, and effort. Effort levels differ by model, so a separate effort picker would have to change with each one.
8. Decided 2026-11-30: native Claude format in this plan, for effort. Two formats also prove the interface is not just OpenAI's API under another name.
9. Decided 2026-11-30: keep Keystore encryption, knowing its limits (see Findings).
10. Decided 2026-11-30: no OpenAI type in this plan, because the human does not use OpenAI directly. If that changes, it gets its own type on the Responses format and always sends `store: false`. Until then, OpenAI models are reached through OpenRouter. The generic type is named "OpenAI-compatible".

## Progress log

- 2026-11-30: round 1 answered. Draft written.
- 2026-11-30: checked Responses against Chat Completions. Question 10 added, then decided: no OpenAI type.

## Handoff

Planning is after round 1 of the grilling in `docs/mind-meld.md`. Next step: get answers to open questions 1 to 5, update this draft, and ask for "mind meld confirmed". Then write Starting point and Phases, and ask for a review. On acceptance, write `docs/spec/llm.md` and commit both. Nothing is built.
