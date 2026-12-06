# Plan: Generator

Status: Phase 1 awaiting review.

## Goal

Build roadmap step 4: the user describes an app and an LLM writes it. Then the user asks for changes, and fixes errors from the error bar, the same way. Each app keeps a short spec of itself that goes to the LLM with every request, and Any keeps the one previous version so a bad change can be undone.

## Constraints

- The generator calls a saved model through `:llm`'s `LlmClient`, which streams text. No tool calls: `:llm` does not change.
- The LLM writes the files of any app (`docs/spec/runtime.md`, Contracts): `app.json`, an `app.html` body fragment for shell version 1, and the new optional `spec.md`.
- A change or fix comes back as search/replace edits to `app.html`, plus the whole of `spec.md` and, if the name or description changed, `app.json`.
- "Check" means checks on the reply: it has every part, `app.json` parses with a name, `app.html` is a fragment under 1 MB, and each edit applies. Any does not run the app to test it. Runtime errors are fixed through Fix on the error bar.
- Generating keeps the app's saved data, its model, and its hosts. A new app starts with none, so its first LLM call asks for a model as today.
- A saved model's token limit is always sent, for generating too.
- Not in this plan: a hidden test run with automatic fixes, a full version history, editing `spec.md` in Any, tool calls in `:llm`, a prompt the user can edit, background work that survives Any being killed, Sync.

## Spec changes

- `docs/spec/generator.md` (new): making, changing, and fixing an app; undo; the checks; what the generating prompt tells the LLM about apps. Written now with every rule *(planned)*.
- `docs/spec/runtime.md`:
  - Contracts: an app may have a third file, `spec.md`. Import fetches it when the folder has one.
  - The error bar keeps up to 20 errors since it was last dismissed, each with its full stack, and gains Fix. Details still shows the first. Its 2026-12-03 decision is replaced.
  - The main screen gains a New app button, and the App screen's menu gains Change app and Undo last change.
  - Re-importing an app keeps the old version for Undo last change.
- `docs/spec/bridge.md`: App settings points to "About this app" in `generator.md`.
- `docs/spec/overview.md`: the roadmap's step 4 notes move into `generator.md` and `runtime.md`, leaving step 4 one line.

## Starting point

Kotlin paths are relative to `app/src/main/kotlin/com/stungeye/any/`.

- `apps/App.kt`: `App(info, html)`, `AppManifest` (the author's `app.json`), `AppInfo` (Any's copy), `SHELL_VERSION = 1`.
- `apps/AppStore.kt`, `apps/FileAppStore.kt`: an app is `filesDir/apps/<id>/` with `app.html`, `app.json`, and `grants.json`. Each file is written to a `.tmp` and moved into place, `app.html` first. `save` replaces; nothing keeps the old version.
- `apps/AppImporter.kt`: fetches `app.json` and `app.html`, reads at most 1 MB of each, rejects a whole page. Tests use `MockWebServer`.
- `runtime/AppPage.kt`: the shell, with the error hook that posts each error as JSON. `runtime/PageError.kt`: `parsePageError` keeps the message, the line and column in `app.html`, and only the names of the stack's frames.
- `ui/app/AppViewModel.kt`: `onError` keeps `PageErrors(first, count)`. `ui/app/ErrorBar.kt` shows it. The top-bar menu has App settings (`AppSettingsSheet.kt`).
- `ui/main/MainScreen.kt`: the top bar has Import and Settings icon buttons.
- `apps/SampleApps.kt` copies `app.json` and `app.html` of each sample in `assets/samples/` on first launch.
- `ui/model/TestSection.kt` maps each `LlmError` to words.
- Tests: `testing/FakeLlm.kt` and `testing/FakeAppStore.kt` (JVM); device tests such as `AppErrorsTest` and `RunAppTest`.

## How the generator talks to the LLM

The system prompt is an asset, `assets/generator/system.md`, so its wording can change without code. It tells the LLM:

- The app format: `app.json`, an `app.html` fragment with `header`, `main`, and `footer`, and `spec.md`.
- The page's limits: inline `<style>` and `<script>` only; no loads from elsewhere, frames, workers, forms that submit, `eval`, or links that leave. Keep data in `localStorage` or IndexedDB.
- Styling: Pico's classless build styles plain HTML; Any's colours are `--any-*` variables; light, dark, and font size follow the phone. Do not repeat the app's name.
- The bridge: `any.llm` and `any.fetch`, their options, and their error codes. Never name or suggest a model.
- Measure elapsed time from `Date.now()`, not by counting timer ticks: Any pauses timers in the background.
- Pause sound when the page is hidden (`visibilitychange`), because Any only mutes it.
- On a change, keep saved data readable: keep `localStorage` keys and formats, or move old data to the new form.
- `spec.md` is short (under about 40 lines): what the app is for, the data it keeps and where, and how it behaves.

