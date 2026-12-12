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

- Files: `MainActivity.kt`, `ui/common/KeyField.kt`
- The key field, also used for the shared repo's token, is a password field. As with any password field on Android, the phone's autofill service (Google's, or the user's password manager) gets the typed text, marked as sensitive, and may offer to save it. Accessibility services see only dots (issue 11).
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

## Issue 26: Some addresses that reach the phone itself are not blocked

Status: NO FIX PLANNED. Identified: 2026-12-05. Decided: 2026-12-05.

- Files: `runtime/BridgeHttp.kt` (`isNotThisDevice`, `ipv4Inside`)
- `isNotThisDevice` finds the phone's own addresses through `NetworkInterface`, which lists unicast addresses only. While the phone is a hotspot, Linux also gives it the subnet-router anycast address of each IPv6 prefix it serves (the prefix with the last 64 bits zero). That address looks public, so even an unmarked host resolving to it passes. Also, `ipv4Inside` does not read the local NAT64 prefix `64:ff9b:1::/48` or a network's own NAT64 prefix, so a marked host can reach the phone's own IPv4 in those forms, if a translator on the LAN sends the traffic back. Untested: nobody has checked that the phone answers TCP on the anycast address.
- Risk: calls are HTTPS only, with certificates always checked. A service on the phone has no trusted certificate for the app's host, so the handshake fails before any request is sent. An app can still tell an open port (`failed`) from a closed one (`offline`), so it can scan the phone's ports. Only services listening on all addresses answer, and every device on the hotspot can reach those anyway.
- Decision: accept it. A test needs a fake for `NetworkInterface` and a check on a phone with its hotspot on, which costs more than a port scan is worth. Reopen if the bridge ever allows plain HTTP, or trusts certificates the user installed: then an app could send requests to the phone's services and read the answers. The fix then: also block an IPv6 address with the last 64 bits zero whose prefix matches one of the phone's own (`InterfaceAddress.networkPrefixLength`), and check the phone's own IPv4 inside `64:ff9b:1::/48` and the network's NAT64 prefix. Test that a marked and an unmarked host at the anycast address get `private-address`.

## Issue 30: A huge bridge or error message can run Any out of memory

Status: NO FIX PLANNED. Identified: 2026-12-05. Decided: 2026-12-05.

- Files: `runtime/AppWebView.kt`, `runtime/BridgeMessages.kt`, `runtime/BridgeHttp.kt`
- The 1 MB body limit is checked only after a message is a string, parsed, and turned into bytes. A page that posts about 100 million characters makes copies of hundreds of MB. Unconfirmed whether a phone's heap survives it. The worst case is that Any restarts.
- Decision: accept it. Only an app written to attack Any would send this, and apps come from the owner. Reopen with issue 17. The fix then: reject a message over about 1.5 million characters before parsing, answering `too-big` if its ID can be read.

## Issue 32: Re-importing an app while it is being deleted says "Updated", then the app is gone

Status: NO FIX PLANNED. Identified: 2026-12-05. Decided: 2026-12-05.

- Files: `ui/main/MainViewModel.kt`, `apps/AppInstaller.kt`, `apps/FileAppStore.kt`
- `confirmDelete` hides the app and wipes its data (up to 10 s) before deleting its folder. An import of the same folder in that window finds the app, saves into its folder, and reports an update. Then the delete removes it.
- Decision: accept it. It takes re-importing an app within seconds of deleting it, and importing again fixes it. Reopen if Sync installs apps in the background, where this could happen without the user. Checked 2026-12-12: it does not, and a sync waits for deletes to end. The fix then: block import while a delete runs, or treat an app being deleted as not there, and have `FileAppStore.save` take the lock `delete` takes.

## Issue 33: A failed update can leave the new HTML with the old `app.json`

Status: NO FIX PLANNED. Identified: 2026-12-05. Decided: 2026-12-05.

