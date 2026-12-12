# Any: Agent Context

Write docs, commit messages, and user-facing text in plain language: short sentences, concrete words, no filler. Dates are `YYYY-MM-DD`.

Keep docs short enough for the human to read in one sitting. Each fact lives in one doc; others link to it. Cut before you add.

## Active work

If `docs/PLAN.md` exists, it is the active work and the working notes for it. Read its Status line and Handoff section first. The status says what to do:

- `DRAFT`: still being planned. Carry on with `docs/mind-meld.md`. Build nothing.
- `ACCEPTED` or `Phase N in progress`: follow `docs/feature-forge.md`.
- `Phase N awaiting review`: the human has not OK'd the phase. Ask for their review before anything else.

If it does not exist, there is no active work: plan new work with `docs/mind-meld.md`, or fix one logged issue or make one small change with a mend brief from the same doc.

If the human asks for something outside the active plan, ask whether it joins the plan or becomes a mend brief done before the plan goes on.

There is no NOTES.md in this project. Decisions in progress go in `docs/PLAN.md`. Lasting decisions go in the doc that owns the topic (see the doc map).

## How we write code

The goal is code that is simple, modular, testable, and easy for a person or an agent to understand and change.

- **Simple.** Build the smallest design that meets the goal. No speculative abstractions, layers, or options. Explicit beats clever.
- **Modular.** Each function, composable, and class has one job. Code that changes together lives together (package by feature).
- **Testable.** Logic lives in plain Kotlin and ViewModels, not in composables. Dependencies come in through the constructor as interfaces, so tests pass fakes. Composables take state and lambdas.
- **Understandable.** Names say what things are for. Comments explain only a non-obvious why. Follow the conventions in `docs/technical-details.md`.
- **In scope.** Change only what the task needs. Log anything else you notice in `docs/issues-and-fixes.md` instead of fixing it in passing.
- **Backslashes.** Write text that holds backslashes (`\n`, regex, escaped JSON) with the Write or Edit tool. A Git Bash heredoc fed to a script turns `\n` into a real line break.

### Red/green TDD

Every behaviour change starts with a failing test. Spikes are the one exception (see `docs/mind-meld.md`).

1. Write the narrowest test for the next small behaviour.
2. Run it and confirm it fails for the expected reason.
3. Make the smallest change that passes it.
4. Re-run the relevant tests. Tidy only once green.

Use the lightest test that gives confidence:

- JVM unit tests (`app/src/test/`) for logic, mapping, and ViewModels (fakes, `runTest`, a main-dispatcher rule).
- Robolectric tests (`app/src/test/`) for the behaviour of a stateless screen, with `createComposeRule()`. They run on the JVM, with no device.
- Device tests (`app/src/androidTest/`) for navigation, app launch, and anything that needs real Android. Run them with `.\tools\device.ps1 test`, which starts the emulator if needed (`docs/build-and-release.md`).
- Core rules: each core rule in `docs/spec/overview.md` that the work touches needs an automated test that fails if the rule is broken. Where a JVM test cannot prove it (the WebView, key storage, real networking), that is a device test in `app/src/androidTest/`. These tests must run. If they cannot, the work is not done.
- A manual device check only where automation is not practical. Say so, and say what you checked instead.

### Tidying

Tidy only when `docs/tidying-code.md` says it pays, never for taste. Structure changes and behaviour changes never share a commit.

### Verifying and reporting

Before calling work done, run the focused tests, then the standard check in `docs/build-and-release.md`. Report what ran, what passed, and what could not be checked.

## Commits

Commit each step locally as soon as it is green, so tidyings and behaviour changes stay in separate commits. A step is one tidying, or the behaviour change for a phase, checkpoint, or brief together with its tests, docs, and plan updates. Never push. The human's OK at the end of a phase or brief covers all of its commits, and pushing is their call. If they ask for changes, make them before going on. Start each message with a prefix:

- `[feature]` new behaviour, for example `[feature] Phase 2: Item list screen`
- `[fix]` an issue repair, for example `[fix] Issue 4: Crash on empty list`
- `[tidy]` structure only
- `[build]` dependencies, toolchain, Gradle
- `[docs]` docs or plans only
- `[spike]` throwaway experiments, on a spike branch only
- `[release]` version bump and release prep

## Doc map

Read a doc when the task needs it. When a change alters something a doc describes, update that doc in the same commit.

- `README.md`: a short intro, the screens and stack, and where the code lives. For people new to the project.
- `docs/spec/overview.md`: what Any does and why, its core rules, and the roadmap. Read before planning.
- `docs/spec/<feature>.md`: what one feature does and why. Read the ones the work touches.
- `docs/technical-details.md`: hard constraints, architecture, and Kotlin/Android conventions. Read before writing or changing code.
- `docs/build-and-release.md`: commands (PowerShell), toolchain, devices, gotchas, signing, release, and the smoke test. Read before building, testing, upgrading, or releasing.
- `docs/shared-repo-guide.md`: how Claude Code writes apps in a shared repo. A copy is that repo's `CLAUDE.md`. Read when changing the app format, the generator prompt's sections, or Sync's rules.
- `docs/PLAN.md`: the active plan. Only exists while work is in progress.
- `docs/issues-and-fixes.md`: open issues. Read when fixing or logging one.
- `docs/no-fix-issues.md`: issues decided as not worth fixing. Read when work touches that behaviour.
- `docs/mind-meld.md`: how the human and agent agree on what to build: a plan or a mend brief.
- `docs/feature-forge.md`: how to build it: phases, end-of-phase steps, closing issues, archiving.
- `docs/tidying-code.md`: structure-only changes, tailored to Kotlin and Compose.
- `docs/archive/plans/` and `docs/archive/issues/`: finished plans and fixed issues. Read only for the history of a decision.
