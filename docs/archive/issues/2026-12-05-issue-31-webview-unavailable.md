## Issue 31: Opening an app while WebView is missing or updating crashes Any (Low)

Status: FIXED 2026-12-05. Identified: 2026-12-05. Effort: Small.

- Files: `runtime/NetworkLock.kt`, `ui/app/AppViewModel.kt`, `ui/app/AppScreen.kt`
- `WebViewFeature` and `ProxyController` load the WebView provider, as does `WebView(context)`. Each throws `AndroidRuntimeException` while WebView is disabled or mid-update. `lock()` runs in a bare `viewModelScope.launch`, so the throw crashes Any. The delete path already catches this case.
- Not reproduced on a device.
- Possible direction: catch `RuntimeException` around `lock()` and treat it as `CannotKeepOffline`, or a new state. Do the same for the WebView constructor.
- Acceptance: an `AppViewModel` test with a `NetworkLock` that throws, ending in that state.

### Repair

- A new `AppUiState.WebViewUnavailable` says: "WebView is not available right now. It may be updating. Try again in a minute." `AppViewModel` catches a `RuntimeException` from `NetworkLock.lock()`, letting cancellation through, and shows it. `AppScreen`'s WebView factory catches the same from `newAppWebView`, tells the ViewModel (`onWebViewUnavailable`), and shows an empty view until the state changes. `WebViewNetworkLock`'s `lazy` runs again on the next open.
- `AppScreen` takes the WebView builder (`buildWebView`, `newAppWebView` by default), so a test can make it throw.
- Tests: `state_whenWebViewIsNotAvailable_saysSo` and `onWebViewUnavailable_whileRunning_saysSo` in `AppViewModelTest`; `appScreen_whenWebViewIsNotAvailable_saysToTryAgain` and `appScreen_whenTheWebViewCannotBeBuilt_saysWebViewIsUnavailable` in `AppScreenTest`. The last failed with the catch's call removed.
- Not checked: that the next open tries again rests on Kotlin's `lazy`, which runs its initializer again after it throws. No test covers it: a ViewModel test could not fail, since each open builds a new ViewModel, and `WebViewNetworkLock` calls WebView's static APIs. Not reproduced on a device with WebView disabled.
- Code review follow-ups: issue 45 (a half-built WebView is not destroyed) and issue 46 (an app named "Any").
- Files: `ui/app/AppUiState.kt`, `ui/app/AppViewModel.kt`, `ui/app/AppScreen.kt`, `app/src/main/res/values/strings.xml`.
