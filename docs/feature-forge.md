# Feature Forge (building)

Build what the mind meld agreed, one phase or one mend brief at a time. The plan or brief is the contract; the code is the ground truth for how the change fits. The coding rules and the red/green loop are in `CLAUDE.md`.

## 1. Start

- **Plan:** read the Status and Handoff of `docs/PLAN.md`, then the current phase and the Open questions. Build only if the status allows it (see `CLAUDE.md`). Set it to `Phase N in progress`.
- **Brief:** read the issue entry, if there is one.

Then read the feature specs, the sections of `docs/technical-details.md`, the code, and the tests the work touches. Read `docs/no-fix-issues.md` if the work touches behaviour decided there.

Get the phase's decisions and approvals from the human now, not halfway through. If a gap could lead to the wrong change, ask before coding.

## 2. Build

1. **Tidy first:** run the change-cost check in `docs/tidying-code.md` on the code you are about to touch. Commit any tidying as `[tidy]` once it is green, before the behaviour work starts. "No signal" is a fine answer.
2. **Red/green** through the tasks, one small behaviour at a time.
3. **Keep the plan current:** tick each task when it is done. Put findings (measurements, surprises, evidence) under the phase.
4. **If the plan is wrong**, do not drift from it quietly. If only the how changes (files, order, approach), change the plan, add a line to the Progress log saying why, and tell the human. If the goal, the scope, or an acceptance check changes, stop and ask the human first. If only running code will settle it, suggest a spike (`docs/mind-meld.md`).

Log new bugs or debt you find in `docs/issues-and-fixes.md`. Do not fix them unless they block the phase.

## 3. Verify

- Run the checks in `CLAUDE.md` ("Verifying and reporting").
- Run the device tests with `.\tools\device.ps1 test` when screens, navigation, or anything a device test covers changed. It starts the emulator if needed (`docs/build-and-release.md`).
- **If a core rule was touched:** its tests must run and pass. If a device test cannot run, the work is blocked: do not commit it, and tell the human. Then have a subagent that did not write the code run `/code-review` on the uncommitted diff, new files included.
  - Tell the reviewer: do not edit the project, or open or copy git-ignored files. To try changes, copy only the files needed: tracked ones, and the new ones in the diff.
  - Fix the real findings test-first, and rerun the checks. If a fix changes how the core rule is kept, the reviewer checks that fix before the commit.
- Check the result against every task and acceptance check.
- Sanity-check nearby flows that are easy to break.

## 4. Commit the behaviour change

1. **Docs:** update every doc the change affected. In `docs/spec/`, remove *(planned)* from the rules this change built. For a plan, confirm finished tasks are ticked, add a Progress log line, update the Open questions, rewrite the Handoff for the next phase, and set the status to `Phase N awaiting review`.
2. **Close fixed issues:** move each entry to `docs/archive/issues/YYYY-MM-DD-issue-NN-short-name.md`, set its status to `FIXED YYYY-MM-DD`, and add a short summary of the repair and the files changed.
3. **Commit** the behaviour change with its tests and docs, locally (rules and prefixes in `CLAUDE.md`).

## 5. Tidy after

Run the tidy-after check in `docs/tidying-code.md` on the committed change. Tidy only what it finds, run the standard check again, and commit it as `[tidy]`, with the Handoff updated if the tidying changed anything it describes. If the check finds nothing, edit nothing and say so in the review. For a brief, one line in the report is enough.

**If the phase has checkpoints**, run steps 3 to 5 at the end of each one, on that checkpoint's change. Before the last checkpoint, keep the status at `Phase N in progress`, rewrite the Handoff for the next checkpoint, then stop and suggest a fresh session for it. Step 6 comes after the last checkpoint.

## 6. Review

1. **Report:** the commits, what changed, the spec diff, the tests added, the result of both tidy checks, any code review findings, the commands run and their results, what could not be checked, and any remaining risk. For a brief, a few lines: the commits, the tests added, the checks run, the tidy result, and what could not be checked.
2. **Demo:** install the debug build on the emulator, show a screenshot, and give one to three steps to try it on the phone. If the work has no visible result, show it working another way, such as sample output. For a brief, demo only a change the human can see on the device.
3. **Stop for their OK.** If they ask for changes, make them and review again.
4. **Record the OK:** for a plan, set the status to `ACCEPTED YYYY-MM-DD. Phase N+1 is next.` (keep the date the plan was accepted), add a Progress log line, and cut the phase's findings to the lines a later phase needs, so the next session can read the plan in one go (git history keeps the full text). Commit (`[docs] Approve Phase N`). After the last phase, go to step 7 instead.

If the session's context is large or the next phase is big, suggest a fresh session for it.

## 7. Finish a plan

When the human accepts the whole plan as done, first tidy the docs the plan changed, in a `[docs]` commit of its own:

- **Specs:** merge rules that phases added one at a time, put Decisions in date order, and update the roadmap and *(planned)* markers in `docs/spec/overview.md`. Split a spec that covers more than one thing (see Feature specs in `docs/mind-meld.md`).
- **Other docs:** cut one-off history and dated facts that will go stale, and check that what they say still matches the code.
- Show the human what was cut before committing.

Then set the plan's status to `COMPLETE YYYY-MM-DD`, move `docs/PLAN.md` to `docs/archive/plans/YYYY-MM-DD-short-name.md`, and commit (`[docs] Archive the <name> plan`). Delete its spike branches.

Then look back with the human: what slowed us down, and what could be better? "Nothing" is a fine answer.
