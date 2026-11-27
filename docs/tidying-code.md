# Tidying Code

Tidying changes structure, never behaviour. It keeps the code in a state where the next change is easy: first make the change easy, then make the easy change.

Tidy code is code where a change touches few files, those files are easy to find, each piece can be read on its own, and tests say quickly whether something broke.

## When tidying is worth it

Tidy only when it pays. A tidying is worth doing only if at least one of these is true:

- **It makes known work easier:** a phase of the active plan or a logged issue. The change-cost check below decides this.
- **It removes dead weight:** unused code, resources, or dependencies.
- **It stops a bad pattern spreading:** it fixes a break from the conventions in `docs/technical-details.md` in code that new code is likely to copy.

Do not tidy for its own sake. If code works, reads clearly, and no known change needs it to be different, leave it alone, even if you would have written it another way. Reordering, renaming, or reshaping to taste is not tidying.

## Change-cost check

Use this to decide whether code is hard to change. Trace the change to the files, functions, and composables it will edit, and to the first test you will write. Then go through the signals. Each one that is true is a reason to tidy first, using the tidying beside it.

| Signal at the code the change will touch | Tidy first |
| --- | --- |
| The change must be made in two or more places that hold the same rule, so missing one would be a bug | Put the rule in one place, preferably a constant, or a property or function on the type that owns the data, before reaching for a new helper. Code that only looks alike is not this signal. Leave it until it has three copies and they clearly change together. |
| The first test cannot be a JVM test, because the logic sits in a composable or Activity | Move the logic into the ViewModel or a plain function |
| The first test cannot use a fake, because the code builds its own dependency or reads a global | Explicit parameters: pass the dependency in as an interface |
| The behaviour being changed has no test | Add a test that pins the current behaviour (before any other tidying) |
| The edit point is buried: a function longer than about 40 lines, or nested more than three levels deep | Guard clauses, extract helper |
| You must hop through three or more tiny functions to follow the edit point | One pile |
| The new code has no natural home: the file it belongs in already does an unrelated job | Move or split by feature (cohesion) |
| Names at the edit point do not say what they hold, so the task cannot be described clearly | Rename |

The line counts are rough guides, not hard limits.

Then decide:

- **No signal:** no tidy first. Write "Tidy first: none" in the plan or brief, so it is clear the check was done.
- **A signal, and the tidying is smaller than the change it helps:** tidy first, in its own commit.
- **A signal, but the tidying is as big as the change or bigger:** do not slip it in. Make it its own phase, or log it as an issue and ask the human.

## Tidy first, tidy after, tidy pass

- **Tidy first:** before a phase or fix, when the change-cost check finds a signal. In a plan, the mind meld records it on the phase's "Tidy first" line, and it is done before the phase's other tasks.
- **Tidy after:** once a change is green, check two things. Did this change leave duplication, dead code, or a break from the conventions? And does the next known change (the next phase, or an open issue in the same code) hit a signal here? Tidy only what one of those finds. Otherwise "Tidy after: none".
- **Tidy pass:** a planned sweep, written as a plan with `docs/mind-meld.md`. Survey the code and list candidates in a table: where, which tidying, the reason it is worth it (one of the three above, naming the signal or the known change), and the risk. Drop any candidate with no reason. The human picks which ones to do.

## Rules

- **Never change behaviour.** If a tidying would change what the app computes, shows, or stores, it is not a tidying. Stop and log it as an issue.
- **Green before and after.** Run the tests before you start. If the code has no test, add one that pins the current behaviour first.
- **Separate commits.** Tidyings go in `[tidy]` commits, never mixed with behaviour changes.
- **Small and focused.** Tidy what the check found, then stop. Do not chain tidyings without end.

## Tidyings

The sections below are the moves to choose from once a tidying is worth doing. They are not a checklist to apply everywhere.

### General

1. **Guard clauses:** replace nesting with early exits (`?: return`, `require`, `check`).
2. **Dead code:** delete unused code, resources, and dependencies. Do not comment them out.
3. **Normalize symmetries:** when one thing is done several ways, pick one and use it everywhere.
4. **Reading order:** put things in the order a reader needs them. Public API first, then private helpers. In a screen file: route, screen, sections, previews.
5. **Cohesion:** move code that changes together next to each other, in the same file or package.
6. **Explaining variables:** name a complex expression after what it means.
7. **Explaining constants:** name magic numbers and group related constants. User-facing text and content descriptions go in `strings.xml`.
8. **Explicit parameters:** pass in what a function reads from globals, singletons, or `CompositionLocal`s.
9. **Extract helper:** pull a coherent block into a well-named function, especially when the order of two calls matters.
10. **One pile:** if code has been split into vague little pieces, inline them back into one readable unit. Inline a helper that has only one or two callers and a name that says less than its body.
11. **Narrow visibility:** make things `private` or `internal` unless something outside needs them.
12. **Comments:** add one only for a non-obvious why. Delete comments that repeat the code. Turn a `TODO` into a logged issue or do it.

### Kotlin

- Prefer `val` and read-only types (`List`, not `MutableList`) in state and public APIs.
- Model a closed set of states with a sealed interface and an exhaustive `when` with no `else`.
- Replace `!!` with a guard, a default, or a type that cannot be null.
- Unwind nested scope functions (`let`, `also`, `apply`, `run`) into plain statements when they hurt reading.
- Use an extension function only where it reads naturally at the call site.

### Compose

- **Route and screen:** a stateful `XRoute` gets the ViewModel and collects its state; a stateless `XScreen` takes the `UiState` and event lambdas. Previews and UI tests use the stateless screen.
- **Modifier:** every reusable composable takes `modifier: Modifier = Modifier` as its first optional parameter and applies it once, to its root.
- **Hoist state** to the lowest common owner. Leaf composables do not reach for a ViewModel.
- **Previews** for each stateless screen, covering its main states.
- **No logic in composables** beyond layout decisions. Move formatting and branching on data into the ViewModel or a plain function, where a unit test can reach it.

### ViewModels and data

- One immutable `UiState` per screen, exposed as `StateFlow`. The `MutableStateFlow` stays private.
- No `Context`, `Resources`, or Compose types in a ViewModel. Map errors to string resource IDs in the UI layer.
- Dependencies come in through the constructor as interfaces. Pass in a `CoroutineDispatcher` where code switches dispatchers.
- Repositories own data access. ViewModels do not call the network or disk directly.

### Project and build

- Package by feature (`ui/<feature>/`, `data/<area>/`), not by type.
- Every dependency goes through `gradle/libs.versions.toml`. Remove ones nothing uses.
- Lint stays at zero issues. A `@Suppress` or lint `ignore` carries a comment saying why.
- No unused resources (lint's `UnusedResources`).

### Tests

- A test name states the behaviour: `refresh_withNetworkError_showsError`. Backtick names with spaces work in `app/src/test/` only, not in `androidTest`.
- One behaviour per test. Delete duplicate tests.
- Shared fakes and rules live in one place, not copied into each test file.
