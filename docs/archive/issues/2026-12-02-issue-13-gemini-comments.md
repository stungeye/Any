## Issue 13: Comments say Gemini and OpenAI use Chat Completions (Low)

Status: FIXED 2026-12-02. Identified: 2026-12-02. Effort: Small.

- Files: `llm/src/main/kotlin/com/stungeye/llm/ChatCompletions.kt`
- The comment on the top-level effort field says `reasoning_effort` is "as Gemini and OpenAI take it". Both now have their own types and formats, so the comment points readers the wrong way.
- 2026-12-02 review: three more comments in the same file do the same. The class comment says "as Gemini and OpenRouter take it". The one on `stream_options` says "Gemini needs this to send token counts". The one on `max_tokens` says "Both providers", meaning Gemini and OpenRouter.
- Possible direction: say it is for OpenAI-compatible providers and OpenRouter.
- Acceptance: no comment in the file names a provider that has its own format.

### Repair

- Rewrote the four comments to name OpenAI-compatible providers and OpenRouter: the class, `TOP_LEVEL`, `stream_options`, and `max_tokens`. No code changed.
- Files: `llm/src/main/kotlin/com/stungeye/llm/ChatCompletions.kt`.
