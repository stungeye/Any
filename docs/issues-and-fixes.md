# Issue Log

Open issues only. Each entry gives just enough context to fix it without repeating the investigation. Fix one with a mend brief from `docs/mind-meld.md`, or schedule it in a plan.

Next issue number: 11. Numbers are never reused.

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

## Issue 10: A device test failed once on return to Settings (Low)

Status: OPEN. Identified: 2026-12-01. Effort: Small.

- Files: `app/src/androidTest/kotlin/com/stungeye/any/SettingsNavigationTest.kt`
- `addProvider_backArrow_returnsToSettings_andForgetsWhatWasTyped` failed once in a full `connectedDebugAndroidTest` run: "Providers" was found but "not displayed" right after the back arrow. It then passed 3 times alone and in the next full run. Settings starts over at Loading on each visit and reads on the IO dispatcher, which `waitForIdle` does not wait for.
- Possible direction: wait for the heading (`waitFor("Providers")`) before asserting, as the other tests do.
- Acceptance: the test passes in 10 full runs in a row.

## Issue 8: One failed disk read sets aside good settings (Low)

Status: OPEN. Identified: 2026-12-01. Effort: Small.

- Files: `llm/src/main/kotlin/com/stungeye/llm/SettingsFile.kt`
- `decode()` treats an `IOException` like a damaged file. If a read fails once, a good file is renamed and settings start empty. Providers added again get new IDs, so their old key files stay on disk, encrypted and unused. Found by reading, not seen.
- Possible direction: set the file aside only when its content is bad. Let an `IOException` reach the caller. A test now expects a file the disk cannot read to be set aside, so this changes a decision.
- Acceptance: a JVM test where a read fails once and the settings are there on the next read.
