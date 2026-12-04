## Issue 18: A running app is not paused when Any goes to the background (Low)

Status: FIXED 2026-12-03. Identified: 2026-12-03. Effort: Small.

- Files: `ui/app/AppScreen.kt`
- The App screen never calls the WebView's `onPause` and `onResume`. WebView hides the page when Any leaves the screen, so timers slow down, but an app playing audio keeps playing. Found in the Phase 2 code review; not checked on a device.
- Possible direction: a lifecycle observer in the App screen that pauses and resumes the WebView. Decide first what an app should do in the background.
- Acceptance: a device test with an app that counts with `setInterval` shows the count stops while Any is in the background, and goes on when it returns.

### Repair

- `WebView.pauseApp` calls `onPause` and `pauseTimers`. `onPause` alone does not stop JavaScript. `resumeApp` undoes both.
- The App screen calls them when Any stops and starts, with `LifecycleEventEffect`. It uses stop rather than pause, so an app in split screen keeps running. It resumes the WebView before destroying it, because Back stops the screen first. Without that, timers stayed paused in every WebView, and `AppOriginTest` failed: the wipe of a deleted app's data stalled.
- Decided: an app pauses fully in the background. None of the owner's apps needs to run there.
- Audio does not stop. Checked on the emulator with a probe app; logged as issue 22.
- Files: `runtime/AppWebView.kt`, `ui/app/AppScreen.kt`, and the device test `RunAppTest`, which runs an app that ticks every 50 ms, sends Any to the background for 5 seconds, and finds a gap of at least 4 seconds between ticks. Before the fix the gap was 1 second, as the hidden page slowed its timers.
