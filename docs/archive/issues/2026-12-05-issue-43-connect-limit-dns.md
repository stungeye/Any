## Issue 43: The 15-second connect limit does not cover the DNS lookup (Low)

Status: FIXED 2026-12-05. Identified: 2026-12-05. Effort: Small.

- Files: `llm/src/main/kotlin/com/stungeye/llm/HttpLlmClient.kt`, `docs/spec/llm.md` (Calls)
- The spec says a call times out after 15 seconds without a connection. `connectTimeout` covers only the socket connect. OkHttp puts no limit on `Dns.lookup`, and `call.cancel()` cannot stop one, so on a bad network a Test can wait well past 15 s before it says Offline. `runtime/BridgeHttp.kt` already wraps its calls in `withTimeoutOrNull`.
- Not reproduced: in a JVM test, a `Dns` that sleeps 30 s should delay the first event by about 30 s.
- Possible direction: a coroutine time limit around the connect, as `BridgeHttp` has, or reword the spec to say the 15 s starts once the host is found.
- Acceptance: a JVM test with a slow `Dns` that gets Offline within about 15 s, or a spec that matches the code.

### Repair

- The spec now says the 15 seconds start once the phone has found the host, which is what `HttpLlmClient` does (Open question 6 of the review fixes plan). No code change.
- Files: `docs/spec/llm.md`.
