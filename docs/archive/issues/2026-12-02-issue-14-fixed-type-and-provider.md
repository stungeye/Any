## Issue 14: The library lets a provider's type or a model's provider change (Medium)

Status: FIXED 2026-12-02. Identified: 2026-12-02. Effort: Small.

- Files: `llm/src/main/kotlin/com/stungeye/llm/FileLlmSettings.kt`, `llm/src/main/kotlin/com/stungeye/llm/LlmSettings.kt`, `docs/spec/llm.md`
- The spec says a saved provider's type and a saved model's provider are fixed, so a model never has an effort its type lacks. Only the screens enforce this. `saveProvider` checks `problems()` and the host, not the type. `saveModel` checks the effort against the new provider, not that the provider is the same.
- To see it, in a JVM test: save provider `p1` as Claude, save model `m1` on it with effort Max, then save `p1` again as Gemini. All three succeed. `m1` is now a Gemini model with Max, which Gemini lacks, and each call sends `thinking_level: "max"`. Another app using `:llm` has no guard.
- Possible direction: `saveProvider` throws `IllegalArgumentException` if the saved provider has another type; `saveModel` does the same if the saved model has another provider. Say so in the `LlmSettings` docs.
- Acceptance: JVM tests in `FileLlmSettingsTest` that both changes are rejected and the settings stay as they were.

### Repair

- `saveProvider` throws `IllegalArgumentException` if the saved provider has another type, before it deletes a key for a new host. `saveModel` does the same if the saved model has another provider. Nothing is saved. The `LlmSettings` docs say so.
- `FakeLlm` in `:app` checks both rules too.
- A new provider or model form whose item is already stored, as after Android kills the app, now opens it as saved, so its type or provider stays fixed. A new provider form now loads first, like the model form, and says "could not load" if the settings cannot be read.
- Files: `llm/src/main/kotlin/com/stungeye/llm/FileLlmSettings.kt`, `llm/src/main/kotlin/com/stungeye/llm/LlmSettings.kt`, `app/src/main/kotlin/com/stungeye/any/ui/provider/ProviderViewModel.kt`, `app/src/main/kotlin/com/stungeye/any/ui/model/ModelViewModel.kt`, `docs/spec/llm.md`, and the tests: `FileLlmSettingsTest`, `ProviderViewModelTest`, `ModelViewModelTest`, `FakeLlm`, `SettingsNavigationTest`.
