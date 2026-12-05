## Issue 28: The network lockdown test passes even if a probe never tries (Medium)

Status: FIXED 2026-12-05. Identified: 2026-12-05. Effort: Small.

- Files: `app/src/androidTest/kotlin/com/stungeye/any/AppNetworkTest.kt`
- This test guards the core rule that apps reach the network only through Any. Each probe's errors are swallowed and the test asserts only zero connections. A probe broken by a typo (`fetchh(...)`) or a renamed API reports "done" and passes. The `@Before` check proves the server answers, not that each probe makes an attempt. The link probe is the one that proves itself.
- Medium because a broken probe would hide a core-rule break.
- Possible direction: have each probe set a marker right before its attempt and assert it. Or run the probes once in a plain WebView with no lock and expect a connection.
- Acceptance: breaking a probe on purpose makes the test fail.

### Repair

- Each case in `AppNetworkTest` now proves its probe tried, as Open question 1 of the plan decided. Fetch, XHR, image, beacon, EventSource, and the link run once more at the app's own origin, while a recording `WebViewClient` sees the request or navigation. It passes each one to Any's own client, and Any's client is put back before the run at the outside server. The frame, form, WebSocket, worker, and service worker cases must raise a CSP violation; the policy blocks them even at the app's own origin. Preconnect checks that its three links are in the page, with kinds the WebView knows.
- Checked on the emulator: all 12 cases pass with zero outside connections. With a typo in every probe's API call (`fetchh`, `image.scr`, `link.clik`, and so on), all 12 fail, each on its proof. The broken image probe fails by timing out, since neither of its callbacks fires.
- Files: `app/src/androidTest/kotlin/com/stungeye/any/AppNetworkTest.kt`.
