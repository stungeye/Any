# Issue Log

Open issues only. Each entry gives just enough context to fix it without repeating the investigation. Fix one with a mend brief from `docs/mind-meld.md`, or schedule it in a plan.

Next issue number: 19. Numbers are never reused.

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

## Issue 18: A running app is not paused when Any goes to the background (Low)

Status: OPEN. Identified: 2026-12-03. Effort: Small.

- Files: `ui/app/AppScreen.kt`
- The App screen never calls the WebView's `onPause` and `onResume`. WebView hides the page when Any leaves the screen, so timers slow down, but an app playing audio keeps playing. Found in the Phase 2 code review; not checked on a device.
- Possible direction: a lifecycle observer in the App screen that pauses and resumes the WebView. Decide first what an app should do in the background.
- Acceptance: a device test with an app that counts with `setInterval` shows the count stops while Any is in the background, and goes on when it returns.
