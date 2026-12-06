# Issue Log

Open issues only. Each entry gives just enough context to fix it without repeating the investigation. Fix one with a mend brief from `docs/mind-meld.md`, or schedule it in a plan.

Next issue number: 49. Numbers are never reused.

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
