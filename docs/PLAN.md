# Plan: Generator follow-ups

Status: Phase 2 awaiting review.

## Goal

Fix the four issues still open after the generator plan: tell the LLM the app frame is already styled (Issue 48), save and show each app's real token counts (Issue 49), stop a hung device-test run (Issue 51), and stop telling the LLM a rejected promise is "not in app.html" (Issue 53).

## Constraints

- Token counts only, no cost. Only OpenRouter reports a cost, and a price list in Any would go stale.
- Counts cover the last make, change, or fix, not a running total.
- The counts are a new optional field in Any's own copy of `app.json`. `AppInfo` is read without `ignoreUnknownKeys`, so an older build cannot read an app saved with counts. Installing an older build over a newer one is not supported (Issue 24), so this is accepted.
- `device.ps1` never restarts the emulator unasked, since other sessions share it.

## Spec changes

`docs/spec/generator.md`:

- Fix: "with places in Any's shell marked as such" gains "and an error with no place, such as a rejected promise, marked as having none".
- New rule, under Changing and fixing: App settings shows the real tokens in and out (thinking included) of the last make, change, or fix, when the provider sent them. A change that asked the LLM twice counts both calls. Undo puts back the earlier version's counts, and a re-import clears them.
- New prompt rule: Any's CSS already lays out the `header`, `main`, and `footer` frame, so an app does not style `body`, `header`, `main`, or `footer` for layout.
- Decision 2026-12-06: counts, not cost, for the reason above.

`docs/spec/runtime.md`: Any's own fields in its copy of `app.json` gain the token counts of the last make or change.

## Starting point

- `generator/Generator.kt`: `streamReply` reads `LlmEvent.Done` for its stop reason only, and drops `inputTokens` and `outputTokens`. `changeRequest` writes "Place: not in app.html" whenever `PageError.line` is null.
- `runtime/PageError.kt`: `line` is null both for a place in Any's shell (`appLine` gives null) and for an error with no place (the `unhandledrejection` hook in `runtime/AppPage.kt` sends no line). Tests in `PageErrorTest`.
- `apps/App.kt`: `AppInfo`, written by `FileAppStore.save` with plain `Json`, so a null field with a default is not written. `AppImporter` builds a fresh `AppInfo` with `toInfo`.
- `ui/app/AppSettingsSheet.kt`: "About this app" shows the spec, only when there is one. Robolectric tests in `AppScreenTest`.
- `assets/generator/system.md`: line 15 names the frame but not that it is styled. A prompt test in `GeneratorReplyTest` reads the file.
- `tools/device.ps1`: `Invoke-Gradle` pipes Gradle's output with no time limit. No PowerShell test harness exists.

## Phases

### Phase 1: What the LLM is told

