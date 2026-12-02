# Issue Log

Open issues only. Each entry gives just enough context to fix it without repeating the investigation. Fix one with a mend brief from `docs/mind-meld.md`, or schedule it in a plan.

Next issue number: 16. Numbers are never reused.

Statuses:

- `OPEN`: logged, not scheduled.
- `PLANNED (Phase N)`: scheduled in `docs/PLAN.md`.
- `NEEDS DECISION`: waiting on a decision from the human.

Fixed issues move to `docs/archive/issues/` with status `FIXED YYYY-MM-DD`. Issues decided as not worth fixing move to `docs/no-fix-issues.md` with status `NO FIX PLANNED`.

Entry format:

```markdown
## Issue NN: Short problem statement (High | Medium | Low)

Status: OPEN. Identified: YYYY-MM-DD. Effort: Small | Medium | Large.

- Files: paths
- What is wrong, and how to see it.
- Possible direction.
- Acceptance: how we will know it is fixed.
```

Kotlin paths below are relative to `app/src/main/kotlin/com/stungeye/any/` unless they start with `app/`.

---

## Issue 15: A base URL that every call rejects can be saved (Low)

Status: PLANNED (Phase 3). Identified: 2026-12-02. Effort: Small.

- Files: `llm/src/main/kotlin/com/stungeye/llm/Provider.kt`, `llm/src/main/kotlin/com/stungeye/llm/HttpLlmClient.kt`
- `problems()` checks the base URL with `java.net.URI`. A call builds it with OkHttp's `toHttpUrlOrNull`. The two disagree:
  - `https://api.openai.com:0/v1` has no problems, so it saves. OkHttp rejects port 0, so `prepare` fails and every Test says "Something went wrong." with no hint that the URL is at fault.
  - `https://my_host.example.com/v1` is rejected with "Enter a full address that starts with https://", because `URI` finds no host when it has an underscore. OkHttp would call it.
- Checked 2026-12-02 by parsing both URLs with `URI` and OkHttp 4.12's `HttpUrl` (5.x parses ports the same way). Not seen in the app.
- Possible direction: check the URL with `toHttpUrlOrNull` too, or reject what OkHttp rejects. Decide whether underscore hosts are worth allowing; `Provider.host` would then need the same parser, or keys could be tied to a host the call does not use.
- Acceptance: a JVM test that a base URL with port 0 has a problem, and a recorded decision on underscore hosts.

## Issue 14: The library lets a provider's type or a model's provider change (Medium)

Status: PLANNED (Phase 2). Identified: 2026-12-02. Effort: Small.

- Files: `llm/src/main/kotlin/com/stungeye/llm/FileLlmSettings.kt`, `llm/src/main/kotlin/com/stungeye/llm/LlmSettings.kt`, `docs/spec/llm.md`
- The spec says a saved provider's type and a saved model's provider are fixed, so a model never has an effort its type lacks. Only the screens enforce this. `saveProvider` checks `problems()` and the host, not the type. `saveModel` checks the effort against the new provider, not that the provider is the same.
- To see it, in a JVM test: save provider `p1` as Claude, save model `m1` on it with effort Max, then save `p1` again as Gemini. All three succeed. `m1` is now a Gemini model with Max, which Gemini lacks, and each call sends `thinking_level: "max"`. Another app using `:llm` has no guard.
- Possible direction: `saveProvider` throws `IllegalArgumentException` if the saved provider has another type; `saveModel` does the same if the saved model has another provider. Say so in the `LlmSettings` docs.
- Acceptance: JVM tests in `FileLlmSettingsTest` that both changes are rejected and the settings stay as they were.

## Issue 13: Comments say Gemini and OpenAI use Chat Completions (Low)

Status: PLANNED (Phase 1). Identified: 2026-12-02. Effort: Small.

- Files: `llm/src/main/kotlin/com/stungeye/llm/ChatCompletions.kt`
- The comment on the top-level effort field says `reasoning_effort` is "as Gemini and OpenAI take it". Both now have their own types and formats, so the comment points readers the wrong way.
- 2026-12-02 review: three more comments in the same file do the same. The class comment says "as Gemini and OpenRouter take it". The one on `stream_options` says "Gemini needs this to send token counts". The one on `max_tokens` says "Both providers", meaning Gemini and OpenRouter.
- Possible direction: say it is for OpenAI-compatible providers and OpenRouter.
- Acceptance: no comment in the file names a provider that has its own format.

## Issue 11: A UI dump shows the typed key in plain text (Medium)

Status: OPEN. Identified: 2026-12-02. Effort: Small.

- Files: `ui/provider/ProviderScreen.kt`, `docs/no-fix-issues.md` (issue 9)
- In the release build on the emulator, `adb shell uiautomator dump` lists the key field as `password="true"` with the typed key as its `text`. `uiautomator` reads through the accessibility framework, so other accessibility services may see it too. Issue 9 says accessibility does not see the key; that may be wrong. Not yet checked with a normal accessibility service, or whether a classic `EditText` password field does the same.
- Possible direction: first find out whether a normal accessibility service gets the text. If it does, check Compose's semantics for `OutlinedSecureTextField`, and correct issue 9's note.
- Acceptance: a device test that the key field's accessibility node holds no key text, or a recorded decision that this is how Android password fields work.

## Issue 10: A device test failed once on return to Settings (Low)

Status: OPEN. Identified: 2026-12-01. Effort: Small.

- Files: `app/src/androidTest/kotlin/com/stungeye/any/SettingsNavigationTest.kt`
- `addProvider_backArrow_returnsToSettings_andForgetsWhatWasTyped` failed once in a full `connectedDebugAndroidTest` run: "Providers" was found but "not displayed" right after the back arrow. It then passed 3 times alone and in the next full run. Settings starts over at Loading on each visit and reads on the IO dispatcher, which `waitForIdle` does not wait for.
- 2026-12-02: `provider_canBeAddedWithAKey_givenNoKey_andDeleted` in the same class timed out once in a full run, in `waitForRow("Key saved")` after Save (5 seconds). The class then passed alone, 11 of 11. Likely the same cause.
- Possible direction: wait for the heading (`waitFor("Providers")`) before asserting, as the other tests do. Check whether 5 seconds is too short for a Keystore save on a busy emulator.
- Acceptance: the test passes in 10 full runs in a row.

## Issue 8: One failed disk read sets aside good settings (Low)

Status: PLANNED (Phase 4). Identified: 2026-12-01. Effort: Small.

- Files: `llm/src/main/kotlin/com/stungeye/llm/SettingsFile.kt`
- `decode()` treats an `IOException` like a damaged file. If a read fails once, a good file is renamed and settings start empty. Providers added again get new IDs, so their old key files stay on disk, encrypted and unused. Found by reading, not seen.
- Possible direction: set the file aside only when its content is bad. Let an `IOException` reach the caller. A test now expects a file the disk cannot read to be set aside, so this changes a decision.
- Acceptance: a JVM test where a read fails once and the settings are there on the next read.
