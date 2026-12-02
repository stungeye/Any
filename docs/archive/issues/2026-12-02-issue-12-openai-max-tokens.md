## Issue 12: OpenAI reasoning models reject max_tokens (Medium)

Status: FIXED 2026-12-02. Identified: 2026-12-02. Effort: Medium.

- Files: a new OpenAI Responses format in `llm/src/main/kotlin/com/stungeye/llm/`, and its tests.
- Chat Completions requests always send `max_tokens`. OpenAI's reasoning models refuse it. Seen 2026-12-02 with the Test button: an OpenAI compatible provider at `https://api.openai.com/v1` with `gpt-5-mini` (effort at model default) failed with "Unsupported parameter: max_tokens is not supported with this model. Use max_completion_tokens instead". The same provider with `gpt-4.1-mini` worked.
- Direction, decided 2026-12-02 (question 24 in `docs/PLAN.md`): OpenAI gets its own type on the Responses API. OpenAI-compatible keeps `max_tokens`.
- Acceptance: a JVM test of the request body, and a reply from `gpt-5-mini` on the OpenAI type on a device.

### Repair

- A new provider type, OpenAI, calls OpenAI's Responses API (`OpenAiResponses`). It sends `max_output_tokens`, which every OpenAI model takes, and always `store: false`. OpenAI-compatible still sends `max_tokens`.
- Picking OpenAI on the provider form fills in `https://api.openai.com/v1`. It offers every effort.
- Tests: `OpenAiResponsesTest` checks the whole request body, `store: false` and `max_output_tokens` included, and this format's events. `LlmClientFormatTest` and `KeyLeakTest` run for it, and the device redirect test in `HttpLlmClientTest` does too.
- The release build on the emulator reached `api.openai.com` with a made-up key and said "The provider did not accept the key."
- 2026-12-02, the human's run with a real key on the phone, OpenAI type: `gpt-5-mini` replied "Hello!" (tokens in 13, out 96, thinking included), and so did `gpt-4.1-mini` (14 in, 3 out).
- Files: `llm/src/main/kotlin/com/stungeye/llm/OpenAiResponses.kt`, `Provider.kt`, `WireFormat.kt`, their tests, `app/src/main/kotlin/com/stungeye/any/ui/provider/ProviderScreen.kt`, `ProviderViewModel.kt`, `app/src/main/res/values/strings.xml`, and the docs.
