# Spec: LLM

## Purpose

- As the user, I want to save the models I use under names I choose, so that I can pick one by name wherever Any needs an LLM.
- As Any's generator and bridge, I want one way to call any saved model, so that providers can change without changing me.
- As a developer, I want this in a library of its own, so that I can reuse it in another Android app.

## Behaviour

Providers and models:

- A provider has a name, a type (OpenAI-compatible, OpenRouter, Claude, OpenAI, or Gemini), a base URL, and a key. There can be any number, and more than one of a type. OpenAI-compatible is for other providers.
- A base URL is HTTPS and includes its version path. One with a user name, query, or fragment is rejected, because it could hold a secret and the settings file is plain text. One a call could not use, such as one with port 0, is rejected too.
- A saved model has a provider, the provider's model ID (typed by hand), a name, an effort, and a token limit (16,000 unless changed, always sent). Its provider cannot change once saved.
- A provider's type cannot change once saved. The library rejects a change to a provider's type or a model's provider, not only the screens.
- Effort choices follow the provider's type: Claude offers model default, then low to max. OpenAI-compatible, OpenRouter, and OpenAI also offer none and minimal. A model with an effort its provider's type lacks is not saved.
- Gemini offers model default, then minimal to xhigh.
- The same model can be saved more than once, for example with different efforts.
- The first saved model becomes the default. Deleting the default leaves none until the user picks one.
- Renaming a saved model breaks nothing that uses it.
- Deleting a provider asks first, then deletes its key and its models.
- Effort "model default" sends no effort setting. Any never swaps one level for another. If the provider rejects a level, the error says so. (OpenRouter itself swaps a level the model lacks for the nearest one.)
- A settings file that is damaged, or from another version, is set aside, not deleted. Settings start empty and say so.
- If the phone cannot read the settings file, nothing is set aside. The screen says the settings could not be loaded, and the next visit tries again.

Calls:

- A call names a saved model and streams text. Cancelling stops the request.
- Calls work with every provider type.
- A call ends in done or in one error type: no key, bad key, rate limit, offline, timeout, rejected request, ran out of tokens, other.
- A reply cut off by the token limit, even an empty one, is "ran out of tokens". Thinking can use up the limit.
- A call times out after 15 seconds without a connection, or 2 minutes with no data. There are no automatic retries and no fallback to another model.
- If a call fails partway, the text already streamed stays.
- Redirects are never followed.
- Calls to OpenAI and Gemini ask the provider not to store the request (`store: false`).

Keys:

- Each key is encrypted with an AES key of its own, held in Android Keystore, and is tied to its provider's host. The AES key is made when the key is saved, and deleted with it if Keystore allows. Apps that use the library do not share AES keys.
- A failure with one provider's key cannot lose another's. If replacing a key fails partway, that provider's old key may be lost.
- A saved key is never shown again. The screen says "Key saved". No fingerprint prompt.
- A key being typed is not kept in the screen's saved state, so it is lost if Android kills the app. Nothing else typed on the form is kept either. Rotation keeps it all.
- Changing a provider's host deletes its key. Changing only the path, the port, or upper and lower case does not.
- A key never appears in errors, logs, or `toString()`. Text from a provider is scrubbed of it, and a bad-key error shows none of the provider's text.
- A key that cannot be decrypted counts as no key. The app asks for it again ("Key needed") and does not crash.
- A key cannot be blank, and its provider must be saved first.

Screens:

- A gear in the main top bar opens Settings, which lists providers. Each has an add/edit screen.
- Settings also lists saved models, below providers, once there is a provider. Each row shows the model's name, its provider, and its effort, and has an add/edit screen. A radio button on each row makes that model the default at once.
- On the model form, Save saves the model and closes the form. The ends of the name and model ID are trimmed. Deleting a model asks first. Back leaves without asking.
- With no providers, Settings says "Add a provider to start". A provider with no key says "Key needed".
- On the provider form, one Save saves the provider, then any typed key, and closes the form. An empty key field keeps the saved key. Spaces and line breaks at the ends of the name, URL, and key are trimmed.
- Picking Claude or OpenRouter fills in its base URL (`https://api.anthropic.com/v1`, `https://openrouter.ai/api/v1`), unless the user typed one. A saved provider's type cannot change.
- Picking OpenAI fills in `https://api.openai.com/v1` by the same rule.
- Picking Gemini fills in `https://generativelanguage.googleapis.com/v1` by the same rule.
- The key shows as dots, on screen and to accessibility services, with no way to show it. Deleting a key asks first. Back leaves the form without asking, and unsaved changes are lost.
- Test, on a saved model's screen, sends a fixed short prompt and streams the reply, with a Stop button. It is off while there are unsaved changes, and says so. To test a new model, save it and open it again.
- When the reply ends, Test says how: done, with the token counts if the provider sent them, stopped, the provider's filter, or the error in plain words. A failed Test also shows the provider's message, if it sent one.
- Test survives rotation and stops when the user leaves the screen.

Backup:

- Providers and saved models are backed up and move to a new phone. Keys are not, in cloud backup or device transfer.
- This holds in any app that uses the library, whatever its backup rules say. *(planned)*

## Contracts

- The library is the Android module `:llm`, package `com.stungeye.llm`. It has no UI.
- Callers can save, replace, delete, and check for a key. Nothing public returns one.
- Callers see one client, whatever the provider. It never throws:

```kotlin
interface LlmClient { fun stream(request: LlmRequest): Flow<LlmEvent> }
// LlmRequest: saved model ID, system text, messages
// LlmEvent:   Text, then Done (stop reason, token counts if sent)
//             or Failed (error type, the provider's message with the key taken out)
```

## Decisions

- 2026-11-30: the user picks one saved model by name, which carries its effort, because effort levels differ by model.
- 2026-11-30: Claude uses its own API, because its OpenAI-style one ignores effort.
- 2026-12-02: OpenAI and Gemini get their own types, on OpenAI's Responses API and Gemini's Interactions API, both with `store: false`. One OpenAI-style type for them already differed by effort field, token field, and stored state. Providers saved as OpenAI-compatible are not moved; delete and add them again.
- 2026-12-02: "Tokens out" counts thinking for every type. Gemini sends thinking apart, so it is added.
- 2026-11-30: no temperature, because newer Claude models reject values below 1.
- 2026-11-30: keys are encrypted to protect copied or leaked files. Encryption does not protect them on a rooted phone or from hostile code inside the app's process.
- 2026-12-01: each provider has its own AES key, made fresh on every save. With one for all, a Keystore failure could lose every key, or block saving.
- 2026-12-01: a provider's type is fixed once saved, because effort levels differ by type and its models could be left with one the type lacks. To change it, delete the provider and add it again.
- 2026-12-01: nothing typed on the provider form survives Android killing the app, so a URL with a secret pasted into it never reaches saved state.
- 2026-12-01: a saved model's provider is fixed, like a provider's type, because effort levels differ by type.
- 2026-12-02: a key is tied to the host as OkHttp, which makes the calls, reads it. Hosts with an underscore are allowed. A saved provider whose base URL is an IPv6 address loses its key once, and asks for it again.
- 2026-12-02: Compose's password field gives accessibility services the typed key, where a classic Android password field gives dots. The key field overrides what they get with one dot per character.
