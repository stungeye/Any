# Issue Log

Open issues only. Each entry gives just enough context to fix it without repeating the investigation. Fix one with a mend brief from `docs/mind-meld.md`, or schedule it in a plan.

Next issue number: 13. Numbers are never reused.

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

## Issue 12: OpenAI reasoning models reject max_tokens (Medium)

Status: OPEN. Identified: 2026-12-02. Effort: Small.

- Files: `llm/src/main/kotlin/com/stungeye/llm/ChatCompletions.kt`, `llm/src/test/kotlin/com/stungeye/llm/ChatCompletionsTest.kt`
- Chat Completions requests always send `max_tokens`. OpenAI's reasoning models refuse it. Seen 2026-12-02 with the Test button: an OpenAI compatible provider at `https://api.openai.com/v1` with `gpt-5-mini` (effort at model default) failed with "Unsupported parameter: max_tokens is not supported with this model. Use max_completion_tokens instead". The same provider with `gpt-4.1-mini` worked.
- Possible direction: send `max_completion_tokens`. First check that Gemini's OpenAI endpoint accepts it, since Gemini uses the same type. If it does not, choose the field by provider, as `EffortField` already does.
- Acceptance: a JVM test of the request body, and a reply from an OpenAI reasoning model and from Gemini on a device.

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
- Possible direction: wait for the heading (`waitFor("Providers")`) before asserting, as the other tests do.
- Acceptance: the test passes in 10 full runs in a row.

## Issue 8: One failed disk read sets aside good settings (Low)

Status: OPEN. Identified: 2026-12-01. Effort: Small.

- Files: `llm/src/main/kotlin/com/stungeye/llm/SettingsFile.kt`
- `decode()` treats an `IOException` like a damaged file. If a read fails once, a good file is renamed and settings start empty. Providers added again get new IDs, so their old key files stay on disk, encrypted and unused. Found by reading, not seen.
- Possible direction: set the file aside only when its content is bad. Let an `IOException` reach the caller. A test now expects a file the disk cannot read to be set aside, so this changes a decision.
- Acceptance: a JVM test where a read fails once and the settings are there on the next read.
