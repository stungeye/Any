# Spec: Bridge

## Purpose

- As a generated app, I want to call an LLM and the network through Any, so that I can do useful work without holding keys or reaching anything on my own.
- As the user, I want to choose each app's model and approve each host it reaches, so that I know what it uses and where my data goes.
- As the user, I want apps to reach services on my home network, so that a dashboard can show them.

## Behaviour

LLM calls:

- `any.llm` streams a reply from the app's model. Parts go to `onText` as they come; the promise gives the full text.
- An app's first LLM call asks "Which model should *name* use?", listing saved models with the default picked. Use saves it; Cancel fails the call with `no-model`, and the next call asks again.
- With no saved models, the call says "*name* needs a model. Add one in Settings." and fails with `no-model` once it is dismissed.
- An app's model that was deleted counts as none, so the next call asks again.
- A failed call's message says what went wrong, with the provider's own words if it sent any, except for a bad key.

Network calls:

- `any.fetch` makes one HTTPS request and gives back its status, headers, and text.
- The first call to a host asks "Let *name* reach *host*?", then "It can send what it holds there and read the answer.", with an unticked "This is on my home network" box, and Allow and Deny. The answer is saved, and Allow saves the box's mark with it. A denied host fails with `denied` and is not asked again.
- Dismissing the host question, such as with Back, fails the call with `denied` and saves nothing, so the next call asks again.
- A host is approved by name, in lower case, so any port on it is covered. An IP address is a host like any other.
- A host resolving to a private address or loopback fails with `private-address`. A host marked as on the home network may reach private addresses, but never loopback. The check is on the addresses the connection uses, and a connection made for a marked host never serves a call to a host that is not marked.
- Private means `10/8`, `172.16/12`, `192.168/16`, `100.64/10`, `169.254/16`, `fc00::/7`, `fe80::/10`, `fec0::/10`, and `64:ff9b:1::/48`, and an IPv6 address that carries a private IPv4 one (mapped, IPv4-compatible, NAT64 `64:ff9b::/96`, or 6to4 `2002::/16`). Loopback is `127/8` and `::1`, and also `0/8`, `::`, and the phone's own addresses, such as its Wi-Fi address, because a connection to them reaches the phone itself. Its hotspot's IPv6 anycast address and some NAT64 forms of its IPv4 address are missed, which is safe only while calls are HTTPS only (issue 26 in `docs/no-fix-issues.md`).
- Only HTTPS, and certificates are always checked. Methods GET, POST, PUT, PATCH, DELETE, HEAD. Any header but `Cookie`, `Host`, `Accept-Encoding`, and those that frame the request on its connection: `Content-Length`, `Transfer-Encoding`, `Connection`, `Keep-Alive`, `Upgrade`, `TE`, `Expect`, and `Proxy-` ones.
- No cookies are kept or sent, and `Set-Cookie` never reaches the app. Redirects are not followed: the app gets the 3xx and its `Location`.
- A request body over 1 MB or a reply over 5 MB fails with `too-big`. A call fails with `timeout` after 15 s without a connection, or 30 s in all.

Both:

- One question shows at a time; the rest wait in turn. Calls waiting on the model, or on the same host, share one answer. Rotation keeps an open question.
- Calls carry on while Any is in the background. Leaving the app, Any reloading its page (such as for a switch to dark), or Android killing Any cancels them and any open question. An app cannot reload its own page.
- Nothing on screen shows that an app is calling.

App settings:

- "App settings", in the App screen's top-bar menu, shows the saved models with the app's picked, and picking another changes it. With none picked yet, it says the app asks the first time it needs one.
- It also shows the app's spec under "About this app" (`generator.md`). *(planned)*
- It also shows each host as Allowed or Denied. Removing a host means it is asked about again. Allowed hosts have a "Home network" switch, and the next call uses what it is set to.
- An app's model and hosts are backed up with it, kept when it is imported again, and deleted with it.

## Contracts

The shell defines a frozen `any` before the app's code runs:

```js
const text = await any.llm({ system, messages: [{ role: "user", text }], onText: (part) => {} });
const res = await any.fetch(url, { method, headers, body }); // { status, headers, text }
```

`any` is reserved: an app that declares its own `any` at the top level of a script fails to run that script. `system`, `onText`, and `fetch`'s options are optional. Roles are `user` and `assistant`. A failure rejects with an `Error` whose `code` is one of:

| Code | When |
| --- | --- |
| `no-model` | The user cancelled the model question, or has no saved models |
| `denied` | The user denied the host |
| `private-address` | The host resolves to a private address and is not marked as on the home network, or to loopback |
| `offline`, `timeout`, `rate-limit` | As named |
| `too-big` | `fetch` only: the body or the reply is over its limit |
| `bad-request` | The call is wrong in itself: not HTTPS, a bad URL, method, or header, or no messages |
| `failed` | Anything else. The message says what in plain words, with the provider's text if it sent any |

## Decisions

- 2026-12-02: apps do not suggest models. The user assigns one to each app that needs an LLM.
- 2026-12-04: Any makes every call itself, in Kotlin, so WebView's network lock does not change and the app never holds a key or a cookie.
- 2026-12-04: the home-network mark is per host, and the address is checked when connecting. The owner's home services use real domains that resolve to `192.168.x.x`. Because such a name can resolve to a stranger's device on another network, certificates are always checked.
- 2026-12-04: text bodies only, and no cancelling from the app, to keep the first version small.
