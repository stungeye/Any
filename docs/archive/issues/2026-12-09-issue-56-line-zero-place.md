## Issue 56: An error at line 0 is said to be in Any's shell (Low)

Status: FIXED 2026-12-09. Identified: 2026-12-08. Effort: Small.

- Files: `runtime/PageError.kt` (`parsePageError`, `appLine`), `runtime/AppPage.kt` (the error hook).
- The hook sends `event.lineno`. A browser sends 0 for an error with no source place, such as "ResizeObserver loop completed with undelivered notifications." or "Script error.". Line 0 maps to no app line, so `inShell` is true, and Fix tells the LLM "Place: in Any's shell". The LLM is told it cannot change the shell, so it looks away from the app. Found in a review of the generator follow-ups plan; not yet seen on a device.
- Possible direction: treat a line of 0 or less as no place.
- Acceptance: a test shows a report with line 0 gives "Place: unknown", not the shell.

### Repair

- `parsePageError` treats a page line of 0 or less as no line. Such an error has no place and is not in the shell, so Fix says "Place: unknown".
- Tests: `PageErrorTest.parsePageError_withLineZero_hasNoPlace_andIsNotInTheShell`. The existing `GeneratorTest` cases cover "Place: unknown" for a non-shell error with no line.
- Files: `runtime/PageError.kt`.
