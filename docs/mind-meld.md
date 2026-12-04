# Mind Meld (planning)

Make sure the human and the agent understand the work the same way before any code changes. While planning, read code and run read-only checks, but change nothing except the draft plan. If only running code can answer a question, use a spike (see Spikes).

Pick the size:

- **Plan** (`docs/PLAN.md`): a feature, anything that needs more than one behaviour commit, a release, or a tidy pass.
- **Mend brief** (in chat): one logged issue or one small change that fits in one behaviour commit. Tidy commits do not count.

A mend becomes a plan when the fix needs a pattern the code does not have yet, reaches state shared beyond its feature (globals, other screens, shared tests), or is the third open or recently fixed issue in the same files. Say so in the brief and ask. If you are not sure, ask.

## 1. Listen and explore

Take in what the human wants. Read `docs/spec/overview.md`, then the feature specs, code, and docs the work touches. Do not propose a solution yet.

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
- Point out when answers conflict with each other, with a rule in `docs/spec/`, with a constraint in `docs/technical-details.md`, or with a decision in `docs/no-fix-issues.md`.

Topics to draw from. Pick the ones that apply; this is not a questionnaire.

- **Spec:** who it serves, and which rules in `docs/spec/` it adds or changes.
- **Done:** what the human will see on the device that tells them it works.
- **Screen states:** loading, empty, error, partly loaded, very long text or lists.
- **Android life:** rotation, dark theme, back, the app being killed in the background and restored, first launch, offline, a permission denied.
- **Data:** what is stored and where, whether it should survive a reinstall or move with a backup, whether it is sensitive.
- **Text and access:** wording, content descriptions, large fonts, TalkBack. Re-read any existing message that will show at different times after the change.
- **Hard to undo:** stored data formats, the app ID, anything that ships to Play.
- **Checking:** which checks need a device or the human.

## 3. Play it back

For a mend brief, skip this step and write the brief (4b). The brief is the play-back.

For a plan, start `docs/PLAN.md` from the skeleton in 4a after the first round of answers, with status `DRAFT`. Write its Goal, Constraints, and Spec changes. Put the gaps (anything still unanswered, each with a suggested answer) in Open questions, and where planning stands in Handoff. Update it after each round. Commit it (`[docs] Draft the <name> plan`) before a spike or a handoff, so planning can continue in a fresh session.

Repeat steps 2 and 3 until the gaps are closed and the human confirms ("mind meld confirmed"). Then finish the plan.

## 4a. Write the plan

Fill in the rest of the draft from this skeleton. Leave out sections that add nothing.

```markdown
# Plan: <name>

Status: DRAFT YYYY-MM-DD.

## Goal
What is being built and why, in one or two sentences.

## Constraints
Hard limits, and what this plan will not do.

## Spec changes
The rules this plan adds to or changes in `docs/spec/`, by file.

## Starting point
A short snapshot of the relevant code as it is today: files, types, tests.

## Phases

### Phase 1: <name>
Goal: one line.
Needs from the human: decisions, device checks, approvals. Asked at the start of the phase.
Core rules: none, or each core rule this phase touches and the test that proves it.
- [ ] Task naming the files, the test to write first, and a falsifiable acceptance check.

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
- Each phase fits in one agent session, end-of-phase steps included. As a guide, nine tasks with screens, device tests, and a sample nearly filled a 400K-token session. When a phase is bigger but the human has nothing to review partway through, split it with checkpoints, not more phases: `#### Checkpoint 2a: <name>` headings over its tasks. Each checkpoint ends green and committed, and a fresh session takes the next one (`docs/feature-forge.md`).
- Do not plan tidying inside a phase. The build runs those checks on the code as it is then. Plan tidying only as a phase of its own.
- Each issue a phase fixes is named in the phase and marked `PLANNED (Phase N)` in `docs/issues-and-fixes.md`.

When the plan is written, ask the human to review it. Once accepted, set its status to `ACCEPTED YYYY-MM-DD. Phase 1 is next.` and write its spec changes into `docs/spec/`, marked *(planned)*. Commit the plan and spec together (`[docs] Plan <name>`) and suggest a fresh session to start Phase 1. The Handoff section carries the context over.

### Feature specs

The first plan that touches a feature writes its spec, `docs/spec/<feature>.md`, and lists it in `docs/spec/overview.md`. A spec says what the feature does and why, not how the code does it. Keep it under about 80 lines. Past that, cut repeats and leftovers first. Split it only if it covers more than one feature or reader. Leave out empty sections:

```markdown
# Spec: <feature>

## Purpose
A few lines of "As a <user, app, or tool>, I want <thing>, so that <reason>."

## Behaviour
- One checkable rule per line, edge cases included. Unbuilt rules end in *(planned)*.

## Contracts
APIs and formats that other code, apps, or tools depend on, with a short example.

## Decisions
- YYYY-MM-DD: a behaviour choice and why.
```

## 4b. Write a mend brief

For one issue or small change, give the human:

- **Problem:** the issue number (if any) and what is wrong.
- **Change:** what will change and what stays out of scope. Then the fit: where the change lives, the existing pattern it follows (name a file or a section of `docs/technical-details.md`), and what else in the system it reaches. The issue's possible direction is a guess, not the answer. Add any rule in `docs/spec/` it adds or changes.
- **Proof:** the failing test to write first (or why one is not practical), and the checks that prove the fix, including the test for any core rule it touches.
- **Gaps:** anything still unanswered, each with a suggested answer. Leave out if none.

The human's "make it so" is the only confirmation a brief needs. If they correct it, revise it and show it again. Start only after "make it so". Then follow `docs/feature-forge.md`.

## Spikes

A spike is throwaway code that answers one question by running it, such as "does each app get its own origin in the WebView?" Use one while planning, or during a phase when a surprise makes the plan doubtful.

1. Agree the question and a time limit with the human.
2. Start from a clean tree: commit the draft plan, or stash the phase's work (`git stash -u`). Then branch: `git switch -c spike/<name> main`.
3. Write whatever answers the question. No tests, conventions, or tidying needed. Commit it as `[spike]`.
4. Switch back to `main`, restore any stash, and write the answer and its evidence in the plan (in the brief, if there is no plan). Name the branch.

Never merge a spike. Build the real thing test-first. Delete the branch when the plan or brief is finished.
