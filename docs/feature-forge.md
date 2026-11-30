# Feature Forge (building)

Build what the mind meld agreed, one phase or one mend brief at a time. The plan or brief is the contract; the code is the ground truth for how the change fits. The coding rules and the red/green loop are in `CLAUDE.md`.

## 1. Start

- **Plan:** read the Handoff section of `docs/PLAN.md`, then the current phase and the Open questions.
- **Brief:** read the issue entry, if there is one.

Then read the feature specs, the sections of `docs/technical-details.md`, the code, and the tests the work touches. Read `docs/no-fix-issues.md` if the work touches behaviour decided there.

Get the phase's decisions and approvals from the human now, not halfway through. If a gap could lead to the wrong change, ask before coding.

## 2. Build

1. **Tidy first:** re-run the change-cost check in `docs/tidying-code.md` on the code you are about to touch, even if the plan or brief says "none". Earlier phases may have changed the code. If the result differs from the plan or brief, tell the human and update the plan. Commit any tidying as `[tidy]` once it is green, before the behaviour work starts.
2. **Red/green** through the tasks, one small behaviour at a time.
3. **Keep the plan current:** tick each task when it is done. Put findings (measurements, surprises, evidence) under the phase.
4. **If the plan is wrong**, do not drift from it quietly. If only the how changes (files, order, approach), change the plan, add a line to the Progress log saying why, and tell the human. If the goal, the scope, or an acceptance check changes, stop and ask the human first.

Log new bugs or debt you find in `docs/issues-and-fixes.md`. Do not fix them unless they block the phase.

## 3. Verify

- Run the checks in `CLAUDE.md` ("Verifying and reporting").
- Run `connectedDebugAndroidTest` when screens or navigation changed and a device is available. If none is, say so.
- Check the result against every task and acceptance check.
- Sanity-check nearby flows that are easy to break.

## 4. Commit the behaviour change

1. **Docs:** update every doc the change affected. In `docs/spec/`, remove *(planned)* from the rules this change built. For a plan, confirm finished tasks are ticked, add a Progress log line, update the Open questions, and rewrite the Handoff for the next phase.
2. **Close fixed issues:** move each entry to `docs/archive/issues/YYYY-MM-DD-issue-NN-short-name.md`, set its status to `FIXED YYYY-MM-DD`, and add a short summary of the repair and the files changed.
3. **Commit** the behaviour change with its tests and docs, locally (rules and prefixes in `CLAUDE.md`).

## 5. Tidy after

Run the tidy-after check in `docs/tidying-code.md` on the committed change. Tidy only what it finds, run the standard check again, and commit it as `[tidy]`. Record the result on the phase's "Tidy after" line, and update the Handoff if the tidying changed anything it describes. If the check finds nothing, make no commit and say so in the review.

## 6. Review

Tell the human the commits, what changed, the spec diff, the tests added, the commands run and their results, what could not be checked, and any remaining risk. Stop for their OK. If they ask for changes, make them and review again.

If the session's context is large or the next phase is big, suggest a fresh session for it.

## 7. Finish a plan

When the human accepts the whole plan as done, set its status to `COMPLETE YYYY-MM-DD`, move `docs/PLAN.md` to `docs/archive/plans/YYYY-MM-DD-short-name.md`, and commit (`[docs] Archive the <name> plan`).
