# Plan: LLM library tidy and fixes

Status: DRAFT 2026-12-02.

## Goal

Tidy the `:llm` code the review found, then fix the two issues it logged: the library lets a saved provider's type or a saved model's provider change (issue 14), and a base URL that every call rejects can be saved (issue 15).

## Constraints

- The tidy phase changes structure only. Every test stays green, with no test changed except where an internal function it calls changes shape.
- Issues 14 and 15 are behaviour changes, each in its own phase, test first.
- Out of scope: issues 8, 10, and 11; the save-and-busy code shared by `ProviderViewModel` and `ModelViewModel`, and the `MainNavigation` parameters. Those two wait for the runtime plan's change-cost check.
- No device tests are needed unless a phase touches key storage. The agent never handles a real key and makes no live calls.

## Spec changes

`docs/spec/llm.md`:

- Behaviour, Providers and models: add "A provider's type cannot change once saved." (today it is only under Screens). The library rejects both changes, not only the screens.
- Behaviour, Providers and models: a base URL that cannot be called is rejected when saved. Exact wording waits on open question 1.

## Starting point

- Tidy candidates, picked by the human 2026-12-02:

| Where | Tidying | Reason | Risk |
| --- | --- | --- | --- |
| `ChatCompletions.kt`, four comments | Comments (issue 13) | They say Gemini uses this format, so they point readers the wrong way | None |
| `ChatCompletions.kt`, `ClaudeMessages.kt`, `OpenAiResponses.kt`, `GeminiInteractions.kt` (`takeIf { it.isNotEmpty() }` on text) | Dead code: keep only `HttpLlmClient`'s check | The same rule sits in five places; the client already drops empty text after scrubbing, so the formats' checks do nothing | Low. No test pins it today, so first add one to `LlmClientFormatTest`: an empty text event gives no `Text`, for all four formats |

- Issue 14: `FileLlmSettings.saveProvider` checks only `problems()` and the host. `saveModel` checks the effort against the new provider. `LlmSettings` documents what each throws.
- Issue 15: `baseUrlProblem` and `Provider.host` in `Provider.kt` use `java.net.URI`. `HttpLlmClient.prepare` builds the call URL with OkHttp's `toHttpUrlOrNull`. The URL rule therefore lives in two places with two parsers.

## Phases

To be written once the open questions are settled. Expected shape:

1. Tidy: issue 13's comments, then the empty-text check, as two commits.
2. Issue 14: the library rejects a changed provider type or model provider.
3. Issue 15: a base URL is checked the way a call will use it.

## Open questions

1. Open: for issue 15, what should change? Suggested: reject any base URL that `toHttpUrlOrNull` cannot parse (port 0, for example), on top of today's checks. Keep `URI` for `Provider.host`, so no saved key's host changes. Underscore hosts stay rejected, with today's message.
2. Open: issue 14, what does the library throw? Suggested: `IllegalArgumentException`, like its other save rules, and nothing is saved.
3. Open: should a call also refuse a model whose effort its type lacks, in case the settings file was edited by hand? Suggested: no. The provider rejects the effort, and the error says so.
4. Open: one phase per issue, or 14 and 15 together? Suggested: one each, so each review is short.
5. Decided 2026-12-02: the pass serves the issues about to be fixed, not the next roadmap step.
6. Decided 2026-12-02: issues 14 and 15 are phases in this plan, not mend briefs.
7. Decided 2026-12-02: tidy only candidates A (issue 13) and B (empty text). Not C (one stream-error style) or D (an interface for settings).

## Progress log

- 2026-12-02: whole-plan review of the LLM library logged issues 14 and 15 and widened 13. First planning round done.

## Handoff

Planning, round 2. The human answered round 1 (open questions 5 to 7). Next: settle open questions 1 to 4 with the human, then write the phases with falsifiable tasks, mark issues 13, 14, and 15 `PLANNED (Phase N)`, and ask for review.
