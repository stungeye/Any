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

- Generated apps never see API keys. Any makes LLM calls on their behalf. *(planned)*
- Each app that needs an LLM uses one saved model, which the user assigns. Apps do not suggest models. *(planned)*
- Each app runs in its own origin, so apps cannot read each other's data.
- Apps reach the network only through Any. The user approves each domain. Local and private addresses are blocked. No cookies or credentials are sent. *(planned)* Until the bridge, apps have no network at all, except the WebRTC gap in `docs/no-fix-issues.md`.
- Keys and tokens are stored encrypted and never committed to a repo. Built for provider keys. Repo tokens are *(planned)*.

## Roadmap

Each step is one plan, built in this order.

1. **LLM library** (done): talk to LLM providers, with keys and settings stored on the phone.
2. **App runtime** (done): store apps, import them from GitHub, and run each in a WebView, in its own origin, with no network.
3. **Bridge:** let apps call LLMs and the network through Any. Noted 2026-12-03: the owner's home services use real domains that resolve to `192.168.x.x`. When approving a domain, the user can mark it as allowed to be local. Check the IP at connect time, so only marked domains reach private addresses. The private-address core rule changes to match. These services need no token or login today.
4. **Generator:** turn a prompt into an app, then check and fix it. Noted 2026-12-03: the App screen's error bar should let the user send the error, with any others that came with it, to an LLM to repair the app. The LLM gets each error's full details and stack, not only what the bar shows. Today the bar keeps only the first error and a count, and `parsePageError` keeps only what the bar shows, so this needs both widened. Noted 2026-12-03: the generating prompt should tell the LLM to measure elapsed time from `Date.now()`, not by counting timer ticks. Any pauses an app in the background, and hidden pages slow timers, so a tick count falls behind. Noted 2026-12-04: Any mutes an app's audio in the background but does not pause it, so the prompt should tell the LLM to pause sound when the page is hidden (`visibilitychange`). Check that WebView sends that event when Any goes to the background.
5. **Sync:** install apps that Claude Code pushes to a shared repo.

## Features

| Feature   | Spec           | Covers                                                   |
| --------- | -------------- | -------------------------------------------------------- |
| LLM       | `llm.md`       | Providers, saved models, keys, the client API            |
| Settings  | `settings.md`  | Any's screens for providers, models, and Test            |
| Runtime   | `runtime.md`   | Storing, running, and importing apps; isolation; the bridge |
| Generator | `generator.md` | Prompt to app, edit tools, the check-and-fix loop        |
| Sync      | `sync.md`      | Installing apps from the shared repo, the manifest format |

Only `llm.md`, `settings.md`, and `runtime.md` exist so far. The first plan that touches a feature writes its spec.
