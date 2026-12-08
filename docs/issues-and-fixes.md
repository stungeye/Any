# Issue Log

Open issues only. Each entry gives just enough context to fix it without repeating the investigation. Fix one with a mend brief from `docs/mind-meld.md`, or schedule it in a plan.

Next issue number: 56. Numbers are never reused.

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

## Issue 55: The shared emulator breaks during device tests now and then (Low)

Status: PLANNED (Phase 1). Identified: 2026-12-07. Effort: Medium.

- Files: `tools/device.ps1`, `docs/build-and-release.md` (Devices), the AVD.
- Seen at least five times from 2026-12-04 to 2026-12-07: the emulator slowed to a crawl (Issue 25, and once in the generator plan), its `system_server` died, or its activity manager stopped answering (Issue 51, and once more). A cold boot fixed it each time. On 2026-12-07, after 10 hours up, Android's watchdog killed `system_server` mid-run: the window manager and display thread were blocked for 72 s during `NewAppTest`, while the low-memory killer was killing Google apps.
- It is not just age. The same evening, 17 minutes after a cold boot and four runs in, `system_server` crashed mid-run again. The run before that one failed 7 tests with "Failed to inject touch input" (6 in `AppDialogsTest`, 1 in `AppNetworkTest`) that pass on other runs. Just before the first, androidx's `EmptyActivity` came to the front over the app. Not proven to be the emulator's fault.
- The tests run on `Medium_Phone_API_36.1`: a Play Store image, 3 GB of RAM, host GPU, snapshot starts, and shared with demos. Since Phase 3 of the generator follow-ups plan, `device.ps1 test` finds a stuck or crashed emulator and cold-boots it, so this now costs a retry, not a human.
- Possible direction: a spike with a test-only AVD that `test` uses: a `google_apis` or ATD image (no Play Store), 4 GB or more of RAM, and a cold boot each start. Check that WebView, the Keystore, and every device test still work, and count crashes over a day of runs against the shared one. Each emulator costs gigabytes of memory, so two may not run at once (the reliable device runs plan chose one shared emulator for that reason).
- Acceptance: device tests run 20 times in a row with no emulator crash, hang, or crawl, or the spike shows a test-only emulator does not help.
