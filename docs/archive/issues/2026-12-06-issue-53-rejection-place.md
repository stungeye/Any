## Issue 53: A fix tells the LLM a rejected promise is "not in app.html" (Low)

Status: FIXED 2026-12-06. Identified: 2026-12-06. Effort: Small.

- Files: `generator/Generator.kt` (`changeRequest`), `runtime/PageError.kt`, `runtime/AppPage.kt` (the `unhandledrejection` hook sends no line).
- `PageError.line` is null both for an error in Any's shell and for an error with no place at all, such as every rejected promise. `changeRequest` says "Place: not in app.html" for both. The system prompt says places outside the app are Any's code, so for an app's own `await loadData()` failing, the LLM is pointed away from the app. `GeneratorTest.fix_sendsEachErrorsMessagePlaceAndStack_withTheFiles` asserts the current wording. Found by the 2026-12-06 review.
- Possible direction: let `PageError` tell "no place" from "in the shell". With no place, say "Place: unknown, see the stack", or leave the line out.
- Acceptance: a JVM test that a rejection with no line, whose stack names `app.html`, does not say "not in app.html".

### Repair

- `PageError` gains `inShell`, true when the hook sent a line before the app's fragment. It defaults to false, so a `ChangeApp` key saved before the change still reads.
- `changeRequest` says "Place: in Any's shell" for the shell, "Place: unknown, see the stack" for no place with a stack, and "Place: unknown" with none. The fix paragraph in `system.md` names the three kinds of place.
- Tests: `PageErrorTest` (a line in the shell is in the shell; no line is not), `GeneratorTest` (`fix_sendsEachErrorsMessagePlaceAndStack_withTheFiles` updated; `fix_ofARejectionWithNoPlace_saysThePlaceIsUnknown_andPointsToTheStack`).
- Files: `runtime/PageError.kt`, `generator/Generator.kt`, `assets/generator/system.md`.
