# Issues That Do Not Warrant a Fix

Issues here are real enough to record but not worth fixing now: the risk is low, the fix would add more complexity than it removes, or the behaviour is fine for this app. Each entry keeps its original number and says what would make it worth reopening.

Entry format:

```markdown
## Issue NN: Short problem statement

Status: NO FIX PLANNED. Identified: YYYY-MM-DD. Decided: YYYY-MM-DD.

- Files: paths
- The problem, and the risk in practice.
- Decision: why not, and what would change the decision. If there is a known fix, say what it is.
```

---

## Issue 9: The phone's autofill services see a typed key

Status: NO FIX PLANNED. Identified: 2026-12-01. Decided: 2026-12-01.

- Files: `MainActivity.kt`, `ui/provider/ProviderScreen.kt`
- The key field is a password field. As with any password field on Android, the phone's autofill service (Google's, or the user's password manager) gets the typed text, marked as sensitive, and may offer to save it. Accessibility services see only dots (issue 11).
- Decision: keep it. The human trusts their autofill service and wants to fill keys from a password manager such as 1Password. Blocking autofill would leave only pasting. Reopen if Any is meant for users who should not trust their autofill service. The fix then: set `importantForAutofill` to `noExcludeDescendants` on the activity's window, with a device test that `dumpsys autofill` shows no session for the key field.

## Issue 17: An app written to get around it can send data out over WebRTC

Status: NO FIX PLANNED. Identified: 2026-12-02. Decided: 2026-12-02.

- Files: `runtime/AppWebView.kt`
- WebRTC sends UDP, which the CSP, the interceptor, and the dead proxy all miss (spike, 2026-12-02). A document-start script removes the WebRTC APIs from the page and `srcdoc` frames, but not from a new `about:blank` frame or one filled with `document.write`. `window[0]` and `javascript:` URLs cannot be patched from JavaScript, and androidx.webkit 1.18 has no WebRTC setting. An app written on purpose to leak could send what it holds to a server of its choice. It never holds keys, which apps never see.
- Decision: accept it for now. Apps come from the owner, written by an LLM or imported from their own repos. Reopen before any public release, or when importing apps from others. The full fix is to run apps in a second APK with no `INTERNET` permission, so the operating system blocks every socket.

## Issue 20: An app written to get around it might send data out through DNS lookups

Status: NO FIX PLANNED. Identified: 2026-12-03. Decided: 2026-12-04.

- Files: `runtime/NetworkLock.kt`, `app/src/androidTest/kotlin/com/stungeye/any/AppNetworkTest.kt`
- A page could put data in a host name, such as `<link rel="dns-prefetch" href="https://<data>.example.com">`. CSP does not cover `dns-prefetch`. With the dead proxy set, WebView should leave lookups to the proxy, but nobody has checked. `AppNetworkTest` counts TCP connections, so it cannot see a lookup. An honest app has no reason to do this.
- Decision: do not check or fix it. Only an app written to leak would do this, and issue 17 already accepts that such an app can send data out over WebRTC, a wider channel. Reopen with issue 17. Its full fix, a second APK with no `INTERNET` permission, blocks DNS lookups too. To check it then: start the emulator with `emulator -tcpdump`, have an app prefetch a made-up host, and search the capture for the name.

## Issue 24: Saving grants drops fields this version does not know

Status: NO FIX PLANNED. Identified: 2026-12-04. Decided: 2026-12-04.

- Files: `apps/FileAppStore.kt`, `apps/AppGrants.kt`
- `grants.json` is read with `ignoreUnknownKeys`, but `updateGrants` writes back only the fields this version knows. If a newer version's file reaches an older one, the next model or host answer drops what the newer one added. A cloud restore cannot do this, because Android skips a backup from a newer version unless the app sets `restoreAnyVersion`, and Any does not. It takes installing an older build over a newer one, such as with `adb install -d`.
- Decision: accept the loss, and make it safe instead: a field added to grants later must default to the safe answer when it is missing (`docs/technical-details.md`, Persistence and backup), so a lost field asks the user again and never grants more. Reopen if Any sets `restoreAnyVersion`, or supports installing older versions. The fix then: keep the unknown fields of the grants and of each host as a `JsonObject`, and merge them back on write, with a test that a field survives `updateGrants`.
