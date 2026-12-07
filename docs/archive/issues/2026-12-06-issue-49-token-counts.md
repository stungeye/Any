## Issue 49: The generator drops the real token counts, and shows no cost (Low)

Status: FIXED 2026-12-06. Identified: 2026-12-06. Effort: Small to Medium.

- Files: `generator/Generator.kt` (`make` ignores `LlmEvent.Done`'s counts), `ui/generate/`, `apps/App.kt` (`AppInfo`) if they are kept; for cost, `:llm`'s `ChatCompletions.kt` and `LlmClient.kt`.
- Every format already reads real `inputTokens` and `outputTokens` into `LlmEvent.Done`, and the output count includes thinking (Gemini's thought tokens are added to it). `Generator.make` drops them, so the user sees only the estimate of characters over 4 while the model writes, and nothing once the app is made. On 2026-12-06 four apps cost 2 to 6 cents each, but Any could not say how many tokens each used: estimates from the saved files were about 1,100 to 3,500 output tokens, plus thinking that never shows.
- Cost: Any has no price list, and no format reads a cost. OpenRouter can return one in its streamed `usage` (`cost`); the others send counts only. A price list in Any would go stale, so cost may be OpenRouter-only, or left out.
- Possible direction: `MakeEvent.Made` carries the counts from `Done`. Decide where they show: a line on the made app's first open, App settings beside "About this app", or saved in `AppInfo` (a change to the app format). Changes add their counts too in Phase 2. For cost, `:llm` could add an optional `cost` to `Done`, read from OpenRouter only.
- Decided 2026-12-06: counts only, saved with the app and shown in App settings (`docs/PLAN.md`).
- Acceptance: after Make, the user can see the real tokens in and out (thinking included) for that app (JVM test that `Made` carries `Done`'s counts, Robolectric test that the screen shows them). If cost is in scope: an OpenRouter reply's cost reaches `Done` (JVM test in `:llm`).

### Repair

- `AppInfo` gains an optional `tokens` (`TokenCounts`, each count nullable). It is not written when null, so an app made before still reads.
- `Generator.streamReply` keeps `Done`'s counts with the reply. Make and change save them in place of any earlier ones; a retry adds both calls, and a count missing from either is unknown. With no count known, the app has none.
- App settings shows "The last make or change used 12,100 tokens in and 3,450 out." under About this app, grouped for the locale, or just the one count that is known. The section shows with a spec or counts.
- Undo puts back the earlier `app.json`, counts and all. A re-import builds fresh info, so it has none.
- No cost, as decided in `docs/spec/generator.md`.
- Tests: `FileAppStoreTest` (counts save and read back, one unknown, an `app.json` without them, none written when null, undo), `GeneratorTest` (make and change save counts, none sent, one sent, a retry sums, one missing stays unknown), `AppScreenTest` (the line with both, either one, or none; About shows with counts and no spec), `AppImporterTest` (re-import clears them; counts in a repo's `app.json` are ignored).
- Files: `apps/App.kt`, `generator/Generator.kt`, `ui/app/AppSettingsSheet.kt`, `ui/app/AppScreen.kt`, `res/values/strings.xml`.
