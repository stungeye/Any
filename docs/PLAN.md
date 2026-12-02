# Plan: LLM library tidy and fixes

Status: Phase 4 awaiting review.

## Goal

Tidy the `:llm` code the review found, then fix three library issues. Issue 14: the library lets a saved provider's type or a saved model's provider change. Issue 15: a base URL that every call rejects can be saved. Issue 8: one failed disk read sets aside good settings.

## Constraints

- Phase 1 changes structure only. Every existing test stays green and unchanged.
- Issues 14, 15, and 8 are behaviour changes, each in its own phase, test first.
- Out of scope: issues 10 and 11, which become mend briefs. Also out: the save-and-busy code that `ProviderViewModel` and `ModelViewModel` each have, and the `MainNavigation` parameters. Those wait for the runtime plan's change-cost check.
- The agent never handles a real key and makes no live calls.

## Spec changes

`docs/spec/llm.md`, Behaviour, Providers and models:

- Phase 2: "A provider's type cannot change once saved." joins "Its provider cannot change once saved." in this section. Both are library rules now, not only screen rules. The Screens line stays.
- Phase 3: after the base URL rule, add "One a call could not use, such as one with port 0, is rejected too." Decision: "2026-12-02: a key is tied to the host as OkHttp, which makes the calls, reads it. Hosts with an underscore are allowed. A saved provider whose base URL is an IPv6 address loses its key once, and asks for it again."
- Phase 4: "A settings file that cannot be read is set aside, not deleted." becomes "A settings file that is damaged, or from another version, is set aside, not deleted." Add: "If the phone cannot read the file, nothing is set aside. The screen says the settings could not be loaded, and the next visit tries again."

## Starting point

- Tidy candidates, picked by the human 2026-12-02:

| Where | Tidying | Reason | Risk |
| --- | --- | --- | --- |
| `ChatCompletions.kt`, four comments | Comments (issue 13) | They say Gemini uses this format, so they point readers the wrong way | None |
| The four formats' `takeIf { it.isNotEmpty() }` on text | Dead code: keep only `HttpLlmClient`'s check | The client already drops empty text after scrubbing, so the formats' checks do nothing | Low. No test pins it, so one is added first |