The reply is tagged blocks, because HTML inside JSON needs escaping that LLMs get wrong:

```
<app-json>{ "name": "Pomodoro", "description": "A focus timer." }</app-json>
<spec-md>...</spec-md>
<app-html>...</app-html>
```

A change replaces `<app-html>` with any number of edits. Each `find` must match exactly once in the current `app.html`:

```
<edit><find>exact old text</find><replace>new text</replace></edit>
```

A request sends: the user's words; for a change, the current `app.json`, `spec.md` (if any), and `app.html`; for a fix, each error's message, place, and full stack too.

## Phases

### Phase 1: Make an app

Goal: the user types a description, picks a model, and gets a new app that opens.
Needs from the human: at the end, make two or three apps on the phone with a real model, including one that plays sound and one with a timer.
Core rules: *Each app runs in its own origin* (a new app gets `AppId.random()`: JVM test). *Each app that needs an LLM uses one saved model, which the user assigns* (a new app starts with no grants: JVM test). The network rules are unchanged; `AppNetworkTest` still runs.

#### Checkpoint 1a: Format, prompt, and the generator

- [x] Device test first, in `AppLifecycleTest` (new) or beside `RunAppTest`: an app's page sees `document.visibilityState` turn `hidden` when Any goes to the background, and `visible` when it comes back. If it fails, stop and decide with the human what the prompt says instead.
- [x] `apps/App.kt`, `FileAppStore`: `App` gains `spec: String?`, kept as `spec.md` in the app's folder, written before `app.json`. No `spec.md` reads as null. JVM tests first: round-trip, missing file, saving with null deletes an old one.
- [x] `apps/AppImporter.kt`: fetch `spec.md` too. Not found means none; over 100 KB fails the import. JVM tests first with `MockWebServer`.
- [x] `assets/samples/*/spec.md`: a spec for each of the six samples, in the form of the example in `generator.md`. `SampleApps` copies it. JVM test first in `SampleAppsTest`. Phones that already copied the samples do not get them.
- [x] `assets/generator/system.md`: the prompt above.
- [x] `generator/` (new package): `GeneratorReply` reads tagged blocks into a new app's files, or a check failure: a block missing, `app.json` without a name, a whole page, over 1 MB. JVM tests first, one per failure, plus text around the blocks and a `` ``` `` fence round them.
- [x] `generator/Generator.kt`: builds the request (system prompt, the user's words), streams the reply from `LlmClient` with progress, checks it, and saves a new app with `AppId.random()` and empty grants. A failed call, a reply cut off by the token limit, or a failed check saves nothing and says why. Cancelling saves nothing. JVM tests first with `FakeLlm` and `FakeAppStore`.

Findings:

- 2026-12-05: `RunAppTest.goingToTheBackground_hidesThePage_andComingBack_showsIt` passes on the emulator: the page sees `hidden` when Any stops and `visible` when it starts. The prompt keeps "pause sound on `visibilitychange`".
- An import whose `spec.md` is over 100 KB fails with its own message, "spec.md is over 100 KB." (`ImportProblem.SPEC_TOO_BIG`).
- `system.md` covers making an app only. Phase 2 adds the change reply (`<edit>` blocks) and "keep saved data readable", which only a change needs.
- `parseNewApp` also takes a code fence off the inside of a block, not just round the blocks: LLMs do both. A block starts at the last opening tag before its closing tag, so intro text that names a tag is not taken for the block. A blank block counts as missing. A guard test checks that `system.md` asks for each block the parser reads.
- `Generator.make` is a cold `Flow<MakeEvent>`: `Progress(characters)`, then `Made(info)` or `Failed(MakeFailure)`. `MakeFailure` is `CallFailed(error, providerMessage)`, `CutOff`, `Refused` (the provider stopped with `CONTENT_FILTER`), `BadReply(problem)`, or `NotSaved`. It is not built in `AnyApplication` yet; 1b wires it.
- Code review (a subagent, `/code-review` high): no problems with the core rules. Fixed test-first: a tag named before the blocks, refusals, blank blocks, a fence closing on the last line, and a `null` field in `app.json` (now read as left out, for imports too). The prompt now gives `any.fetch`'s plain result, the headers apps may not set, the time limits, and that the page may start again at any time. Logged as Issue 47: a generated `spec.md` has no size limit. Not fixed: an unreadable `spec.md` makes the app unreadable (rare, and not worth a rule).

#### Checkpoint 1b: The New app screen

- [x] `ui/generate/` (new): the route, a stateless screen, and a ViewModel. The screen has the description box, the model picker (starts on the default), and Make. While it runs: a progress line (about how many tokens have come, and the time taken) and Stop. The count is the characters received over 4, shown as "about", because `LlmClient` gives real token counts only at the end, and nothing while the model thinks. Back while running asks "Stop making this app?". The work runs in the ViewModel's scope, so it goes on in the background and through rotation. When done, the app opens in place of this screen. Robolectric tests first for each state: no saved models ("Add a model in Settings first."), ready, running, failed (the reason, the description kept), cut off ("The reply was cut off by the model's token limit. Raise it in Settings and try again.").
- [x] `ui/main/MainScreen.kt`: a "New app" floating button. `Navigation.kt`: a `NewApp` key. Device test: the button opens the screen, and Back returns to the list.
- [x] Docs: the Phase 1 rules in `generator.md` and `runtime.md` (New app, `spec.md`, its import) lose *(planned)*.

Findings:

- `GenerateViewModel` takes the `Generator` itself, not an interface: its tests build a real one over `FakeLlm` and `FakeAppStore`, as `GeneratorTest` does.
- The time is read from a `TimeSource` mark each second. JVM tests pass the test scheduler's time source, and build each ViewModel in a `ViewModelStore` that is cleared when the test body ends, or the running clock keeps `runTest` from ending.
- Back while making asks first; the back arrow and system Back go through `GenerateViewModel.back`. When idle, system Back leaves at once, so predictive Back still works.
- The made app's `OpenApp` replaces `NewApp` on the back stack (`replace` in `Navigation.kt`), so Back goes to the list. `MainRoute` asks `MainViewModel.refresh` each time it shows; `refresh` waits for the first list, so the samples are copied first.
- The New app button is a plain floating button with the label as its content description. An extended button's label did not reach its merged accessibility node, so TalkBack might not have read it.
- The `LlmError` words moved to `ui/common/LlmErrorText.kt` (a `[tidy]` first). Stop shows "Stopped. Nothing was saved." Each `ReplyProblem` has its own words.
- No core rule changed in 1b, so no code review was run; 1a's covered the generator.
- 2026-12-06, the human's check on the phone: four apps made with an OpenAI model at low effort, 2 to 6 cents each: a rhyming clock that calls `any.llm`, a "Don't Press" button with a synthesized siren, a landscape platformer level, and two-player Pong. None was reported broken. Read back from the phone: each `app.html` is 4 to 10 KB with a `spec.md` in the asked-for form. Games time frames from `requestAnimationFrame`'s timestamp and pause on `visibilitychange`; the siren stops when hidden; the clock maps every bridge error code to words, and its grant holds only the model the user picked. Three of the four restyle the frame `any.css` already makes: logged as Issue 48.

### Phase 2: Change an app, and undo

Goal: the user asks for a change from the App screen, sees it at once, and can undo it.
Needs from the human: at the end, change two apps on the phone, undo one, and check that saved data survives both.
Core rules: *Each app that needs an LLM uses one saved model* (a change keeps the app's grants: JVM test).

- [ ] `generator/Edits.kt`: applies edits to `app.html` all or none. An edit whose `find` matches no text or more than once fails, naming it. JVM tests first.
- [ ] `Generator`: a change sends the current files, reads edits, `spec-md`, and an optional `app-json`, and applies them. If any edit fails, it asks the LLM once more with what failed, then gives up and changes nothing. JVM tests first, including the retry and the give-up.
- [ ] `FileAppStore`: every save that replaces an app (change, fix, or re-import) first keeps the replaced files in `previous/`. `undo` puts them back and removes `previous/`. Saved data and grants are untouched. JVM tests first, including a crash halfway leaving a readable app.
- [ ] `ui/generate/`: the same screen as a change ("What should change?"), opened from Change app in the App screen's menu. When done, it goes back to the App screen, which loads the new version. Robolectric tests first.
- [ ] `ui/app/`: Undo last change in the menu, shown only when there is a previous version; it asks first, then reloads the page. App settings gains "About this app" with `spec.md`, selectable, hidden when there is none. Robolectric tests first; device test that undo reloads the old page.
- [ ] Docs: Phase 2 rules lose *(planned)*.

### Phase 3: Fix from the error bar

Goal: Fix on the error bar sends every error, with its full details, to the LLM to repair the app.
Needs from the human: at the end, break an app on the phone (ask for a change that throws) and fix it from the bar.
Core rules: none new.

- [ ] `runtime/PageError.kt`: `PageError` keeps the full stack, with each place turned into a line and column in `app.html` (places in Any's shell are marked as such). The bar's Details still shows the named frames only. JVM tests first in `PageErrorTest`.
- [ ] `ui/app/AppViewModel.kt`, `AppUiState.kt`: the bar keeps up to 20 errors since it was last dismissed, and counts them all. JVM tests first.
- [ ] `ui/app/ErrorBar.kt`: a Fix button opens the change screen with the errors attached, shown as "Fixing *n* errors", and an optional note. Robolectric tests first. Device test beside `AppErrorsTest`: Fix opens the screen.
- [ ] `Generator`: a fix sends each error's message, place, and stack with the files. JVM test first.
- [ ] Docs: Phase 3 rules lose *(planned)*; the plan is archived.

## Open questions

1. Decided 2026-12-05: check and fix means checks on the reply, plus a Fix button on the error bar. A hidden test run waits for a later plan.
2. Decided 2026-12-05: changes come back as search/replace edits. If one does not apply, Any asks the LLM once more with what failed, then gives up and changes nothing.
3. Decided 2026-12-05: the new-app and change screens have a model picker that starts on the default saved model. No new setting.
4. Decided 2026-12-05: Any keeps the one previous version. "Undo last change" puts it back and leaves saved data alone.
5. Decided 2026-12-05: generating has its own screen with progress and Stop. It goes on in the background; Back asks first; if Android kills Any, nothing is saved.
6. Decided 2026-12-05: a reply cut off by the token limit saves nothing and says to raise the limit in Settings. The saved limit is always sent.
7. Decided 2026-12-05: a device test checks `visibilitychange` as the first task of Phase 1, and stays as a guard.
8. Decided 2026-12-05: each app keeps a mini spec, `spec.md` in its folder, part of the app format so Sync and Claude Code can use it. The LLM writes it with a new app and rewrites it with each change; apps without one get one on their first change. It shows, read-only, in App settings.
9. Decided 2026-12-05: Fix opens the change screen with up to 20 errors attached and an optional note.
10. Decided 2026-12-05: every save that replaces an app, re-import included, keeps the previous version. One rule, and an import can break an app as well as a change can.
11. Decided 2026-12-05: progress shows tokens and time. Tokens are estimated from characters (`LlmClient` sends real counts only at the end), and thinking shows as time alone.
12. Decided 2026-12-05: after Make, the new app opens in place of the New app screen, so Back goes to the list.
13. Decided 2026-12-05: the six samples get a `spec.md` each in Phase 1, so they show "About this app" and serve as examples.

## Progress log

- 2026-12-05: planning rounds 1 to 4 answered. Plan accepted; `generator.md` written, and the planned changes to `runtime.md`, `bridge.md`, and `overview.md`.
- 2026-12-05: Checkpoint 1a is committed in three steps, not one: `spec.md` in the app format, then a `[tidy]` that moves the `app.json`, whole-page, and size checks out of `AppImporter` so the generator shares them, then the generator. The tidy has to sit between two behaviour changes.
- 2026-12-05: Checkpoint 1b is committed after two `[tidy]` commits (the LLM error words to `ui/common/`, and the good generator reply shared between tests). Phase 1 awaits the human's review, with apps made on the phone with a real model.

## Handoff

Phase 1 is built and awaits review. The human makes two or three apps on the phone with a real model, including one that plays sound and one with a timer. Record what they find under Phase 1, then follow `docs/feature-forge.md` step 6.4.

Next: Phase 2, Change an app. It builds on:

- `Generator.make` in `generator/Generator.kt`: a cold `Flow<MakeEvent>` of `Progress(characters)`, then `Made` or `Failed(MakeFailure)`. A change adds a second entry point with its own reply parser (`<edit>` blocks).
- `ui/generate/`: `GenerateViewModel`, `GenerateUiState`, and `GenerateScreen` for New app. The change screen reuses them, asking "What should change?", with the same model picker (Open question 3).
- `Navigation.kt`: `NewApp` gives way to the made app with `replace`. A change goes back to the App screen instead, which must load the new version.

Gotchas:

- `LlmClient` streams text only, with no thinking events, so a thinking model shows nothing but time for a while.
- A saved model's token limit is 16,000 unless changed. A whole app with thinking may run past it; the cut-off message covers that.
- A ViewModel test that leaves an app being made must clear the ViewModel (see `GenerateViewModelTest.runWithViewModels`), or `runTest` never ends.
- In Robolectric, `MainNavigationTest` needs a `waitForIdle` after tapping Make before the call starts.
- Error hook places: `parsePageError` today drops each frame's place. Phase 3 keeps them, turned into lines in `app.html`.
- In Git Bash, a quoted heredoc fed to Python still lost backslashes in this session (`\\n` became a newline). Use the Edit tool for text with backslashes.
