## Issue 29: Page dialogs do not name the app, so a page can pose as Any (Low)

Status: FIXED 2026-12-05. Identified: 2026-12-05. Effort: Small.

- Files: `ui/app/JsDialog.kt`
- `alert`, `confirm`, and `prompt` show with no title. The bridge's questions name the app; these do not. A page can `prompt("Your Claude key was rejected. Paste it again.")` and send the answer to any host it may reach. CSP allows inline script, so text an app writes into `innerHTML` could do the same.
- Possible direction: title each with the app's name, as browsers name the site ("Tally says").
- Acceptance: a Robolectric test that each page dialog shows the app's name.

### Repair

- `JsDialog` takes the app's name and shows "*name* says" as its title (`page_dialog_title`). `AppScreen` passes it.
- Tests: `alert_isTitledWithTheAppsName`, `confirm_isTitledWithTheAppsName`, and `prompt_isTitledWithTheAppsName` in `AppScreenTest`.
- Files: `ui/app/JsDialog.kt`, `ui/app/AppScreen.kt`, `app/src/main/res/values/strings.xml`.