Goal: a fix request gives the right place for every error, and the prompt says the frame is styled.
Needs from the human: after the phase, make two or three apps on the phone with a real model, and check that none styles `body` for layout (Issue 48's acceptance).
Core rules: none.

- [x] Issue 53: `runtime/PageError.kt` tells an error with no place from one in Any's shell. Test first in `PageErrorTest`: a report with no line has no place; a line before the fragment is in the shell. The new field has a default, since `PageError` rides in the `ChangeApp` key.
- [x] Issue 53: `generator/Generator.kt` `changeRequest` says "Place: in Any's shell" for the shell and "Place: unknown, see the stack" for no place. Test first in `GeneratorTest`: a rejection with no line, whose stack names `app.html`, does not say "not in app.html". Update `fix_sendsEachErrorsMessagePlaceAndStack_withTheFiles`. Match `system.md`'s fix paragraph (line 78) to the new wording.
- [x] Issue 48: one line in `system.md`: Any's CSS already makes this frame, so do not style `body`, `header`, `main`, or `footer` for layout; a canvas game may still fill `main`. Guard test beside the prompt test in `GeneratorReplyTest`.
- [x] Write the spec changes for 48 and 53 into `generator.md`.

Done and OK'd 2026-12-06. Issues 48 and 53 are archived.

### Phase 2: Token counts

Goal: App settings shows the real tokens of the app's last make, change, or fix.
Needs from the human: after the phase, make or change an app on the phone and read the counts in App settings.
Core rules: none.

- [x] `apps/App.kt`: an optional `tokens` field on `AppInfo`, each count nullable. Test first in `FileAppStoreTest`: counts save and read back, and an `app.json` without them reads as none.
- [x] `generator/Generator.kt`: `streamReply` gives `Done`'s counts with the text. Make and change save them in the app's info, replacing any earlier ones. A retry adds both calls; a count missing from either call is unknown. Tests first in `GeneratorTest`: `Made` and the saved app carry the counts; a retry sums them; a missing count stays unknown.
- [x] `ui/app/AppSettingsSheet.kt`: a line under "About this app", such as "The last make or change used 12,100 tokens in and 3,450 out." The section shows when there is a spec or counts. Robolectric tests in `AppScreenTest`: the line shows with counts, and not without.
- [x] Tests that undo puts back the earlier counts (`FileAppStoreTest`) and a re-import clears them (`AppImporterTest`).
- [x] Write the spec changes for 49 into `generator.md` and `runtime.md`.

Findings: the undo and re-import tests passed when written, since undo puts back the old `app.json` whole and the importer builds fresh info; they guard that. With no count known, the app saves none, so the line and a stale earlier count both go. Issue 49 is archived.

### Phase 3: Hung device-test run

Goal: `device.ps1 test` stops with a clear message when Gradle goes silent for too long.
Needs from the human: OK on the limit once a full run is timed.
Core rules: none.

- [ ] Time a full `device.ps1 test` run, module by module, and write the slowest in the Handoff. Set the limit well above it (suggested: three times, and at least 10 minutes).
- [ ] `tools/device.ps1` `Invoke-Gradle`: if Gradle prints nothing for the limit, stop Gradle and throw: the emulator may be stuck; run `.\tools\device.ps1 restart`, then test again. The device lock is still released.
- [ ] `docs/build-and-release.md`: the limit under Devices, and a Gotcha with the symptom and the fix.
- [ ] Manual check, since there is no PowerShell test harness: with the limit set to 1 minute for one run, the run stops with the message and leaves no Gradle run going; with the real limit, a full run passes.

## Open questions

1. Decided 2026-12-06: the counts line says "The last make or change used 12,100 tokens in and 3,450 out.", with numbers grouped for the phone's locale. With one count known, it shows just that one; with none, no line.
2. Decided 2026-12-06: an error with no place says "Place: unknown, see the stack" with a stack, "Place: unknown" without.
3. Decided 2026-12-06: counts show in App settings and are saved with the app, not as a one-time message.
4. Decided 2026-12-06: counts cover the last make or change only; a retry adds both calls.
5. Decided 2026-12-06: a silence limit, not a whole-run limit, since a whole-run limit must grow with the tests.
6. Decided 2026-12-06: three phases, for short reviews.

## Progress log

- 2026-12-06: Issues 47, 50, 52, and 54 moved to `no-fix-issues.md`; Issue 51 cut to Low. The human picked counts without cost for 49, and answered the first round.
- 2026-12-06: plan accepted, with the suggested wordings. Spec changes written into `generator.md` and `runtime.md`, marked *(planned)*.
- 2026-12-06: Phase 1 built: places for errors with no place or in the shell (Issue 53), and the prompt says the frame is styled (Issue 48).
- 2026-12-06: Phase 1 OK'd by the human, after two apps made on the phone left the frame alone.
- 2026-12-06: Phase 2 built: each app saves and shows the tokens of its last make, change, or fix (Issue 49). Kotlin 2.5.0 came out mid-phase and lint's `NewerVersionAvailable` failed the unchanged build, so it joined the informational checks in its own `[build]` commit.

## Handoff

Phase 2 is built and awaits the human's review: make or change an app on the phone, then read the counts under About this app in App settings. The phone runs only the debug build (`com.stungeye.any.debug`); install it with `adb -s 38231FDJG00136 install -r app\build\outputs\apk\debug\app-debug.apk`.

Once Phase 2 is OK'd, Phase 3 is next. Issue 51 is `PLANNED (Phase 3)`. First step of Phase 3: time a full `.\tools\device.ps1 test` run, module by module, and write the slowest in this Handoff.
