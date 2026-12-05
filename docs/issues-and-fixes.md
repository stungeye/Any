# Issue Log

Open issues only. Each entry gives just enough context to fix it without repeating the investigation. Fix one with a mend brief from `docs/mind-meld.md`, or schedule it in a plan.

Next issue number: 28. Numbers are never reused.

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

## Issue 27: The emulator boot wait fails in Windows PowerShell (Low)

Status: PLANNED (Phase 1). Identified: 2026-12-04. Effort: Small.

- Files: `docs/build-and-release.md` (Devices)
- Windows PowerShell 5.1 drops the double quotes inside the single-quoted `adb shell` script. While the emulator is still booting, `getprop` prints nothing, the test becomes `[ != 1 ]`, the shell prints `[: 1: unexpected operator`, and the command returns before Android has booted. Seen on 2026-12-04 when starting the emulator for Issue 25.
- Possible direction: a script with no inner double quotes, such as `while [ x$(getprop sys.boot_completed) != x1 ]; do sleep 2; done`. Try it from PowerShell 5.1 on an emulator that is still booting.
- Acceptance: run from PowerShell 5.1 right after `android emulator start`, the command returns only once `getprop sys.boot_completed` is `1`.
