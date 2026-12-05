# Plan: Bridge

Status: ACCEPTED 2026-12-04. All phases approved; finish the plan next.

## Goal

Build roadmap step 3: let apps call LLMs and the network through Any, with the user's approval, while apps still never see keys or reach anything on their own. Three sample apps prove it: a small LLM chat, a weather app on Open-Meteo, and a home dashboard on the owner's LAN server.

## Constraints

- Apps call only through a script in Any's shell: `any.llm` and `any.fetch`. Their own network stays blocked by the three layers in `docs/technical-details.md`. WebView's dead proxy and CSP do not change.
- Any makes every call itself, in Kotlin, with its own `OkHttpClient`: no proxy, no cookies, no redirects.
- HTTPS only, and certificates are always checked, with no override. Off the home network, `frame.stungeye.com` still resolves to `192.168.1.230` (public `A` record), so the certificate is what stops a stranger's device at that address from answering.
- Private addresses are blocked unless the host is marked as on the home network. Loopback (`127.0.0.0/8`, `::1`) is always blocked, marked or not. The check is on the addresses the connection uses, so a lookup cannot change between check and connect.
- Text bodies only. No binary, no streaming `fetch`, no WebSockets, no way for an app to cancel a call.
- Not in this plan: the generator and its prompt, tokens or logins for services, binary bodies, the WebRTC gap (issue 17).

## Spec changes

- `docs/spec/bridge.md` (new): the JavaScript API and its error codes, model assignment, host approval and the home-network mark, limits, the dialogs and the app settings sheet, and what keeps approvals. Listed in `overview.md`'s feature table; Runtime's "Covers" loses "the bridge".
- `docs/spec/overview.md`: the core rules on keys, models, and the network lose *(planned)*. The network rule becomes: "Apps reach the network only through Any. The user approves each host. Private addresses are blocked unless the user marks the host as on their home network, and loopback always is. No cookies are sent." Its "until the bridge" sentence goes. The roadmap's bridge note moves into `bridge.md`.
- `docs/spec/runtime.md`: "Apps reach nothing outside their own origin" gains "except through the bridge (`bridge.md`)". The sample list names the three new samples.

## The JavaScript API

```js
const text = await any.llm({ system, messages: [{ role: "user", text }], onText: (part) => {} });
const res = await any.fetch(url, { method, headers, body }); // { status, headers, text }
```

A failure rejects with an `Error` whose `code` says why:

| Code | When |
| --- | --- |
| `no-model` | The user cancelled the model question, or has no saved models |
| `denied` | The user denied the host |
| `private-address` | The host resolves to a private address and is not marked as on the home network, or to loopback |
| `offline`, `timeout`, `rate-limit`, `too-big` | As named. `too-big` is `fetch` only |
| `bad-request` | The call itself is wrong: not HTTPS, a bad URL, method, or header, or `messages` empty |
| `failed` | Anything else. The message says what, in plain words, with the provider's text if it sent any |

## Starting point

Kotlin paths are relative to `app/src/main/kotlin/com/stungeye/any/`.

- `runtime/AppPage.kt` builds the shell. The bridge script goes in `<head>`, after the error hook.
- `runtime/AppWebView.kt` adds the `anyErrors` `WebMessageListener`, limited to the app's origin. The bridge gets one of its own, `anyBridge`, and replies through the listener's `JavaScriptReplyProxy`.
- `ui/app/AppViewModel.kt` is the page's `PageListener`, with one open JavaScript dialog in `AppUiState.Running`. `onClosed` runs when the WebView is destroyed, including a reload for a theme change.
- `apps/FileAppStore.kt` keeps each app in `filesDir/apps/<id>/`, backed up. Saving an app rewrites only `app.html` and `app.json`.
- `:llm`'s `LlmClient.stream` streams text, never throws, and scrubs keys from errors (`KeyLeakTest`). `LlmSettings` lists saved models and the default.
- `:app`'s `OkHttpClient` is for imports only. The bridge gets its own.
- Device tests: `testing/AppPages.kt` runs JavaScript in an app's page; `testing/OutsideServer.kt` counts TCP connections on loopback; `AppNetworkTest` proves the page alone reaches nothing.

The dashboard's server is `arrakis` (repo `arrakis-server`): `https://frame.stungeye.com`, Caddy with a Let's Encrypt certificate (Cloudflare DNS-01), LAN clients only. APIs: `GET /api/air/readings`, `GET /api/net/readings`, `GET /api/pihole/blocking`, `POST /api/pihole/pause`. CORS does not matter, because Any makes the call, not the page.

