# Issue Log

Open issues only. Each entry gives just enough context to fix it without repeating the investigation. Fix one with a mend brief from `docs/mind-meld.md`, or schedule it in a plan.

Next issue number: 62. Numbers are never reused.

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

## Issue 60: The shared repo cannot be seen or removed while the LLM settings cannot be read (Low)

Status: NEEDS DECISION. Identified: 2026-12-12. Effort: Small.

- Files: `ui/settings/SettingsViewModel.kt`, `ui/settings/SettingsScreen.kt`
- If the disk cannot read `llm/settings.json`, Settings shows only "Settings could not be read." The Shared repo row is hidden too, though it is stored apart.
- Possible direction: show the row under the message. Or accept it, since it is rare and the next visit tries again.
- Acceptance: with a failed read, Settings shows the message and the Shared repo row, with a JVM and a Robolectric test.

## Issue 61: The provider form's Back comment is wrong, and its busy test skips the text fields (Low)

Status: OPEN. Identified: 2026-12-12. Effort: Small.

- Files: `ui/provider/ProviderScreen.kt`, `app/src/test/kotlin/com/stungeye/any/ui/provider/ProviderScreenTest.kt`, `app/src/test/kotlin/com/stungeye/any/MainNavigationTest.kt`
- The comment says leaving would cancel the save. It would not: the save runs in `NonCancellable`. Someone could remove that as not needed. Also, `providerScreen_whileBusy_cannotBeLeftOrChanged` passes with the text fields left on.
- Possible direction: copy the comment and the field checks from `ui/sharedrepo/`.
- Acceptance: the comment is right, and the test fails if a field is on while busy.