- Files: `apps/FileAppStore.kt` (`save`)
- `save` replaces `app.html`, then `app.json`. If the second write fails on an update, the app runs the new HTML under the old name. The spec says a failed import changes nothing.
- Decision: accept it. It needs the disk to fail between two writes, and importing again fixes it. Reopen if apps gain more files, or the store holds data a partial write could lose. Checked 2026-12-12: the store now holds the mark of a phone change, which Sync relies on. It is written first, so a partial write cannot lose it. The fix then: write both temp files, then move both.

## Issue 34: A sample copy that fails partway makes duplicate samples on the next launch

Status: NO FIX PLANNED. Identified: 2026-12-05. Decided: 2026-12-05.

- Files: `apps/SampleApps.kt`
- Each sample gets a new random ID, and the copied marker is written only after all six. If one fails, such as with a full disk on first launch, the next launch copies all six again.
- Decision: accept it. It needs a failure on first launch, and the extra copies can be deleted. Reopen if samples are updated or added in later versions. The fix then: a marker per sample, or fixed IDs.

## Issue 36: A bad date in a stored `app.json` may crash the app list

Status: NO FIX PLANNED. Identified: 2026-12-05. Decided: 2026-12-05.

- Files: `apps/FileAppStore.kt` (`readInfo`)
- `readInfo` catches `IOException` and `SerializationException`. A `created` that cannot parse may throw a plain `IllegalArgumentException`, which would crash the list on every launch. Unconfirmed.
- Decision: accept it. Any writes these files itself, so it takes a hand edit of app storage. Reopen if anything other than Any writes them. Checked 2026-12-12: Sync does not. It takes only the name, description, and format version from the repo's `app.json`, and Any still writes the dates. The fix then: catch `IllegalArgumentException`, the parent of `SerializationException`.

## Issue 37: Two equal dialogs in a row can share state

Status: NO FIX PLANNED. Identified: 2026-12-05. Decided: 2026-12-05.

- Files: `ui/app/AppScreen.kt` (`key(question)`), `ui/app/BridgeDialogs.kt`, `ui/app/JsDialog.kt`
- Dialog state is keyed by equality. If the same question returns within one frame of closing, the old dialog stays, with its box still ticked or a prompt's earlier text. Unconfirmed.
- Decision: accept it. The timing is near impossible, and the user still sees and answers the dialog. Reopen if it is seen. The fix then: give each question and page dialog an ID and key on that.

## Issue 38: A configuration change while Any is in the background may leave timers running

Status: NO FIX PLANNED. Identified: 2026-12-05. Decided: 2026-12-05.

- Files: `ui/app/AppScreen.kt`
- `onRelease` resumes timers for the whole process. If the activity is recreated while stopped, such as for dark mode, the new WebView may never be paused. Unconfirmed.
- Decision: accept it. It is rare and costs a little battery. Reopen if an app's background work is seen to matter. The fix then: in the factory, pause the new WebView when the lifecycle is below `STARTED`.

## Issue 45: A WebView that throws partway through being set up is never destroyed

Status: NO FIX PLANNED. Identified: 2026-12-05. Decided: 2026-12-05.

- Files: `runtime/AppWebView.kt`, `ui/app/AppScreen.kt`
- `newAppWebView` builds the WebView, then sets it up. If setup throws, the screen shows "WebView is not available" (issue 31), but the half-built WebView is never destroyed.
- Decision: accept it. The WebView calls that could fail are already behind feature checks, so what is left is very unlikely to throw once `WebView(context)` succeeds. The cost is one WebView kept until Android ends Any, and a test would need a way to make setup fail on purpose. Reopen if it is seen. The fix then: in `newAppWebView`, destroy the WebView and rethrow if setup throws.

## Issue 46: An app named "Any" gets page dialogs titled "Any says"

Status: NO FIX PLANNED. Identified: 2026-12-05. Decided: 2026-12-05.

- Files: `ui/app/JsDialog.kt`, `apps/AppInstaller.kt`
- Page dialogs are titled "*name* says" (issue 29), and the name comes from the app's own `app.json`. An app named "Any" can pose as Any.
- Decision: accept it. Apps come from the owner, who would not be fooled by their own app. Reopen with issue 17, before importing apps from others. The fix then: add something a page cannot set, such as a mark beside the title.

