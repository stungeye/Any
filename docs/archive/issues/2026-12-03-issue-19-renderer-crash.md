## Issue 19: A crashed page takes Any down with it (Medium)

Status: FIXED 2026-12-03. Identified: 2026-12-03. Effort: Small.

- Files: `runtime/AppWebView.kt`, `ui/app/`
- `AppWebViewClient` does not override `onRenderProcessGone`. If WebView's page renderer crashes or runs out of memory, for example in an app with a runaway loop that allocates, Android kills Any too. Lint's `MissingOnRenderProcessGone` (from androidx.webkit) found it in Phase 3; it is suppressed there until this is fixed.
- Possible direction: return `true`, destroy that WebView, and show the App screen in a new state such as "This app stopped." Phase 4 (errors) is a natural home.
- Acceptance: a device test that opens an app, then loads `chrome://crash` into its WebView, shows Any still running and the App screen saying the app stopped.

### Repair

- `AppWebViewClient.onRenderProcessGone` tells the page's listener and returns `true`, so Android no longer kills Any. The lint suppression is gone.
- `AppViewModel.onCrash` moves the App screen to `Stopped`, which says "This app stopped." The WebView leaves the screen and is destroyed. Opening the app again starts a new renderer.
- Files: `runtime/AppWebView.kt`, `runtime/PageEvents.kt`, `ui/app/AppViewModel.kt`, `ui/app/AppUiState.kt`, `ui/app/AppScreen.kt`, `app/src/main/res/values/strings.xml`, and the tests `AppViewModelTest`, `AppScreenTest`, and `AppErrorsTest` (device, loads `chrome://crash`).
