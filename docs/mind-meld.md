# Mind Meld (planning)

Make sure the human and the agent understand the work the same way before any code changes. While planning, read code and run read-only checks, but change nothing.

Pick the size:

- **Plan** (`docs/PLAN.md`): a feature, anything that needs more than one commit, a release, or a tidy pass.
- **Mend brief** (in chat): one logged issue or one small change that fits in a single commit.

If you are not sure, ask.

## 1. Listen and explore

Take in what the human wants. Read the code and docs it touches. Do not propose a solution yet.

## 2. Light grilling

Help the human work out what they really want, and remove ambiguity before it reaches the plan. Light means a few short rounds, not an interrogation. A mend brief may need one round or none.

How to ask:

- Ask in rounds of three to five questions, the ones whose answers would change the plan most first.
- Give each question a suggested answer, so the human can agree or correct it quickly.
- Do not ask what the code or docs can answer. Look it up and state what you found.
- Stop when the answers stop changing the plan.

How to push, gently:

- Ask once for the problem behind the request: what gets easier, and for whom?
- Turn vague words ("fast", "clean", "handle errors") into checks you could see on a device or in a test.
- Offer a smaller version when one would meet the goal. Ask what can wait for a later plan.
- Point out when answers conflict with each other, with a constraint in `docs/technical-details.md`, or with a decision in `docs/no-fix-issues.md`.

Topics to draw from. Pick the ones that apply; this is not a questionnaire.

- **Who and why:** who uses it, what they do today, what problem goes away.
- **Done:** what the human will see on the device that tells them it works.
- **Screen states:** loading, empty, error, partly loaded, very long text or lists.
- **Android life:** rotation, dark theme, back, the app being killed in the background and restored, first launch, offline, a permission denied.
- **Data:** what is stored and where, whether it should survive a reinstall or move with a backup, whether it is sensitive.
- **Text and access:** wording, content descriptions, large fonts, TalkBack.
- **Hard to undo:** stored data formats, the app ID, anything that ships to Play.
- **Checking:** which checks need a device or the human.

## 3. Play it back

For a mend brief, skip this step and write the brief (4b). The brief is the play-back.

For a plan, summarize:

- **North Star:** the single main goal.
- **Constraints:** hard limits and non-negotiables.
- **Out of scope:** what this work will not do.
- **Gaps:** anything still unanswered, each with a suggested answer.

Repeat steps 2 and 3 until the gaps are closed and the human confirms ("mind meld confirmed"). Then write the plan.

## 4a. Write the plan

Write `docs/PLAN.md` from this skeleton. Leave out sections that add nothing.

```markdown
# Plan: <name>

Status: ACCEPTED YYYY-MM-DD. Phase 1 is next.

## Goal
What is being built and why, in one or two sentences.

## Constraints
Architecture rules, compatibility limits, out-of-scope items that need defending.

## Starting point
A short snapshot of the relevant code as it is today: files, types, tests.

## Phases

### Phase 1: <name>
Goal: one line.
Needs from the human: decisions, device checks, approvals. Asked at the start of the phase.
Tidy first: none, or the signal found and the tidying that fixes it.
- [ ] Task naming the files, the test to write first, and a falsifiable acceptance check.
Tidy after: none, or what to tidy and the known change it makes easier.

## Open questions
1. Open: question. Suggested: answer.
2. Decided YYYY-MM-DD: answer, and why.

## Progress log
- YYYY-MM-DD: one line per milestone or decision. Commit hashes stay in git.

## Handoff
Current state, decisions so far and why, gotchas, and the exact first step of the next phase. Written so a fresh session with no chat history can continue.
```

Phase rules:

- Each phase ends in a working, tested state that can be committed and reviewed in one sitting. A small plan can be one phase.
- For each phase, run the change-cost check in `docs/tidying-code.md` on the code the phase will touch. A signal goes on the phase's "Tidy first" line. If a later phase will hit code this phase leaves awkward, put that on its "Tidy after" line. Otherwise write "none", so it is clear the check was done.
- Each issue a phase fixes is named in the phase and marked `PLANNED (Phase N)` in `docs/issues-and-fixes.md`.

When the plan is written, ask the human to review it. Once accepted, commit it (`[docs] Plan <name>`) and suggest a fresh session to start Phase 1. The Handoff section carries the context over.

## 4b. Write a mend brief

For one issue or small change, give the human:

- **Target:** the issue number (if any) and the problem.
- **Boundary:** what will change and what stays out of scope.
- **Acceptance:** specific checks that prove the fix.
- **Test plan:** the failing test to write first, or why one is not practical.
- **Tidy:** none, or the signal the change-cost check found and the tidying that fixes it.
- **Gaps:** anything still unanswered, each with a suggested answer. Leave out if none.

The human's "make it so" is the only confirmation a brief needs. If they correct it, revise it and show it again. Start only after "make it so". Then follow `docs/feature-forge.md`.