- Issue 14: `FileLlmSettings.saveProvider` checks only `problems()` and the host. `saveModel` checks the effort against the new provider. In `:app`, a new provider or model form that reopens after Android kills the app has `saved = null` even when the item is already stored. Its Save then replaces the item, and could change its type or provider (`save_newProviderAlreadyStored_replacesIt`, `save_newModelAlreadyStored_replacesIt`). `FakeLlm` does not check either rule.
- Issue 15: `baseUrlProblem` and `Provider.host` in `Provider.kt` use `java.net.URI`. `HttpLlmClient.prepare` builds the call URL itself with OkHttp's `toHttpUrlOrNull`, so the URL rule lives in two places with two parsers. Used alone, OkHttp is lenient: it reads `https:///v1` as host `v1`, and accepts spaces, backslashes, and spaces at the ends. `URI` rejects all of these, and `ProviderTest` pins two of them. `FakeLlm` in `:app` also reads the host with `URI`. `:app` has no OkHttp, and the test URLs give the same host either way.
- Issue 8: `SettingsFile.decode()` treats an `IOException` like bad content, so `read()` sets the file aside. `FileLlmSettingsTest` pins this (`a file that the disk cannot read is set aside`, using a folder in the file's place). `FileLlmSettings.load()` caches only a read that worked, so a later read tries again. Callers already handle an `IOException` from a read: Settings and both forms show "could not load", and a call fails as other.

## Phases

### Phase 1: Tidy

Goal: the two tidyings, as two `[tidy]` commits.
Needs from the human: nothing.
Core rules: none. Scrubbing is untouched; `KeyLeakTest` stays green.

- [x] Rewrite the four comments in `llm/src/main/kotlin/com/stungeye/llm/ChatCompletions.kt` (the class, `TOP_LEVEL`, `stream_options`, `max_tokens`) to name OpenAI-compatible providers and OpenRouter. Acceptance: no "Gemini" in the file, and no code line changed. Close issue 13 in the same commit.
- [x] In `LlmClientFormatTest`, add a test that an empty text event, between two pieces, gives no `Text` event, for all four formats. It passes before the change. Then remove the empty-text checks from the four formats' text readers. Acceptance: the new test and the full `:llm` suite stay green.

### Phase 2: Issue 14, provider type and model provider are fixed

Goal: the library rejects a changed provider type or model provider, and no screen can ask for one.
Needs from the human: nothing.
Core rules: none.

- [x] `FileLlmSettingsTest`: saving a stored provider with another type throws `IllegalArgumentException`, and the settings and its key are unchanged. Then make it pass in `FileLlmSettings.saveProvider`. The check must run before the key is deleted for a new host.
- [x] `FileLlmSettingsTest`: saving a stored model with another provider throws `IllegalArgumentException`, and the settings are unchanged. Then make it pass in `saveModel`.
- [x] Say both in the KDoc of `LlmSettings.saveProvider` and `saveModel`.
- [x] `FakeLlm` checks both rules, like the real settings.
- [x] `ProviderViewModel`: a new form whose provider is already stored opens it as saved, with its type fixed. Replace `save_newProviderAlreadyStored_replacesIt` with a test of that. Acceptance: no path through the form can change a stored provider's type.
- [x] `ModelViewModel`: the same for a new model form whose model is already stored. Replace `save_newModelAlreadyStored_replacesIt`.
- [x] Spec change above; close issue 14.

Findings:

- A new provider form now reads the settings before it shows, like the model form, and says "could not load" if the read fails. Phase 4 lets more read failures reach the forms.

### Phase 3: Issue 15, a base URL is checked as a call reads it

Goal: OkHttp decides a base URL's host and whether it can be called. `URI` still has to parse the text.
Needs from the human: nothing.
Core rules: a key is tied to its provider's host, and only `HttpLlmClient` puts it in a request. The host now comes from OkHttp. Prove it with JVM tests on `Provider.host`, keep `KeyLeakTest` and `LlmClientFormatTest` green, and run the `:llm` device tests (`LlmTest`, `EncryptedKeyFilesTest`, `HttpLlmClientTest`). A subagent reviews the diff, as `docs/feature-forge.md` step 3 says.

- [x] Tidy first, expected from the change-cost check: build the call URL in one place, on `Provider`, so `HttpLlmClient` no longer parses the base URL itself.
- [x] `ProviderTest`: `https://example.com:0/v1` says not HTTPS. Then make it pass.
- [x] `ProviderTest`: `https://my_host.example.com/v1` has no problems, and its host is `my_host.example.com`. Then make it pass.
- [x] `ProviderTest`: an IPv6 base URL's host is as OkHttp reads it (`::1`). The existing tests for a missing host, a space, a user name, a query, and a fragment stay unchanged and green.
- [x] `docs/technical-details.md`, Persistence and backup: the host a key is tied to is OkHttp's.
- [x] Spec change above; close issue 15.

Findings:

- OkHttp also reads hosts `URI` rejected, such as percent-encoded and non-ASCII ones, so they now save. The key still goes only to the host the call goes to, and `ProviderTest` pins that.

### Phase 4: Issue 8, a failed disk read keeps the settings

Goal: only bad content sets the settings file aside. A read the disk fails reaches the caller, and the next read tries again.
Needs from the human: nothing.
Core rules: none.

- [x] `FileLlmSettingsTest`: replace `a file that the disk cannot read is set aside` with a test that a file the disk cannot read is not set aside, and the read throws `IOException`. Then make it pass in `SettingsFile`.
- [x] `FileLlmSettingsTest`: after a read that failed, the same `FileLlmSettings` reads the saved settings once the disk can. This is issue 8's acceptance.
- [x] KDoc: `LlmSettings.snapshots` throws `IOException` if the file cannot be read. `ApiKeys.has` drops "and cannot be set aside".
- [x] `docs/technical-details.md`, Persistence and backup: only a file with bad content or another version is renamed.
- [x] Spec change above; close issue 8.

Findings:

- The second test passed as soon as the first was fixed, because `FileLlmSettings.load()` already caches only a read that worked. Both tests were run against the old `SettingsFile` first, and both failed there.
- `LlmClientFormatTest` now pins that a call fails as other when the disk cannot read the settings. It passes before and after the fix.
- The Settings message for a set-aside file still says "The settings file could not be read, so it was set aside." It now shows only for a damaged file or another version, and sits close to the load-failure message "Settings could not be read." No spec rule names the text, so it was not changed.

## Open questions

1. Decided 2026-12-02: the pass serves the issues about to be fixed, not the next roadmap step.
2. Decided 2026-12-02: issues 14 and 15 are phases in this plan, one each, not mend briefs.
3. Decided 2026-12-02: tidy only issue 13's comments and the empty-text check. A single style for stream errors and an interface for settings were left out, because no known work needs them.
4. Decided 2026-12-02: issue 14 throws `IllegalArgumentException` and saves nothing, like the library's other save rules.
5. Decided 2026-12-02: a call does not re-check a model's effort against its type. Only a hand-edited file can break it, and the provider's error says so.
6. Decided 2026-12-02: issue 15 uses OkHttp for the host and for whether a URL can be called, and `URI` for the text. OkHttp alone would accept `https:///v1` as host `v1`.
7. Decided 2026-12-02: issue 8 joins as Phase 4. The cost: a file the phone can never read, such as one with the wrong permissions, now shows "could not load" on every visit instead of starting over. Today it starts over, but the old providers' key files are left unused.

## Progress log

- 2026-12-02: whole-plan review of the LLM library logged issues 14 and 15 and widened 13.
- 2026-12-02: planning rounds 1 to 3 done. Found that a reopened new form could ask for a type change, so Phase 2 covers the screens too.
- 2026-12-02: issue 8 added as Phase 4, at the human's request.
- 2026-12-02: plan accepted.
- 2026-12-02: Phase 1 built as two `[tidy]` commits. Issue 13 closed. Tidy-after check found nothing.
- 2026-12-02: Phase 1 approved.
- 2026-12-02: Phase 2 built as one `[fix]` commit. Issue 14 closed. A new provider form now loads first, like the model form. Tidy-after check found nothing.
- 2026-12-02: Phase 2 code review found no bugs. Its two small findings fixed in a second `[fix]` commit.
- 2026-12-02: Phase 2 approved.
- 2026-12-02: Phase 3 built as a `[tidy]` commit, then a `[fix]` commit. Issue 15 closed. The code review found no bugs; a test that a call goes to its key's host was added, and issue 16 logged. Tidy-after check found nothing.
- 2026-12-02: Phase 3 approved.
- 2026-12-02: Phase 4 built as one `[fix]` commit. Issue 8 closed. No tidy first; tidy-after check found nothing.

## Handoff

Phases 1 to 4 are done. Phase 4 awaits the human's review.

After the OK, finish the plan (`docs/feature-forge.md` step 7): set the status to `COMPLETE YYYY-MM-DD`, move this file to `docs/archive/plans/2026-12-02-llm-tidy-and-fixes.md`, commit as `[docs] Archive the LLM library tidy and fixes plan`, then look back with the human.

Left open after this plan: issues 10 and 11 become mend briefs. Issue 16 (a misleading port-0 message) is logged.

Gotchas:

- `FakeLlm` in `:app` still reads the host with `URI`, so it differs from the library for underscore and IPv6 hosts. No test uses one.
