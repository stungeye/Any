# Any: Spec Overview

What Any does and why. Each feature has its own spec file, listed at the end. A rule marked *(planned)* is agreed but not built yet.

## What Any is

Any makes small personal apps from a text description. An LLM writes each app as HTML and JavaScript. Any stores the app on the phone and runs it in a WebView. Apps can use LLMs and the network, but only through Any.

Any is for its owner's personal use first. If it is ever released, each user brings their own API keys.

## Who uses it

- **The user:** describes an app, then uses it and changes it.
- **A generated app:** calls LLMs and the network through Any's bridge.
- **Claude Code:** writes apps and pushes them to a shared repo for Any to install.
- **A developer:** reuses Any's LLM library in another Kotlin app.

## Core rules

- Generated apps never see API keys. Any makes LLM calls on their behalf.
- Each app that needs an LLM uses one saved model, which the user assigns. Apps do not suggest models.
- Each app runs in its own origin, so apps cannot read each other's data.
- Apps reach the network only through Any. The user approves each host. Private addresses are blocked unless the user marks the host as on their home network, and loopback always is. No cookies are sent. The WebRTC gap and the missed phone addresses in `docs/no-fix-issues.md` are the only exceptions.
- Keys and tokens are stored encrypted and never committed to a repo.

## Roadmap

Each step is one plan, built in this order.

1. **LLM library** (done): talk to LLM providers, with keys and settings stored on the phone.
2. **App runtime** (done): store apps, import them from GitHub, and run each in a WebView, in its own origin, with no network.
3. **Bridge** (done): let apps call LLMs and the network through Any, with the user's approval, including the owner's home services (`bridge.md`).
4. **Generator** (done): turn a description into an app, then change it, fix its errors, and undo a change (`generator.md`).
5. **Sync** (done): install apps that Claude Code pushes to a shared repo (`sync.md`).
6. **Save to repo:** send apps made or changed on the phone back to the shared repo. Plan it with step 7, because with two repos, saving an app means choosing one.
7. **More than one shared repo:** sync from a private repo and a public one, each with its own token or none.

## Features

| Feature   | Spec           | Covers                                                   |
| --------- | -------------- | -------------------------------------------------------- |
| LLM       | `llm.md`       | Providers, saved models, keys, the client API            |
| Settings  | `settings.md`  | Any's screens for providers, models, Test, and the shared repo |
| Runtime   | `runtime.md`   | Storing, running, and importing apps; isolation          |
| Bridge    | `bridge.md`    | LLM and network calls from apps; approvals; limits       |
| Generator | `generator.md` | Making, changing, and fixing apps; undo; each app's spec |
| Sync      | `sync.md`      | Installing apps from the shared repo, the repo layout    |

The first plan that touches a feature writes its spec.
