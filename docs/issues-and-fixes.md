# Issue Log

Open issues only. Each entry gives just enough context to fix it without repeating the investigation. Fix one with a mend brief from `docs/mind-meld.md`, or schedule it in a plan.

Next issue number: 55. Numbers are never reused.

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

Kotlin paths below are relative to `app/src/main/kotlin/com/stungeye/any/` unless they start with `app/` or `llm/`.

---

## Issue 49: The generator drops the real token counts, and shows no cost (Low)

Status: PLANNED (Phase 2). Identified: 2026-12-06. Effort: Small to Medium.

- Files: `generator/Generator.kt` (`make` ignores `LlmEvent.Done`'s counts), `ui/generate/`, `apps/App.kt` (`AppInfo`) if they are kept; for cost, `:llm`'s `ChatCompletions.kt` and `LlmClient.kt`.
- Every format already reads real `inputTokens` and `outputTokens` into `LlmEvent.Done`, and the output count includes thinking (Gemini's thought tokens are added to it). `Generator.make` drops them, so the user sees only the estimate of characters over 4 while the model writes, and nothing once the app is made. On 2026-12-06 four apps cost 2 to 6 cents each, but Any could not say how many tokens each used: estimates from the saved files were about 1,100 to 3,500 output tokens, plus thinking that never shows.
- Cost: Any has no price list, and no format reads a cost. OpenRouter can return one in its streamed `usage` (`cost`); the others send counts only. A price list in Any would go stale, so cost may be OpenRouter-only, or left out.
- Possible direction: `MakeEvent.Made` carries the counts from `Done`. Decide where they show: a line on the made app's first open, App settings beside "About this app", or saved in `AppInfo` (a change to the app format). Changes add their counts too in Phase 2. For cost, `:llm` could add an optional `cost` to `Done`, read from OpenRouter only.
- Decided 2026-12-06: counts only, saved with the app and shown in App settings (`docs/PLAN.md`).
- Acceptance: after Make, the user can see the real tokens in and out (thinking included) for that app (JVM test that `Made` carries `Done`'s counts, Robolectric test that the screen shows them). If cost is in scope: an OpenRouter reply's cost reaches `Done` (JVM test in `:llm`).

## Issue 51: A hung device-test run waits silently until someone notices (Low)

Status: PLANNED (Phase 3). Identified: 2026-12-06. Effort: Small.

- Files: `tools/device.ps1` (`Invoke-DeviceTests`), `docs/build-and-release.md` (Gotchas).
- On 2026-12-06 the emulator's activity manager stopped answering. The `:llm` tests never launched, and `device.ps1 test` sat silent for about 10 minutes until the human noticed. `adb` still answered `getprop`, so the emulator looked up, but `am force-stop` hung. A cold boot (`device.ps1 restart`) fixed it. Gradle prints nothing while a module's tests run, so a hang looks like a slow run. Seen once.
- Possible direction: a Gotcha in `build-and-release.md` with the symptom and the fix, and one timeout on the whole run, well above a normal run's time (measure one first). On timeout, stop the run and say the emulator may be stuck and `device.ps1 restart` may fix it. Do not restart it unasked, since other sessions share the emulator. A watchdog that checks the activity manager while tests run is more than one hang is worth.
- Acceptance: the Gotcha is in `build-and-release.md`, and a run past the timeout stops with that message instead of waiting forever.
