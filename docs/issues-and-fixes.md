# Issue Log

Open issues only. Each entry gives just enough context to fix it without repeating the investigation. Fix one with a mend brief from `docs/mind-meld.md`, or schedule it in a plan.

Next issue number: 8. Numbers are never reused.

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

## Issue 6: The launch window is always light (Low)

Status: OPEN. Identified: 2026-11-30. Effort: Small.

- Files: `app/src/main/res/values/themes.xml`
- `Theme.Any` extends `android:Theme.Material.Light.NoActionBar`, so the launch window may flash white in dark mode before Compose draws. Not checked on a device. Compose itself follows dark mode.
- Direction: use a day/night parent, or a dark theme in `values-night/`.
- Acceptance: in dark mode, a cold launch shows no light window.
