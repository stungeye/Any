# Issue Log

Open issues only. Each entry gives just enough context to fix it without repeating the investigation. Fix one with a mend brief from `docs/mind-meld.md`, or schedule it in a plan.

Next issue number: 47. Numbers are never reused.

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

## Issue 46: An app named "Any" gets page dialogs titled "Any says" (Low)

Status: NEEDS DECISION. Identified: 2026-12-05. Effort: Small.

- Files: `ui/app/JsDialog.kt`, `apps/AppImporter.kt`
- Page dialogs are titled "*name* says" (issue 29), and the name comes from the app's own `app.json`. An imported app named "Any", or "Any settings", can still pose as Any.
- Found by the Phase 1 code review of the review fixes plan.
- Possible direction: accept it and say so in `docs/spec/runtime.md`, or add something a page cannot set, such as a mark beside the title.
- Acceptance: the human decides; if fixed, a Robolectric test that an app named "Any" cannot get a dialog that reads as Any's.

## Issue 45: A WebView that throws partway through being set up is never destroyed (Low)

Status: OPEN. Identified: 2026-12-05. Effort: Small.

- Files: `runtime/AppWebView.kt`, `ui/app/AppScreen.kt`
- `newAppWebView` builds the WebView, then calls `addDocumentStartJavaScript`, `CookieManager`, and `addWebMessageListener`. If one of those throws, the screen shows "WebView is not available" (issue 31), but the half-built WebView is never destroyed, since the factory returns a plain view and `onRelease` destroys only a WebView.
- Unlikely: once `WebView(context)` succeeds, WebView is loaded.
- Possible direction: in `newAppWebView`, destroy the WebView and rethrow if setting it up throws.
- Acceptance: a test that a WebView whose setup throws is destroyed.
