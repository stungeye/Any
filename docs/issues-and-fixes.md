# Issue Log

Open issues only. Each entry gives just enough context to fix it without repeating the investigation. Fix one with a mend brief from `docs/mind-meld.md`, or schedule it in a plan.

Next issue number: 55. Numbers are never reused.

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

## Issue 51: A hung device-test run waits silently until someone notices (Low)

Status: PLANNED (Phase 3). Identified: 2026-12-06. Effort: Small.

- Files: `tools/device.ps1` (`Invoke-DeviceTests`), `docs/build-and-release.md` (Gotchas).
- On 2026-12-06 the emulator's activity manager stopped answering. The `:llm` tests never launched, and `device.ps1 test` sat silent for about 10 minutes until the human noticed. `adb` still answered `getprop`, so the emulator looked up, but `am force-stop` hung. A cold boot (`device.ps1 restart`) fixed it. Gradle prints nothing while a module's tests run, so a hang looks like a slow run. Seen once.
- Possible direction: a Gotcha in `build-and-release.md` with the symptom and the fix, and one timeout on the whole run, well above a normal run's time (measure one first). On timeout, stop the run and say the emulator may be stuck and `device.ps1 restart` may fix it. Do not restart it unasked, since other sessions share the emulator. A watchdog that checks the activity manager while tests run is more than one hang is worth.
- Acceptance: the Gotcha is in `build-and-release.md`, and a run past the timeout stops with that message instead of waiting forever.
