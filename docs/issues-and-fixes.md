# Issue Log

Open issues only. Each entry gives just enough context to fix it without repeating the investigation. Fix one with a mend brief from `docs/mind-meld.md`, or schedule it in a plan.

Next issue number: 10. Numbers are never reused.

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

## Issue 9: The phone's autofill services see a typed key (Low)

Status: NEEDS DECISION. Identified: 2026-12-01. Effort: Small.

- Files: `MainActivity.kt`, `ui/provider/ProviderScreen.kt`
- The key field is a password field. As with any password field on Android, the phone's autofill service (Google's on the emulator, or the user's password manager) gets the typed text, marked as sensitive, and may offer to save it. `dumpsys autofill` on the emulator showed a session for the key field. Accessibility does not see the key.
- Possible direction: set `importantForAutofill` to `noExcludeDescendants` on the activity's window, so no autofill service sees any field in Any. The cost: a key can no longer be filled in from a password manager, only pasted.
- Acceptance: a device test that the key field is not important for autofill, and `dumpsys autofill` shows no session for it.

## Issue 8: One failed disk read sets aside good settings (Low)

Status: OPEN. Identified: 2026-12-01. Effort: Small.

- Files: `llm/src/main/kotlin/com/stungeye/llm/SettingsFile.kt`
- `decode()` treats an `IOException` like a damaged file. If a read fails once, a good file is renamed and settings start empty. Providers added again get new IDs, so their old key files stay on disk, encrypted and unused. Found by reading, not seen.
- Possible direction: set the file aside only when its content is bad. Let an `IOException` reach the caller. A test now expects a file the disk cannot read to be set aside, so this changes a decision.
- Acceptance: a JVM test where a read fails once and the settings are there on the next read.