Open-Meteo needs no key: `api.open-meteo.com` for forecasts, `geocoding-api.open-meteo.com` for place names (a second host to approve).

## Phases

### Phase 1: Bridge script and LLM calls

Goal: an app streams an LLM reply through Any, from the model the user assigned to it.
Needs from the human: none at the start. At the end, try the chat sample on the phone.
Core rules: *Generated apps never see API keys* and *Each app that needs an LLM uses one saved model, which the user assigns.* Tests named below.

- [x] `docs/spec/bridge.md`: the Phase 1 rules (LLM calls, questions, App settings' model, what keeps grants) lose *(planned)*, and so do the key and model core rules in `overview.md`.
- [x] `runtime/BridgeMessages.kt`: the JSON between page and Any. A call has an ID, a kind, and its arguments. Any answers with text parts, then one end: the result or an error code and message. JVM tests first: each kind and answer round-trips; a malformed call, an unknown kind, or a missing field reads as `bad-request` with the call's ID if it has one, and never throws.
- [x] `runtime/AppPage.kt`: the shell defines `any.llm` and `any.fetch` on a frozen `any`, after the error hook. Each call posts to `anyBridge` and settles from the answers; `onText` gets each part. JVM test first: the page has the script, and the fragment's line numbers still match `app.html`. `any.fetch` answers `failed` ("not built yet") until Phase 2.
- [x] `apps/AppGrants.kt` and `FileAppStore`: an app's assigned model and hosts, in `grants.json` in its folder. Saving the app (a re-import) leaves it alone; deleting the app deletes it. JVM tests first: read, write, missing file reads as empty, damaged file reads as empty and is replaced on the next write, survives a save, gone after delete.
- [x] `runtime/BridgeCalls.kt`: runs calls for one open app. Takes `LlmClient`, `LlmSettings`, the grants store, and a `BridgeQuestions` interface that asks the user and suspends for the answer. JVM tests first, with fakes:
  - The first `llm` call asks for a model, with the default picked. The answer is saved and later calls do not ask.
  - Cancel fails the call with `no-model`, and the next call asks again.
  - No saved models: a notice, then `no-model`.
  - An assigned model that was deleted counts as none, so the next call asks.
  - Two calls waiting on the model share one question.
  - Parts stream in order, then the full text. Each `LlmError` maps to its code. `BAD_KEY`'s message has no provider text.
  - Closing the page cancels every call and every open question.
- [x] Key rule test: run `BridgeCalls` with the real `HttpLlmClient` against a fake provider that echoes the key in text and errors, and check that no answer to the page holds it. Reuse `:llm`'s test harness through test fixtures, or copy the smallest part.
- [x] `runtime/AppWebView.kt` and `ui/app/AppViewModel.kt`: wire `anyBridge` (app's origin only) to `BridgeCalls`, with the ViewModel as `BridgeQuestions`. Its questions wait in a queue, one shown at a time, in `AppUiState.Running`. Calls run in `viewModelScope`, so they carry on in the background and stop when the app is left. JVM tests first for the queue and for `onClosed`.
- [x] `ui/app/`: the model dialog ("Which model should *name* use?", Use / Cancel, the list readable by TalkBack and at large fonts), the no-model notice, and a top-bar menu with "App settings", which opens a sheet showing and changing the model. Robolectric tests first for each, from the stateless screen. Rotation keeps an open question (device test, beside `AppDialogsTest`).
- [x] Device test: `any.llm` round-trips from a page with a fake `LlmClient`, the reply streams to `onText`, and the page's own network is still blocked (`AppNetworkTest` passes unchanged).
- [x] Sample `chat`: a short chat that keeps the conversation in `localStorage` and streams replies. `app/src/main/assets/samples/chat/`.

Findings for later phases:

- `any.fetch` rejects with `failed` in the shell script itself, and `BridgeMessages` reads only `llm` calls. Phase 2 adds the `fetch` kind on both sides.
- `BridgeCalls` keeps its calls in a `SupervisorJob` under the scope it is given. A scope that waits for its children (`runBlocking`) must cancel them at the end, or it waits forever.
- An app cannot reload its own page (`AppBridgeTest` pins it), so only `onClosed` and `onCrash` cancel calls.
- `:llm`'s test fixtures (`FakeProvider`) reach its internals, so `:app`'s tests can use the real `HttpLlmClient`.

### Phase 2: `fetch` with host approval

Goal: an app reads a public API through Any, on hosts the user allowed.
Needs from the human: at the end, try the weather sample on the phone.
Core rules: *Apps reach the network only through Any …* (the user approves each host; private addresses and loopback blocked; no cookies). Tests named below.

#### Checkpoint 2a: The network layer

- [x] `runtime/BridgeHttp.kt`: makes one `fetch`. Its own `OkHttpClient`: `Proxy.NO_PROXY`, no cookie jar, redirects off, 15 s to connect, 30 s in all, no retries. A `SocketFactory` whose sockets refuse to connect to private or loopback addresses (`private-address`). JVM tests first, over HTTPS with `mockwebserver3` and `okhttp-tls`, and a fake `Dns`:
  - Method, headers, and body reach the server; status, headers, and text come back.
  - `http:`, a bad URL, a method not in the list, or a `Cookie` or `Host` header is `bad-request` before any connection.
  - `Set-Cookie` never reaches the page, and no later call sends a cookie.
  - A 3xx comes back as is, with its `Location`, and is not followed.
  - Body over 1 MB or reply over 5 MB is `too-big`; a slow reply is `timeout`; no route is `offline`.
  - A host resolving to `10/8`, `172.16/12`, `192.168/16`, `100.64/10`, `169.254/16`, `fc00::/7`, `fe80::/10`, IPv4-mapped forms, or loopback is `private-address`, with no connection made.
  - A certificate the phone does not trust fails, with no way around it.

#### Checkpoint 2b: Wiring and the host question

- [x] `runtime/BridgeMessages.kt` and the shell in `runtime/AppPage.kt`: a `fetch` kind with its URL and options, and `any.fetch` posting to `anyBridge` like `any.llm`. JVM tests first: a `fetch` call and its answer round-trip; a malformed `fetch` call reads as `bad-request`.
- [x] `runtime/BridgeCalls.kt`: `fetch` asks "Let *name* reach *host*?" for a new host, saves Allow or Deny in the grants, and fails a denied host with `denied` without asking again. Calls waiting on the same host share one question. JVM tests first.
- [x] `ui/app/`: the host dialog (Allow / Deny), and the app settings sheet's host list: Allowed or Denied, each removable. Robolectric tests first.

#### Checkpoint 2c: Device tests, sample, and specs

- [x] Device tests, the core rule on the real device: a page whose host is denied makes no connection (`OutsideServer` counts zero); a page whose host is allowed but resolves to loopback gets `private-address` and makes no connection.
- [x] Sample `weather`: search a place on `geocoding-api.open-meteo.com`, then show the current weather and a few days ahead from `api.open-meteo.com`. Saves the last place.
- [x] `docs/spec/bridge.md`: the Phase 2 rules lose *(planned)*, and so do runtime's bridge line and the network core rule in `overview.md`, except the home-network mark.

Findings for later phases:

- The address check is `BridgeHttp`'s `addressAllowed`, run in its `SocketFactory`, not a `Dns`: OkHttp never asks the `Dns` about an IP address in the URL. A host with a private and a public address connects to the public one only. `0/8` and `::` count as loopback, and IPv6 forms that carry an IPv4 address are checked as that IPv4 address; a marked host must still never reach any of them.
- One `OkHttpClient` pools connections across apps. Once a host can be marked for one app only, a pooled connection to a private address must not serve an app that did not mark it. Check this before widening the address rule.
- `BridgeCalls` takes a `FetchClient`, which `BridgeHttp` implements. `checkFetch` runs before the host question, and the grant names the host OkHttp connects to, lower case, with one trailing dot dropped.
- Grants change only through `AppGrantsStore.updateGrants(id, change)`, under one lock, so App settings and `BridgeCalls` cannot undo each other. App settings show grants as saved, read back after each save.
- The host question is beside the model question in `BridgeQuestionDialog`. The home-network box goes there, and `QuestionAnswer.AllowHost` gains the mark. An answer names its question and is dropped unless that question is the one shown.
- The core-rule device tests are in `AppBridgeTest`; `inAppRoute` opens an app with any `FetchClient`. `OutsideServer` listens on loopback only.
- Samples are copied only on first launch, so a phone that has them imports a new sample from GitHub once pushed.

### Phase 3: Home-network hosts

Goal: an app reads the owner's LAN services, and only hosts the user marked can reach private addresses.
Needs from the human: at the end, the dashboard sample on the phone on home Wi-Fi, then on mobile data.
Core rules: the network rule's home-network mark and its loopback block. Tests named below.

- [x] `docs/spec/bridge.md` and `overview.md`: the Phase 3 rules lose *(planned)*.
- [x] `runtime/BridgeHttp.kt`: a host marked as on the home network may reach private addresses; loopback stays blocked. JVM tests first: marked host to `192.168.1.230` connects; unmarked is `private-address`; marked host to `127.0.0.1` is `private-address`.
- [x] The host dialog's "This is on my home network" box (unticked), and a "Home network" switch on each allowed host in the app settings sheet. Robolectric tests first. JVM test that the mark is saved and used by the next call.
- [x] Sample `home`: the dashboard. Air readings, internet health, and Pi-hole blocking from `frame.stungeye.com`, with a button for the 3-minute pause. Off the home network it shows a plain "Can't reach home" message.
- [x] Owner's check on the phone: on home Wi-Fi the dashboard fills in and the pause works; on mobile data it shows the message and nothing else breaks.

Findings:

- A JVM test cannot reach `192.168.1.230`, so "marked host to `192.168.1.230` connects" is two tests: `isNotThisDevice` allows that address (and every private one), and a marked call goes through the home rule and connects. The owner's check on home Wi-Fi is the real one.
- Marked calls use a second `OkHttpClient` from `newBuilder()`, with the home rule in its socket factory and its own `ConnectionPool`. A JVM test fails if the two share a pool. It shares the dispatcher and route database, which hold no connections.
- `askForHost` answers with a `HostGrant`, so the `HostChoice` enum is gone. Deny saves the host unmarked whatever the box says.
- Device tests: a marked host on loopback, or at the device's own address, with Any's own client, gets `private-address` and makes no connection.
- Code review found that the phone's own addresses (its Wi-Fi IPv4, or a global IPv6, which even an unmarked host could reach since Phase 2) reach the phone itself. `isNotThisDevice` now asks `NetworkInterface` too, and says yes to "this device" if it cannot tell. `bridge.md` names them as loopback. The reviewer checked the fix. Two untested edge cases (IPv6 anycast while the phone is a hotspot, local NAT64 forms) are issue 26.
- The pause service refuses a foreign `Origin` but not a missing one, and Any sends none, so the sample's pause needs only `Content-Type: application/json`.

## Open questions

1. Decided 2026-12-04: three proof apps: the home dashboard, an Open-Meteo weather app, and a small LLM chat.
2. Decided 2026-12-04: one plan, three phases: LLM, then `fetch` with approval, then home-network hosts.
3. Decided 2026-12-04: the JavaScript API above.
4. Decided 2026-12-04: the first LLM call asks for a model, default preselected. Cancel fails the call with `no-model`. A top-bar menu changes it.
5. Decided 2026-12-04: the first call to a host asks Allow or Deny, with a "home network" checkbox. Saved per app, denials too. HTTPS only; the home services have real certificates.
6. Decided 2026-12-04: the three proof apps are samples in `app/src/main/assets/samples/`. The repo (`stungeye/Any`) is public, so a phone that already copied the samples imports them from there once pushed.
7. Decided 2026-12-04: the top-bar menu opens an app settings sheet: the model (change), and each host as Allowed or Denied, each removable. A removed host asks again.
8. Decided 2026-12-04: methods GET, POST, PUT, PATCH, DELETE, HEAD. Any header but `Cookie` and `Host`. Changed 2026-12-04 (in building 2a, after code review): also refused are `Accept-Encoding` and the headers that frame a request on a connection other calls reuse (listed in `bridge.md`). Request body up to 1 MB, reply up to 5 MB, else `too-big`. 15 s to connect, 30 s in all, else `timeout`. Redirects are not followed; the app gets the 3xx and its `Location`.
9. Decided 2026-12-04: no rate limit of Any's own. Calls carry on while Any is in the background. Leaving the app, or Android killing it, cancels them.
10. Decided 2026-12-04: approvals and the model move with backup, like the app. Re-importing an app keeps them, like its saved data. Deleting the app deletes them.
11. Decided 2026-12-04: dialog wording: "Which model should *name* use?" (Use / Cancel); "*name* needs a model. Add one in Settings." (OK); "Let *name* reach *host*?" with "It can send what it holds there and read the answer." and an unticked "This is on my home network" (Allow / Deny).
12. Decided 2026-12-04: one dialog at a time; calls waiting on the same host or the model share one answer. No sign that an app is calling.
13. Decided 2026-12-04: an allowed, unmarked host that resolves to a private address fails with `private-address`. Each allowed host in the sheet has a "Home network" switch.
14. Decided 2026-12-04: checks as in the phases: JVM for the network rules over HTTPS, Robolectric for dialogs and the sheet, device tests for the page path and the core rules, the owner on the phone for the three samples.
15. Decided 2026-12-04: nothing cut.
16. Decided 2026-12-04 (in writing the phases): a host is approved by name alone, lower case, so any port on it is covered. An IP address in the URL is a host like any other, still under the address rules. The `bad-request` code covers a call that is wrong in itself.

## Progress log

- 2026-12-04: round 1 answered; draft started.
- 2026-12-04: rounds 2 and 3 answered, all as suggested. Phases written.
- 2026-12-04: plan accepted. `bridge.md` written, and `overview.md` and `runtime.md` changed, all marked *(planned)*.
- 2026-12-04: Phase 1 built: `any.llm`, the model question, App settings, and the chat sample. Changes in how: `any.fetch` rejects in the shell for now; `:llm` gained test fixtures for the key-rule test. Code review fixes made. Awaiting the owner's review.
- 2026-12-04: Phase 1 approved. The owner tried the chat sample on the phone with an OpenAI and a Gemini model; both worked.
- 2026-12-04: Phase 1 nearly filled a 400K-token session, so Phase 2 is split into three checkpoints, each its own session. The `fetch` kind in `BridgeMessages` and the shell, until now only in the Handoff, is a task of its own in 2b. The spec task moves to 2c, once the rules are built.
- 2026-12-04: Checkpoint 2a built: `BridgeHttp`. Changes in how: the address check moved from a `Dns` to the socket factory, because OkHttp skips the `Dns` for IP addresses in URLs; `0/8` and `::` count as loopback. After code review: IPv4 inside IPv6 forms checked, the time limit moved off OkHttp, more headers refused (open question 8, the owner's answer), bodies one-shot, `Retry-After` dropped only when OkHttp would mishandle it, and tests pass a trust manager instead of a client builder.
- 2026-12-04: Checkpoint 2b built: `any.fetch` wired to `BridgeHttp`, the host question, and hosts in App settings. Changes in how: `saveGrants` became a locked `updateGrants`; a dismissed host question denies the call without saving; all request checks run before the question; the App settings sheet opens fully. After code review: answers name their question, the sheet shows only saved grants, `Headers` objects work, trailing dots are dropped from hosts, and two store issues logged (23, 24). `SettingsNavigationTest` failed now and then on the emulator in this checkpoint; logged as issue 25.
- 2026-12-04: Checkpoint 2c built: device tests for the network core rule (a denied host and a loopback host make no connection), the Weather sample, and the Phase 2 specs. After code review: the sample keeps only the latest answer, keeps the forecast after a failed search, and shows a dash for a missing reading. Phase 2 awaits the owner's review.
- 2026-12-04: Phase 2 approved.
- 2026-12-05: Phase 3 built: the home-network mark (dialog box, App settings switch, a second client with its own pool for marked hosts) and the Home sample. Changes in how: the `192.168.1.230` test is a rule test plus a routing test, since a JVM test cannot reach that address; `askForHost` answers with a `HostGrant`. After code review: the phone's own addresses count as loopback, for every host; switches name their host for TalkBack; a denied host cannot be marked; the sample orders Pi-hole answers. Issue 26 logged. Awaiting the owner's check on the phone.
- 2026-12-05: Phase 3 approved. All three phases are done.

## Handoff

All three phases are approved. Finish the plan in a fresh session with step 7 of `docs/feature-forge.md`. First a `[docs]` commit that tidies the docs this plan changed. In `docs/spec/bridge.md`, merge rules that were added one phase at a time, and put Decisions in date order. In `docs/spec/overview.md`, update the roadmap and the *(planned)* markers. Cut one-off history from the other docs. Show the owner what was cut before committing. Then set the status to `COMPLETE`, move this file to `docs/archive/plans/2026-12-05-bridge.md`, and commit `[docs] Archive the bridge plan`. There are no spike branches to delete. Last, look back with the owner on what slowed us down.