## Issue 47: A generated spec.md has no size limit, but import has one

Status: NO FIX PLANNED. Identified: 2026-12-05. Decided: 2026-12-06.

- Files: `generator/GeneratorReply.kt`, `apps/App.kt` (`MAX_SPEC_BYTES`).
- Import rejects a `spec.md` over 100 KB, but `parseNewApp` takes one of any size. Such an app would save, then fail to import later.
- Decision: accept it. Every reply rewrites the whole spec, so it cannot grow over changes, and the default token limit (16,000) holds about 64 KB for the whole reply, `app.html` included. It takes a much higher limit and a very long spec. Reopen if a spec near 100 KB is seen. The fix then: add a `SPEC_TOO_BIG` reply problem and its check in `generator.md`, with a JVM test that an oversized `spec-md` saves nothing.

## Issue 50: A save or undo stopped halfway can leave a mixed version, and undo fails silently

Status: NO FIX PLANNED. Identified: 2026-12-06. Decided: 2026-12-06.

- Files: `apps/FileAppStore.kt` (`save`, `keepPrevious`, `undo`), `ui/app/AppViewModel.kt` (`confirmUndo`).
- Each file is replaced on its own, so a crash or disk error partway through `save` or `undo` leaves new `app.html` with old `app.json`, and the next save copies the mix into `previous/`. A save that fails before any file is written has already copied the current version into `previous/`, so Undo then puts back the same version. `confirmUndo` drops an `IOException` and says nothing.
- Decision: accept it, as for issue 33. It needs a disk error or crash in a window of milliseconds, and nothing the user wrote is lost. Reopen with issue 33. The fix then: write a whole version to a folder and rename it into place, and on a failed undo, read the app again and say it could not be undone.

## Issue 52: Stop during the save keeps the app but says "Nothing was saved"

Status: NO FIX PLANNED. Identified: 2026-12-06. Decided: 2026-12-06.

- Files: `generator/Generator.kt` (`saved`), `apps/FileAppStore.kt` (`save`), `ui/generate/GenerateViewModel.kt` (`stop`, `stopAndLeave`).
- Stop still shows while the save runs. Cancelling then does not stop the writes, but `Made` is never sent, so the screen says "Stopped. Nothing was saved." while the app or change is on disk. This breaks the generator spec's rule that Stop saves nothing.
- Decision: accept it. The window is a few small file writes, and the result is an app or change the user can delete or undo. `NonCancellable` alone does not fix it, because the ViewModel has stopped collecting. Reopen if it is seen, or if saves grow slow. The fix then: a `Saving` event that hides Stop, with a JVM test in `GenerateViewModelTest` using a store whose `save` waits on a gate.

## Issue 54: A reply that drafts its parts in `<think>` text has the draft taken

Status: NO FIX PLANNED. Identified: 2026-12-06. Decided: 2026-12-06.

- Files: `generator/GeneratorReply.kt` (`contents`, `edits`).
- Some OpenAI-compatible servers, such as llama.cpp or Ollama with a reasoning model, put thinking in the reply text as `<think>…</think>`. If it holds a draft block, `contents` takes the draft, and `edits` applies draft edits too.
- Decision: do not fix it until it is seen. Base URLs must be HTTPS, which makes a local llama.cpp or Ollama server unlikely, and hosted reasoning APIs mostly send thinking apart from the text. Reopen if a provider in use does this. The fix then: drop a leading `<think>…</think>` before parsing, with a JVM test in `GeneratorReplyTest`.

## Issue 60: The shared repo cannot be seen or removed while the LLM settings cannot be read

Status: NO FIX PLANNED. Identified: 2026-12-12. Decided: 2026-12-12.

- Files: `ui/settings/SettingsViewModel.kt`, `ui/settings/SettingsScreen.kt`
- If the disk cannot read `llm/settings.json`, Settings shows only "Settings could not be read." The Shared repo row is hidden too, though it is stored apart.
- Decision: accept it. It takes a disk error, and the next visit to Settings tries again. Reopen if it is seen. The fix then: show the row under the message, with a JVM and a Robolectric test.
