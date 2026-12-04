## Issue 21: The main screen uses a deprecated `ListItem` (Low)

Status: FIXED 2026-12-04. Identified: 2026-12-03. Effort: Small.

- Files: `ui/main/MainScreen.kt`
- The Kotlin compiler warns that the `ListItem` overload with `headlineContent` is deprecated, in favour of one where the headline is a trailing `content` lambda. Seen while building Phase 4; the warning was there before it. It does not fail the build, but a later Compose release may remove the overload.
- Possible direction: move to the new overload. Check the row still shows the name and the description.
- Acceptance: the build has no deprecation warning, and `MainScreenTest` passes.

### Repair

- `AppRow` passes the app name as the trailing `content` lambda, the form material3's own replacement hint gives and that `ProviderRow` and `ModelRow` in `ui/settings/SettingsScreen.kt` already use. The merged semantics, the click, the description, and the row menu are unchanged.
- Decided: not the `ListItem` overload that takes `onClick`. It is stable, but it changes how a row responds to a press and maybe what TalkBack reads, and the settings rows would need to move with it.
- Checked: `compileDebugKotlin` gives no warnings, `MainScreenTest` passes, and so do `standardCheck` and the device tests.
- Files: `ui/main/MainScreen.kt`.
