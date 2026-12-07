# Issue Log

Open issues only. Each entry gives just enough context to fix it without repeating the investigation. Fix one with a mend brief from `docs/mind-meld.md`, or schedule it in a plan.

Next issue number: 52. Numbers are never reused.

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

## Issue 47: A generated spec.md has no size limit, but import has one (Low)

Status: OPEN. Identified: 2026-12-05. Effort: Small.

- Files: `generator/GeneratorReply.kt`, `apps/AppImporter.kt` (`MAX_SPEC_BYTES`).
- Import rejects a `spec.md` over 100 KB, but `parseNewApp` takes one of any size. A generated app with a long spec saves, but the same folder fails to import later, and the whole spec goes to the LLM with every change.
- Possible direction: move `MAX_SPEC_BYTES` to `apps/App.kt` beside `MAX_HTML_BYTES`, and add a `SPEC_TOO_BIG` reply problem. It adds a check to `generator.md`'s list, so it needs the human's OK.
- Acceptance: a reply whose `spec-md` is over 100 KB fails its check and saves nothing (JVM test).

## Issue 48: Generated apps restyle the frame that Any's CSS already makes (Low)

Status: OPEN. Identified: 2026-12-06. Effort: Small.

- Files: `assets/generator/system.md` (The app format), `assets/any/any.css` (the app frame).
- `any.css` already makes `body` a flex column where `header` and `footer` stay put and only `main` scrolls. The prompt says to use that frame but not that it is already styled, so 3 of the first 4 apps made on the phone (2026-12-06) repeat it in their own `<style>` (`body { display: flex; height: 100dvh; ... }`). It works, but costs tokens, and an app's copy can drift from Any's.
- Possible direction: one line in `system.md`: Any's CSS already makes this frame, so do not style `body`, `header`, `main`, or `footer` for layout. A canvas game may still fill `main`.
- Acceptance: a guard test that `system.md` says the frame is already styled, and a few apps made with a real model no longer restyle `body`.

## Issue 49: The generator drops the real token counts, and shows no cost (Low)

Status: NEEDS DECISION. Identified: 2026-12-06. Effort: Small to Medium.

- Files: `generator/Generator.kt` (`make` ignores `LlmEvent.Done`'s counts), `ui/generate/`, `apps/App.kt` (`AppInfo`) if they are kept; for cost, `:llm`'s `ChatCompletions.kt` and `LlmClient.kt`.
- Every format already reads real `inputTokens` and `outputTokens` into `LlmEvent.Done`, and the output count includes thinking (Gemini's thought tokens are added to it). `Generator.make` drops them, so the user sees only the estimate of characters over 4 while the model writes, and nothing once the app is made. On 2026-12-06 four apps cost 2 to 6 cents each, but Any could not say how many tokens each used: estimates from the saved files were about 1,100 to 3,500 output tokens, plus thinking that never shows.
- Cost: Any has no price list, and no format reads a cost. OpenRouter can return one in its streamed `usage` (`cost`); the others send counts only. A price list in Any would go stale, so cost may be OpenRouter-only, or left out.
- Possible direction: `MakeEvent.Made` carries the counts from `Done`. Decide where they show: a line on the made app's first open, App settings beside "About this app", or saved in `AppInfo` (a change to the app format). Changes add their counts too in Phase 2. For cost, `:llm` could add an optional `cost` to `Done`, read from OpenRouter only.
- Decide: where the counts show, whether they are saved with the app, and whether cost is worth doing for one provider.
- Acceptance: after Make, the user can see the real tokens in and out (thinking included) for that app (JVM test that `Made` carries `Done`'s counts, Robolectric test that the screen shows them). If cost is in scope: an OpenRouter reply's cost reaches `Done` (JVM test in `:llm`).

## Issue 50: A save or undo stopped halfway can leave a mixed version, and undo fails silently (Low)

Status: OPEN. Identified: 2026-12-06. Effort: Small.

- Files: `apps/FileAppStore.kt` (`save`, `keepPrevious`, `undo`), `ui/app/AppViewModel.kt` (`confirmUndo`).
- Each file is replaced on its own, so a crash or disk error partway through `save` leaves new `app.html` with old `app.json`. That app still reads, but the next save copies the mixed files over a clean `previous/`, so Undo then puts back the mixed version. An `undo` that fails partway is the same: `confirmUndo` drops the `IOException`, shows nothing, and keeps showing the version it had, while the files are mixed. Found by the Phase 2 code review; it needs a crash or a disk error in a window of milliseconds.
- Possible direction: write a whole version to a folder and rename it into place, or keep only a previous version whose `app.json` and `app.html` were saved together. On a failed undo, read the app again and say it could not be undone.
- Acceptance: JVM tests that a save failing after `app.html` keeps the clean previous version, and that a failed undo says so.

## Issue 51: A hung device-test run waits silently until someone notices (Medium)

Status: OPEN. Identified: 2026-12-06. Effort: Small.

- Files: `tools/device.ps1` (`Invoke-Gradle`, `Invoke-DeviceTests`), `docs/build-and-release.md` (Devices).
- On 2026-12-06 the emulator's activity manager stopped answering. `am instrument` for the `:llm` tests started, but the test process never launched, and `device.ps1 test` sat silent for about 10 minutes until the human noticed the emulator was idle. `adb` still answered `getprop`, so the emulator looked up. `am force-stop` hung for over 2 minutes and `dumpsys activity processes` listed nothing. A cold boot (`device.ps1 restart`) fixed it. Gradle prints nothing while a module's tests run, so a hang looks like a slow run.
- Possible direction: while Gradle runs, check every minute or so that the device answers an activity manager command, such as `dumpsys activity processes` with a timeout, and that a test has started within a few minutes of `connectedDebugAndroidTest`. If not, stop the run and say the emulator is stuck and `device.ps1 restart` may fix it. Do not restart it unasked, since other sessions share the emulator.
- Acceptance: with the activity manager hung (or a fake check that says so), `device.ps1 test` stops within a few minutes with a message naming the problem, instead of waiting forever.
