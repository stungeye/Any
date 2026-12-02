# Issue Log

Open issues only. Each entry gives just enough context to fix it without repeating the investigation. Fix one with a mend brief from `docs/mind-meld.md`, or schedule it in a plan.

Next issue number: 17. Numbers are never reused.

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

## Issue 16: A base URL with a bad port says it must start with https:// (Low)

Status: OPEN. Identified: 2026-12-02. Effort: Small.

- Files: `ui/provider/ProviderScreen.kt`, `app/src/main/res/values/strings.xml`, `llm/src/main/kotlin/com/stungeye/llm/Provider.kt`
- Every base URL that cannot be called gives `BASE_URL_NOT_HTTPS`, so the form says "Enter a full address that starts with https://". For `https://example.com:0/v1` or a host OkHttp rejects, the URL already starts with https://, so the hint points the wrong way. Found in the Phase 3 code review.
- Possible direction: a wider message, such as "Enter a full https:// address that can be called", or a new problem for a bad host or port.
- Acceptance: a Robolectric test that a base URL with port 0 shows a message that does not ask for https://.
