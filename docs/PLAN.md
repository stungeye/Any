# Plan: Bridge

Status: DRAFT 2026-12-04.

## Goal

Build roadmap step 3: let apps call LLMs and the network through Any, with the user's approval, while apps still never see keys or reach anything on their own. Three apps prove it: a home dashboard on the owner's LAN server, a weather app on Open-Meteo, and a small LLM chat.

## Constraints

- Apps call only through a script in Any's shell: `any.llm` and `any.fetch`. Their own network stays blocked by the three layers in `docs/technical-details.md`.
- Any makes every call itself, in Kotlin. WebView's dead proxy and CSP do not change.
- HTTPS only, and certificates are always checked, with no override. Off the home network, `frame.stungeye.com` still resolves to `192.168.1.230` (public `A` record), so the certificate is what stops a stranger's device at that address from answering.
- Private addresses are blocked unless the host is marked local. Loopback (`127.0.0.0/8`, `::1`) is always blocked, marked or not.
- No cookies are stored or sent.
- Text bodies only. No binary, no streaming `fetch`, no WebSockets.
- Not in this plan: the generator and its prompt, tokens or logins for services, binary bodies, the WebRTC gap (issue 17).

## Spec changes

- `docs/spec/bridge.md` (new): the JavaScript API, model assignment, domain approval, limits, errors. Listed in `overview.md`'s feature table, and taken off Runtime's "Covers".
- `docs/spec/overview.md`: the core rules on keys, models, and the network lose *(planned)*. The network rule gains the local-host mark and the loopback block. The roadmap's bridge note moves into `bridge.md`.
- `docs/spec/runtime.md`: "Apps reach nothing outside their own origin" becomes "except through the bridge", with a link.

## The JavaScript API

```js
const text = await any.llm({ system, messages: [{ role: "user", text }], onText: (part) => {} });
const res = await any.fetch(url, { method, headers, body }); // { status, headers, text }
```

A failure rejects with an `Error` whose `code` is one of `no-model`, `denied`, `offline`, `timeout`, `rate-limit`, `too-big`, `failed` (final list in `bridge.md`).

## Phases (outline)

1. **Bridge script and LLM calls.** The shell adds `any`. The first `any.llm` call asks which model the app uses (default preselected), and saves it. The top bar gets a menu to change it. Proof: the chat app.
2. **`fetch` with domain approval.** The first call to a host asks "Let *name* reach *host*?". Allow or Deny is saved per app. Private addresses blocked. Proof: the weather app.
3. **Local hosts.** The approval dialog's "This is on my home network" lets that host reach private addresses, checked when connecting. Proof: the dashboard app.

## Starting point

- `runtime/AppPage.kt` builds the shell. The bridge script goes in `<head>`, beside the error hook.
- `runtime/AppWebView.kt` adds the `anyErrors` `WebMessageListener`, limited to the app's origin. The bridge uses one of its own, which can also reply to the page.
- `ui/app/AppViewModel.kt` is the page's `PageListener`. Dialogs already survive rotation (`JsDialog.kt`).
- `:llm`'s `LlmClient.stream` streams text, never throws, and keeps keys out of errors.
- `apps/App.kt`: `AppInfo` is Any's copy of `app.json`.
- `:app`'s `OkHttpClient` is for imports only.

The dashboard's server is `arrakis` (repo `arrakis-server`): `https://frame.stungeye.com`, Caddy with a Let's Encrypt certificate (Cloudflare DNS-01), LAN clients only. APIs: `GET /api/air/readings`, `GET /api/net/readings`, `GET /api/pihole/blocking`, `POST /api/pihole/pause`. Pi-hole and Cloudflare both resolve the name to `192.168.1.230`. CORS does not matter, because Any makes the call, not the page.

Open-Meteo needs no key: `api.open-meteo.com` for forecasts, `geocoding-api.open-meteo.com` for place names (a second host to approve).

## Open questions

1. Decided 2026-12-04: three proof apps: the home dashboard, an Open-Meteo weather app, and a small LLM chat.
2. Decided 2026-12-04: one plan, three phases: LLM, then `fetch` with approval, then local hosts.
3. Decided 2026-12-04: the JavaScript API above.
4. Decided 2026-12-04: the first LLM call asks for a model, default preselected. Cancel fails the call with `no-model`. A top-bar menu changes it.
5. Decided 2026-12-04: the first call to a host asks Allow or Deny, with a "home network" checkbox. Saved per app, denials too. HTTPS only; the home services have real certificates.
6. Open: where do the three proof apps live? Suggested: samples in `assets/samples/`. Existing installs do not get new samples, so also a folder in a public repo to import from.
7. Open: how does the user review and remove approvals? Suggested: the top-bar menu opens an app settings sheet: the model (change), and each host as Allowed, Allowed (home network), or Denied, each removable. A removed host asks again.
8. Open: network limits? Suggested: methods GET, POST, PUT, PATCH, DELETE, HEAD. Any header but `Cookie` and `Host`. Request body up to 1 MB, reply up to 5 MB, else `too-big`. 15 s to connect, 30 s in all, else `timeout`. Redirects are not followed; the app gets the 3xx and its `Location`.
9. Open: LLM call limits and life? Suggested: no rate limit of Any's own. Calls carry on while Any is in the background. Leaving the app, or Android killing it, cancels them.
10. Open: what keeps approvals and the model? Suggested: they move with backup, like the app. Re-importing an app keeps them, like its saved data. Deleting the app deletes them.

## Progress log

- 2026-12-04: round 1 answered; draft started.

## Handoff

Planning, after round 1. Next: get answers to open questions 6 to 10, then cover screen states and wording (approval and model dialogs, errors), TalkBack, and which checks need a device. Then write the phases in full and ask for review.
