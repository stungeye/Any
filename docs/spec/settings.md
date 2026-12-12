# Spec: Settings

## Purpose

- As the user, I want to add my providers, keys, and models on the phone and pick a default, so that Any calls the LLMs I choose.
- As the user, I want to test a saved model, so that I know its key and model ID work before anything relies on it.
- As the user, I want to set my shared repo and its token, so that Sync knows where my apps are. *(planned)*

These are Any's screens on top of the LLM library. The rules for providers, models, keys, and calls are in `llm.md`, and for the shared repo in `sync.md`.

## Behaviour

Settings:

- A gear in the main top bar opens Settings, which lists providers. Each has an add/edit screen.
- Settings also lists saved models, below providers, once there is a provider. Each row shows the model's name, its provider, and its effort, and has an add/edit screen. A radio button on each row makes that model the default at once.
- With no providers, Settings says "Add a provider to start". A provider with no key says "Key needed".

Provider form:

- One Save saves the provider, then any typed key, and closes the form. An empty key field keeps the saved key. Spaces and line breaks at the ends of the name, URL, and key are trimmed.
- A key with a space or line break inside it is not saved. The form says: "The key has a space or line break in it. Paste it again."
- Picking a type fills in its base URL, unless the user typed one: Claude `https://api.anthropic.com/v1`, OpenRouter `https://openrouter.ai/api/v1`, OpenAI `https://api.openai.com/v1`, Gemini `https://generativelanguage.googleapis.com/v1`.
- The key shows as dots, on screen and to accessibility services, with no way to show it. Deleting a key asks first. Back leaves the form without asking, and unsaved changes are lost.
- A saved key is never shown again. The screen says "Key saved". No fingerprint prompt.
- A key being typed is not kept in the screen's saved state, so it is lost if Android kills the app. Nothing else typed on the form is kept either. Rotation keeps it all.

Model form:

- Save saves the model and closes the form. The ends of the name and model ID are trimmed. Deleting a model asks first. Back leaves without asking.
- A saved model whose effort its provider's type lacks, such as from a hand-edited file, opens with model default selected. Save stores that. Calls send the saved effort until then.
- Test, on a saved model's screen, sends a fixed short prompt and streams the reply, with a Stop button. It is off while there are unsaved changes, and says so. To test a new model, save it and open it again.
- When the reply ends, Test says how: done, with the token counts if the provider sent them, stopped, the provider's filter, or the error in plain words. A failed Test also shows the provider's message, if it sent one.
- Test survives rotation and stops when the user leaves the screen.

Shared repo form:

- A Shared repo row in Settings shows the folder URL, or "Not set", and whether a token is saved. It opens the form. *(planned)*
- The form takes a GitHub folder URL, in the same form as Import, and a token. A URL that is not a GitHub folder is not saved, and the form says so. *(planned)*
- The token field follows every rule of the provider form's key field: dots only, never shown again, an empty field keeps the saved one, and not kept in saved state. *(planned)*
- Removing the shared repo asks first, then deletes the URL and the token. The token can also be deleted alone. Apps already installed stay. *(planned)*
- The URL is backed up. The token is not, so it is asked for again on a new phone. *(planned)*

## Decisions

- 2026-12-01: nothing typed on the provider form survives Android killing the app, so a URL with a secret pasted into it never reaches saved state.
- 2026-12-02: Compose's password field gives accessibility services the typed key, where a classic Android password field gives dots. The key field overrides what they get with one dot per character.
